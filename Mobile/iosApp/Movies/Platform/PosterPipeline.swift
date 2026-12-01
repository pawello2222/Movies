import CryptoKit
import ImageIO
import UIKit

/// Loads and caches poster images.
///
/// Two tiers: decoded, downsampled images in memory and the original bytes on disk. Both expire after `maxAge`
/// (one day by default). TMDB's CDN sends ~one-year cache headers, so `URLCache` alone couldn't enforce that;
/// the session therefore runs without a URL cache and this type owns freshness. Concurrent requests for the same
/// image share one download.
actor PosterPipeline {
    private final class MemoryEntry {
        let image: UIImage
        let storedAt: Date

        init(image: UIImage, storedAt: Date) {
            self.image = image
            self.storedAt = storedAt
        }
    }

    private let session: URLSession
    private let directory: URL
    private let maxAge: TimeInterval
    private let now: @Sendable () -> Date
    private let fileManager = FileManager.default
    private let memory = NSCache<NSString, MemoryEntry>()
    private var inFlight: [String: Task<Data, Error>] = [:]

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

    /// An image for `url`, downsampled to `maxPixelSize` on its longest side.
    func image(for url: URL, maxPixelSize: Int) async throws -> UIImage {
        let key = Self.cacheKey(for: url)
        let memoryKey = "\(key)@\(maxPixelSize)" as NSString
        if let entry = memory.object(forKey: memoryKey), isFresh(entry.storedAt) {
            return entry.image
        }

        let (data, storedAt) = try await data(for: url, key: key)
        guard let image = await Self.downsample(data, maxPixelSize: maxPixelSize) else {
            throw PosterPipelineError.undecodableImage
        }
        let cost = Int(image.size.width * image.scale * image.size.height * image.scale * 4)
        memory.setObject(MemoryEntry(image: image, storedAt: storedAt), forKey: memoryKey, cost: cost)
        return image
    }

    /// Deletes expired files. Called at launch so the disk cache doesn't grow without bound.
    func removeExpiredFiles() {
        guard let files = try? fileManager.contentsOfDirectory(
            at: directory,
            includingPropertiesForKeys: [.contentModificationDateKey]
        ) else { return }
        for file in files where !isFresh(modificationDate(of: file)) {
            try? fileManager.removeItem(at: file)
        }
    }

    // MARK: - Private

    private func data(for url: URL, key: String) async throws -> (Data, Date) {
        let file = directory.appending(path: key)
        if let storedAt = modificationDate(of: file), isFresh(storedAt), let data = try? Data(contentsOf: file) {
            return (data, storedAt)
        }

        if let task = inFlight[key] {
            return (try await task.value, now())
        }
        let task = Task { try await download(url) }
        inFlight[key] = task
        defer { inFlight[key] = nil }

        let data = try await task.value
        store(data, at: file)
        return (data, now())
    }

    private func download(_ url: URL) async throws -> Data {
        let (data, response) = try await session.data(from: url)
        guard let http = response as? HTTPURLResponse, (200..<300).contains(http.statusCode), !data.isEmpty else {
            throw PosterPipelineError.badResponse
        }
        return data
    }

    private func store(_ data: Data, at file: URL) {
        do {
            try fileManager.createDirectory(at: directory, withIntermediateDirectories: true)
            try data.write(to: file, options: .atomic)
            try fileManager.setAttributes([.modificationDate: now()], ofItemAtPath: file.path)
        } catch {
            // The image is still returned from memory; a failed disk write only costs a future re-download.
            try? fileManager.removeItem(at: file)
        }
    }

    private func modificationDate(of file: URL) -> Date? {
        (try? file.resourceValues(forKeys: [.contentModificationDateKey]))?.contentModificationDate
    }

    private func isFresh(_ date: Date?) -> Bool {
        guard let date else { return false }
        return now().timeIntervalSince(date) < maxAge
    }

    nonisolated static func cacheKey(for url: URL) -> String {
        SHA256.hash(data: Data(url.absoluteString.utf8)).map { String(format: "%02x", $0) }.joined()
    }

    @concurrent
    nonisolated static func downsample(_ data: Data, maxPixelSize: Int) async -> UIImage? {
        let sourceOptions = [kCGImageSourceShouldCache: false] as CFDictionary
        guard let source = CGImageSourceCreateWithData(data as CFData, sourceOptions) else { return nil }
        let options = [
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
