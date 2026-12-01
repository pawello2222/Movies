import Foundation
import Shared

/// The app's composition root: owns the shared Kotlin `MoviesContainer` (`shared`) and the iOS services around it.
@MainActor
final class DIContainer {
    let shared: MoviesContainer
    let posterImageLoader: PosterImageLoader
    private let networkMonitor: NetworkMonitor

    init(shared: MoviesContainer, posterImageLoader: PosterImageLoader, networkMonitor: NetworkMonitor) {
        self.shared = shared
        self.posterImageLoader = posterImageLoader
        self.networkMonitor = networkMonitor
        networkMonitor.start { [shared] isOnline in
            shared.connectivity.update(isOnline: isOnline)
        }
        shared.start()
        Task { await posterImageLoader.removeExpiredFiles() }
    }

    static func live(bundle: Bundle = .main) -> DIContainer {
        let config = AppConfig(
            backendBaseUrl: bundle.configurationValue(forKey: "MoviesBackendBaseURL"),
            tmdbAccessToken: bundle.configurationValue(forKey: "MoviesTMDBAccessToken"),
            language: "en-US"
        )
        return DIContainer(
            shared: createMoviesContainer(config: config),
            posterImageLoader: PosterImageLoader(),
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
