import UIKit

/// Loads poster images for display.
///
/// Two cache tiers: decoded, downsampled images in memory and the original bytes on disk (`PosterDiskCache`). Both are
/// fresh for `maxAge` (one day by default) and served without touching the network. After that they are stale: the
/// image is downloaded again, and if that fails the stale copy is served, so posters stay available offline. Disk files
/// are deleted only after `retention` (30 days by default). TMDB's CDN sends ~one-year cache headers, so `URLCache`
/// alone couldn't enforce this; the session therefore runs without a URL cache and this type owns freshness.
///
/// Concurrent requests for the same image share one download, which is cancelled once nobody waits for it any
/// more (e.g. cells scrolled away). Bytes are only stored after they decoded, so a captive-portal HTML page never
/// poisons the cache.
actor PosterImageLoader {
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
    private let disk: PosterDiskCache
    private let now: @Sendable () -> Date
    private let memory = NSCache<NSString, MemoryEntry>()
    private var inFlight: [String: InFlight] = [:]

    init(
        directory: URL = PosterDiskCache.defaultDirectory(),
        maxAge: TimeInterval = 24 * 60 * 60,
        retention: TimeInterval = 30 * 24 * 60 * 60,
        session: URLSession = PosterImageLoader.makeSession(),
        now: @escaping @Sendable () -> Date = { Date() }
    ) {
        self.disk = PosterDiskCache(directory: directory, maxAge: maxAge, retention: retention, now: now)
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

    // MARK: - Loading

    /// An image for `url`, downsampled to `maxPixelSize` on its longest side.
    func image(for url: URL, maxPixelSize: Int) async throws -> UIImage {
        let key = PosterDiskCache.key(for: url)
        let memoryKey = "\(key)@\(maxPixelSize)" as NSString
        let staleEntry = memory.object(forKey: memoryKey)
        if let staleEntry, disk.isFresh(staleEntry.storedAt) {
            return staleEntry.image
        }

        var stale: (image: UIImage, storedAt: Date)? = staleEntry.map { ($0.image, $0.storedAt) }
        if let cached = disk.data(forKey: key) {
            if let decoded = await ImageDownsampler.downsample(cached.data, maxPixelSize: maxPixelSize) {
                if disk.isFresh(cached.storedAt) {
                    return remember(decoded, storedAt: cached.storedAt, forKey: memoryKey)
                }
                stale = (decoded, cached.storedAt)
            } else {
                // A corrupt file must not block the poster; it is downloaded again.
                disk.removeData(forKey: key)
            }
        }
        return try await revalidate(url, key: key, memoryKey: memoryKey, maxPixelSize: maxPixelSize, stale)
    }

    /// Downloads the image; when that fails, serves the stale copy if there is one.
    private func revalidate(
        _ url: URL,
        key: String,
        memoryKey: NSString,
        maxPixelSize: Int,
        _ stale: (image: UIImage, storedAt: Date)?
    ) async throws -> UIImage {
        do {
            let data = try await sharedDownload(url, key: key)
            guard let decoded = await ImageDownsampler.downsample(data, maxPixelSize: maxPixelSize) else {
                throw PosterImageLoaderError.undecodableImage
            }
            disk.store(data, forKey: key)
            return remember(decoded, storedAt: now(), forKey: memoryKey)
        } catch {
            guard let stale, !Task.isCancelled else { throw error }
            Log.posters.info("Serving a stale poster: \(error.localizedDescription, privacy: .public)")
            return remember(stale.image, storedAt: stale.storedAt, forKey: memoryKey)
        }
    }

    private func remember(_ image: UIImage, storedAt: Date, forKey memoryKey: NSString) -> UIImage {
        let cost = Int(image.size.width * image.scale * image.size.height * image.scale * 4)
        memory.setObject(MemoryEntry(image: image, storedAt: storedAt), forKey: memoryKey, cost: cost)
        return image
    }

    /// Deletes files past the retention horizon. Called at launch so the disk cache doesn't grow without bound.
    func trimDiskCache() {
        disk.removeExpiredFiles()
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
            throw PosterImageLoaderError.badResponse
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
}

enum PosterImageLoaderError: Error {
    case badResponse
    case undecodableImage
}
