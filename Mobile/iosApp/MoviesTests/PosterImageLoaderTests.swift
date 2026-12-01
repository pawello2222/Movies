import Foundation
import Testing
import UIKit

@testable import Movies

@Suite(.serialized)
final class PosterImageLoaderTests {
    private let url = URL(string: "https://image.tmdb.org/t/p/w500/poster.jpg")!
    private let directory = FileManager.default.temporaryDirectory
        .appending(path: "PosterImageLoaderTests-\(UUID().uuidString)")
    private let clock = TestClock()

    init() {
        StubURLProtocol.reset()
        StubURLProtocol.stub(url, with: .init(body: Self.pngData))
    }

    deinit {
        try? FileManager.default.removeItem(at: directory)
    }

    private func makeLoader(maxAge: TimeInterval = 60, retention: TimeInterval = 3600) -> PosterImageLoader {
        PosterImageLoader(
            directory: directory,
            maxAge: maxAge,
            retention: retention,
            session: StubURLProtocol.makeSession(),
            now: { [clock] in clock.now }
        )
    }

    private var cachedFiles: [String] {
        (try? FileManager.default.contentsOfDirectory(atPath: directory.path)) ?? []
    }

    @Test func servesRepeatRequestsFromMemoryWithoutTouchingDisk() async throws {
        let loader = makeLoader()
        _ = try await loader.image(for: url, maxPixelSize: 100)
        try FileManager.default.removeItem(at: directory)

        _ = try await loader.image(for: url, maxPixelSize: 100)

        #expect(StubURLProtocol.requestCount(for: url) == 1)
    }

    @Test func servesFreshImagesFromDiskAcrossInstances() async throws {
        _ = try await makeLoader().image(for: url, maxPixelSize: 100)

        _ = try await makeLoader().image(for: url, maxPixelSize: 100)

        #expect(StubURLProtocol.requestCount(for: url) == 1)
    }

    @Test func refetchesAfterExpiry() async throws {
        let loader = makeLoader(maxAge: 60)
        _ = try await loader.image(for: url, maxPixelSize: 100)

        clock.advance(by: 59)
        _ = try await loader.image(for: url, maxPixelSize: 100)
        #expect(StubURLProtocol.requestCount(for: url) == 1)

        clock.advance(by: 1)
        _ = try await loader.image(for: url, maxPixelSize: 100)
        #expect(StubURLProtocol.requestCount(for: url) == 2)
    }

    @Test func defaultExpiryIsOneDay() async throws {
        let loader = PosterImageLoader(
            directory: directory,
            session: StubURLProtocol.makeSession(),
            now: { [clock] in clock.now }
        )
        _ = try await loader.image(for: url, maxPixelSize: 100)

        clock.advance(by: 24 * 60 * 60 - 1)
        _ = try await loader.image(for: url, maxPixelSize: 100)
        clock.advance(by: 1)
        _ = try await loader.image(for: url, maxPixelSize: 100)

        #expect(StubURLProtocol.requestCount(for: url) == 2)
    }

    @Test func concurrentRequestsShareOneDownload() async throws {
        StubURLProtocol.stub(url, with: .init(body: Self.pngData, delay: .milliseconds(200)))
        let loader = makeLoader()

        async let first = loader.image(for: url, maxPixelSize: 100)
        async let second = loader.image(for: url, maxPixelSize: 200)
        _ = try await (first, second)

        #expect(StubURLProtocol.requestCount(for: url) == 1)
    }

    @Test func cancelledRequestDoesNotBreakOtherWaiters() async throws {
        StubURLProtocol.stub(url, with: .init(body: Self.pngData, delay: .milliseconds(200)))
        let loader = makeLoader()

        let cancelled = Task { try await loader.image(for: url, maxPixelSize: 100) }
        let kept = Task { try await loader.image(for: url, maxPixelSize: 100) }
        try await Task.sleep(for: .milliseconds(50))
        cancelled.cancel()

        _ = try await kept.value
        #expect(StubURLProtocol.requestCount(for: url) == 1)
    }

    @Test func downsamplesToTheRequestedSize() async throws {
        let image = try await makeLoader().image(for: url, maxPixelSize: 30)

        #expect(max(image.size.width, image.size.height) * image.scale <= 30)
    }

    @Test func failsOnHttpErrors() async {
        StubURLProtocol.stub(url, with: .init(statusCode: 404))

        await #expect(throws: PosterImageLoaderError.self) {
            try await self.makeLoader().image(for: self.url, maxPixelSize: 100)
        }
    }

    @Test func neverCachesResponsesThatAreNotImages() async throws {
        StubURLProtocol.stub(url, with: .init(body: Data("<html>Sign in to Wi-Fi</html>".utf8)))
        let loader = makeLoader()

        await #expect(throws: PosterImageLoaderError.undecodableImage) {
            try await loader.image(for: self.url, maxPixelSize: 100)
        }
        #expect(cachedFiles.isEmpty)

        StubURLProtocol.stub(url, with: .init(body: Self.pngData))
        _ = try await loader.image(for: url, maxPixelSize: 100)
        #expect(StubURLProtocol.requestCount(for: url) == 2, "the next attempt goes to the network again")
    }

    @Test func servesStaleImagesWhenRevalidationFails() async throws {
        let loader = makeLoader(maxAge: 60)
        _ = try await loader.image(for: url, maxPixelSize: 100)
        clock.advance(by: 60)
        StubURLProtocol.stub(url, with: .init(statusCode: 503))

        _ = try await makeLoader(maxAge: 60).image(for: url, maxPixelSize: 100)

        #expect(StubURLProtocol.requestCount(for: url) == 2, "a stale image is revalidated first")
    }

    @Test func removesOnlyFilesPastTheRetentionHorizon() async throws {
        let other = URL(string: "https://image.tmdb.org/t/p/w500/other.jpg")!
        StubURLProtocol.stub(other, with: .init(body: Self.pngData))
        let loader = makeLoader(maxAge: 60, retention: 600)
        _ = try await loader.image(for: url, maxPixelSize: 100)
        clock.advance(by: 300)
        _ = try await loader.image(for: other, maxPixelSize: 100)
        clock.advance(by: 300)

        await loader.trimDiskCache()

        #expect(cachedFiles == [PosterDiskCache.key(for: other)])
    }

    private static let pngData: Data = UIGraphicsImageRenderer(size: CGSize(width: 60, height: 90)).pngData { context in
        UIColor.orange.setFill()
        context.fill(CGRect(x: 0, y: 0, width: 60, height: 90))
    }
}
