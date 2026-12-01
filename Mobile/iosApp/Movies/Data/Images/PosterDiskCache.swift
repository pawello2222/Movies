import CryptoKit
import Foundation

/// Original poster bytes on disk, one file per URL (named by its SHA-256). A file's modification date is when it
/// was stored. Files older than `maxAge` are stale: the loader revalidates them but still serves them when the network
/// fails, so posters stay available offline. Only files older than `retention` are deleted (`removeExpiredFiles()`).
nonisolated struct PosterDiskCache {
    let directory: URL
    let maxAge: TimeInterval
    let retention: TimeInterval
    let now: @Sendable () -> Date

    private var fileManager: FileManager { .default }

    static func defaultDirectory() -> URL {
        URL.cachesDirectory.appending(path: "Posters", directoryHint: .isDirectory)
    }

    static func key(for url: URL) -> String {
        SHA256.hash(data: Data(url.absoluteString.utf8)).map { String(format: "%02x", $0) }.joined()
    }

    /// The bytes stored for `key` (fresh or stale), with when they were stored, or `nil` when missing.
    func data(forKey key: String) -> (data: Data, storedAt: Date)? {
        let file = fileURL(forKey: key)
        guard let storedAt = modificationDate(of: file) else { return nil }
        do {
            return (try Data(contentsOf: file), storedAt)
        } catch {
            Log.posters.error("Reading a cached poster failed: \(error.localizedDescription, privacy: .public)")
            return nil
        }
    }

    func store(_ data: Data, forKey key: String) {
        let file = fileURL(forKey: key)
        do {
            try fileManager.createDirectory(at: directory, withIntermediateDirectories: true)
            try data.write(to: file, options: .atomic)
            try fileManager.setAttributes([.modificationDate: now()], ofItemAtPath: file.path)
        } catch {
            // The image is still shown from memory; a failed disk write only costs a future re-download.
            Log.posters.error("Caching a poster failed: \(error.localizedDescription, privacy: .public)")
            removeData(forKey: key)
        }
    }

    func removeData(forKey key: String) {
        remove(fileURL(forKey: key))
    }

    /// Deletes files past the retention horizon so the cache doesn't grow without bound.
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
        for file in files where !isRetained(modificationDate(of: file)) {
            remove(file)
        }
    }

    func isFresh(_ date: Date?) -> Bool {
        guard let date else { return false }
        return now().timeIntervalSince(date) < maxAge
    }

    private func isRetained(_ date: Date?) -> Bool {
        guard let date else { return false }
        return now().timeIntervalSince(date) < retention
    }

    // MARK: - Private

    private func fileURL(forKey key: String) -> URL {
        directory.appending(path: key)
    }

    /// `nil` when the file doesn't exist (or can't be inspected), which callers treat as "not cached".
    private func modificationDate(of file: URL) -> Date? {
        (try? file.resourceValues(forKeys: [.contentModificationDateKey]))?.contentModificationDate
    }

    private func remove(_ file: URL) {
        do {
            try fileManager.removeItem(at: file)
        } catch CocoaError.fileNoSuchFile {
            return
        } catch {
            Log.posters.error("Removing a cached poster failed: \(error.localizedDescription, privacy: .public)")
        }
    }
}
