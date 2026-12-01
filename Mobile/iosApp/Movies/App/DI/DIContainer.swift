import Foundation
import Shared

/// The app's composition root: owns the shared `MoviesGraph` and the platform services that feed it.
@MainActor
final class AppEnvironment {
    let graph: MoviesGraph
    let posterPipeline: PosterPipeline
    private let networkMonitor: NetworkMonitor

    init(graph: MoviesGraph, posterPipeline: PosterPipeline, networkMonitor: NetworkMonitor) {
        self.graph = graph
        self.posterPipeline = posterPipeline
        self.networkMonitor = networkMonitor
        networkMonitor.start { [graph] isOnline in
            graph.connectivity.update(isOnline: isOnline)
        }
        graph.start()
        Task { await posterPipeline.removeExpiredFiles() }
    }

    static func live(bundle: Bundle = .main) -> AppEnvironment {
        let config = AppConfig(
            backendBaseUrl: bundle.configurationValue(forKey: "MoviesBackendBaseURL"),
            tmdbAccessToken: bundle.configurationValue(forKey: "MoviesTMDBAccessToken"),
            language: "en-US"
        )
        return AppEnvironment(
            graph: createMoviesGraph(config: config),
            posterPipeline: PosterPipeline(directory: PosterPipeline.defaultDirectory()),
            networkMonitor: NetworkMonitor()
        )
    }
}

private extension Bundle {
    /// A non-empty Info.plist string, or `nil` when unset (empty xcconfig values expand to "").
    func configurationValue(forKey key: String) -> String? {
        guard let value = object(forInfoDictionaryKey: key) as? String else { return nil }
        let trimmed = value.trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed.isEmpty ? nil : trimmed
    }
}
