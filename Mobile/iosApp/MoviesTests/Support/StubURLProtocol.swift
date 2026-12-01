import Foundation
import Synchronization

/// Serves canned responses to a `URLSession` and counts requests per URL.
nonisolated final class StubURLProtocol: URLProtocol {
    struct Response: Sendable {
        var statusCode = 200
        var body = Data()
        var delay: Duration = .zero
    }

    private static let state = Mutex<(responses: [URL: Response], counts: [URL: Int])>(([:], [:]))

    static func stub(_ url: URL, with response: Response) {
        state.withLock { $0.responses[url] = response }
    }

    static func requestCount(for url: URL) -> Int {
        state.withLock { $0.counts[url, default: 0] }
    }

    static func reset() {
        state.withLock { $0 = ([:], [:]) }
    }

    static func makeSession() -> URLSession {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.protocolClasses = [StubURLProtocol.self]
        configuration.urlCache = nil
        return URLSession(configuration: configuration)
    }

    override class func canInit(with request: URLRequest) -> Bool { true }

    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }

    override func startLoading() {
        guard let url = request.url else {
            client?.urlProtocol(self, didFailWithError: URLError(.badURL))
            return
        }
        let response = Self.state.withLock { state -> Response? in
            state.counts[url, default: 0] += 1
            return state.responses[url]
        }
        // URL loading runs on its own thread, so a blocking delay is the simplest way to keep requests in flight.
        if let delay = response?.delay, delay > .zero {
            Thread.sleep(forTimeInterval: delay.timeInterval)
        }
        guard let response,
            let http = HTTPURLResponse(url: url, statusCode: response.statusCode, httpVersion: nil, headerFields: nil)
        else {
            client?.urlProtocol(self, didFailWithError: URLError(.cannotConnectToHost))
            return
        }
        client?.urlProtocol(self, didReceive: http, cacheStoragePolicy: .notAllowed)
        client?.urlProtocol(self, didLoad: response.body)
        client?.urlProtocolDidFinishLoading(self)
    }

    override func stopLoading() {}
}

nonisolated private extension Duration {
    var timeInterval: TimeInterval {
        let (seconds, attoseconds) = components
        return TimeInterval(seconds) + TimeInterval(attoseconds) / 1e18
    }
}
