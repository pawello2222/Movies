import CryptoKit
import ImageIO
import UIKit

/// Loads and caches poster images.
///
/// Two tiers: decoded, downsampled images in memory and the original bytes on disk. Both expire after `maxAge`
/// (one day by default). TMDB's CDN sends ~one-year cache headers, so `URLCache` alone couldn't enforce that;
/// the session therefore runs without a URL cache and this type owns freshness.
///
/// Concurrent requests for the same image share one download, which is cancelled once nobody waits for it any
/// more (e.g. cells scrolled away). Bytes are only stored after they decoded, so a captive-portal HTML page never
/// poisons the cache.
actor PosterPipeline {
    private final class MemoryEntry {
        let image: UIImage
        let storedAt: Date

        init(image: UIImage, storedAt: Date) {
            self.image = image
            self.storedAt = storedAt
        }
    }

    private struct InFlight {
        let task: Task<Data, Error>
        var waiters: Int
    }

    private let session: URLSession
    private let directory: URL
    private let maxAge: TimeInterval
    private let now: @Sendable () -> Date
    private let fileManager = FileManager.default
    private let memory = NSCache<NSString, MemoryEntry>()
    private var inFlight: [String: InFlight] = [:]

    init(
        directory: URL,
        maxAge: TimeInterval = 24 * 60 * 60,
        session: URLSession = PosterPipeline.makeSession(),
        now: @escaping @Sendable () -> Date = { Date() }
    ) {
        self.directory = directory
        self.maxAge = maxAge
        self.session = session
        self.now = now
        memory.totalCostLimit = 64 * 1024 * 1024
    }

    static func makeSession() -> URLSession {
        let configuration = URLSessionConfiguration.default
        configuration.urlCache = nil
        configuration.requestCachePolicy = .reloadIgnoringLocalCacheData
        configuration.timeoutIntervalForRequest = 20
        return URLSession(configuration: configuration)
    }

    static func defaultDirectory() -> URL {
        URL.cachesDirectory.appending(path: "Posters", directoryHint: .isDirectory)
    }

    // MARK: - Loading

    /// An image for `url`, downsampled to `maxPixelSize` on its longest side.
    func image(for url: URL, maxPixelSize: Int) async throws -> UIImage {
        let key = Self.cacheKey(for: url)
        let memoryKey = "\(key)@\(maxPixelSize)" as NSString
        if let entry = memory.object(forKey: memoryKey), isFresh(entry.storedAt) {
            return entry.image
        }

        let file = directory.appending(path: key)
        let image: UIImage
        let storedAt: Date
        if let cached = freshFile(file) {
            guard let decoded = await Self.downsample(cached.data, maxPixelSize: maxPixelSize) else {
                // A corrupt file must not block the poster for the rest of the day.
                removeFile(file)
                throw PosterPipelineError.undecodableImage
            }
            (image, storedAt) = (decoded, cached.storedAt)
        } else {
            let data = try await sharedDownload(url, key: key)
            guard let decoded = await Self.downsample(data, maxPixelSize: maxPixelSize) else {
                throw PosterPipelineError.undecodableImage
            }
            store(data, at: file)
            (image, storedAt) = (decoded, now())
        }

        let cost = Int(image.size.width * image.scale * image.size.height * image.scale * 4)
        memory.setObject(MemoryEntry(image: image, storedAt: storedAt), forKey: memoryKey, cost: cost)
        return image
    }

    /// Deletes expired files. Called at launch so the disk cache doesn't grow without bound.
    func removeExpiredFiles() {
        let files: [URL]
        do {
            files = try fileManager.contentsOfDirectory(
                at: directory,
                includingPropertiesForKeys: [.contentModificationDateKey]
            )
        } catch CocoaError.fileReadNoSuchFile {
            return
        } catch {
            Log.posters.error("Listing the poster cache failed: \(error.localizedDescription, privacy: .public)")
            return
        }
        for file in files where !isFresh(modificationDate(of: file)) {
            removeFile(file)
        }
    }

    // MARK: - Downloads

    private func sharedDownload(_ url: URL, key: String) async throws -> Data {
        let task: Task<Data, Error>
        if var entry = inFlight[key] {
            entry.waiters += 1
            inFlight[key] = entry
            task = entry.task
        } else {
            task = Task { try await self.download(url) }
            inFlight[key] = InFlight(task: task, waiters: 1)
        }
        defer { finishWaiting(for: key, task: task) }
        return try await withTaskCancellationHandler {
            try await task.value
        } onCancel: {
            Task { await self.cancelWaiter(for: key, task: task) }
        }
    }

    private func download(_ url: URL) async throws -> Data {
        let (data, response) = try await session.data(from: url)
        guard let http = response as? HTTPURLResponse, (200..<300).contains(http.statusCode), !data.isEmpty else {
            throw PosterPipelineError.badResponse
        }
        return data
    }

    /// A caller stopped waiting; the download is cancelled when it was the last one.
    private func cancelWaiter(for key: String, task: Task<Data, Error>) {
        guard var entry = inFlight[key], entry.task == task else { return }
        entry.waiters -= 1
        if entry.waiters <= 0 {
            entry.task.cancel()
            inFlight[key] = nil
        } else {
            inFlight[key] = entry
        }
    }

    private func finishWaiting(for key: String, task: Task<Data, Error>) {
        if inFlight[key]?.task == task, task.isCancelled == false {
            inFlight[key] = nil
        }
    }

    // MARK: - Disk

    private func freshFile(_ file: URL) -> (data: Data, storedAt: Date)? {
        guard let storedAt = modificationDate(of: file), isFresh(storedAt) else { return nil }
        do {
            return (try Data(contentsOf: file), storedAt)
        } catch {
            Log.posters.error("Reading a cached poster failed: \(error.localizedDescription, privacy: .public)")
            return nil
        }
    }

    private func store(_ data: Data, at file: URL) {
        do {
            try fileManager.createDirectory(at: directory, withIntermediateDirectories: true)
            try data.write(to: file, options: .atomic)
            try fileManager.setAttributes([.modificationDate: now()], ofItemAtPath: file.path)
        } catch {
            // The image is still shown from memory; a failed disk write only costs a future re-download.
            Log.posters.error("Caching a poster failed: \(error.localizedDescription, privacy: .public)")
            removeFile(file)
        }
    }

    private func removeFile(_ file: URL) {
        do {
            try fileManager.removeItem(at: file)
        } catch CocoaError.fileNoSuchFile {
            return
        } catch {
            Log.posters.error("Removing a cached poster failed: \(error.localizedDescription, privacy: .public)")
        }
    }

    /// `nil` when the file doesn't exist (or can't be inspected), which callers treat as "not cached".
    private func modificationDate(of file: URL) -> Date? {
        (try? file.resourceValues(forKeys: [.contentModificationDateKey]))?.contentModificationDate
    }

    private func isFresh(_ date: Date?) -> Bool {
        guard let date else { return false }
        return now().timeIntervalSince(date) < maxAge
    }

    // MARK: - Helpers

    nonisolated static func cacheKey(for url: URL) -> String {
        SHA256.hash(data: Data(url.absoluteString.utf8)).map { String(format: "%02x", $0) }.joined()
    }

    @concurrent
    nonisolated static func downsample(_ data: Data, maxPixelSize: Int) async -> UIImage? {
        let sourceOptions = [kCGImageSourceShouldCache: false] as CFDictionary
        guard let source = CGImageSourceCreateWithData(data as CFData, sourceOptions) else { return nil }
        let options =
            [
                kCGImageSourceCreateThumbnailFromImageAlways: true,
                kCGImageSourceShouldCacheImmediately: true,
                kCGImageSourceCreateThumbnailWithTransform: true,
                kCGImageSourceThumbnailMaxPixelSize: maxPixelSize,
            ] as CFDictionary
        guard let image = CGImageSourceCreateThumbnailAtIndex(source, 0, options) else { return nil }
        return UIImage(cgImage: image)
    }
}

enum PosterPipelineError: Error {
    case badResponse
    case undecodableImage
}
