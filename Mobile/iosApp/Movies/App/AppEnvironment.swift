import Foundation
import Shared

/// The app's composition root: owns the shared `MoviesGraph` and the platform services that feed it.
@MainActor
final class AppEnvironment {
    let graph: MoviesGraph
    private let networkMonitor: NetworkMonitor

    init(graph: MoviesGraph, networkMonitor: NetworkMonitor) {
        self.graph = graph
        self.networkMonitor = networkMonitor
        networkMonitor.start { [graph] isOnline in
            graph.connectivity.update(isOnline: isOnline)
        }
        graph.start()
    }

    static func live(bundle: Bundle = .main) -> AppEnvironment {
        let config = AppConfig(
            backendBaseUrl: bundle.configurationValue(forKey: "MoviesBackendBaseURL"),
            tmdbAccessToken: bundle.configurationValue(forKey: "MoviesTMDBAccessToken"),
            language: "en-US"
        )
        return AppEnvironment(graph: createMoviesGraph(config: config), networkMonitor: NetworkMonitor())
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
