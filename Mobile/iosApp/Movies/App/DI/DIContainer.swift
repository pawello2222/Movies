import Foundation
import Shared

/// The app's composition root: owns the shared Kotlin `MoviesContainer` and the iOS services around it, and builds
/// each screen's ViewModel. Screens receive only the factories they need, never the container itself.
@MainActor
final class DIContainer {
    let posterImageLoader: PosterImageLoader
    private let shared: MoviesContainer
    private let networkMonitor: NetworkMonitor

    init(shared: MoviesContainer, posterImageLoader: PosterImageLoader, networkMonitor: NetworkMonitor) {
        self.shared = shared
        self.posterImageLoader = posterImageLoader
        self.networkMonitor = networkMonitor
        networkMonitor.start { [shared] isOnline in
            shared.connectivity.update(isOnline: isOnline)
        }
        shared.start()
        Task { await posterImageLoader.trimDiskCache() }
    }

    static func live(bundle: Bundle = .main, locale: Locale = .autoupdatingCurrent) -> DIContainer {
        let config = AppConfig(
            backendBaseUrl: bundle.configurationValue(forKey: "MoviesBackendBaseURL"),
            tmdbAccessToken: bundle.configurationValue(forKey: "MoviesTMDBAccessToken"),
            language: contentLanguage(for: locale)
        )
        return DIContainer(
            shared: createMoviesContainer(config: config, errorReporter: OSLogErrorReporter()),
            posterImageLoader: PosterImageLoader(),
            networkMonitor: NetworkMonitor()
        )
    }

    /// The BCP-47 language movie titles and overviews are requested in, e.g. "pl-PL"; "en-US" when the locale has no
    /// language.
    nonisolated static func contentLanguage(for locale: Locale) -> String {
        guard let language = locale.language.languageCode?.identifier(.alpha2) else { return "en-US" }
        guard let region = locale.region?.identifier, region.count == 2 else { return language }
        return "\(language)-\(region)"
    }

    // MARK: - ViewModels

    func makeAppStatusViewModel() -> AppStatusViewModel {
        AppStatusViewModel(shared.appStatusStore())
    }

    func makeMovieListViewModel() -> MovieListViewModel {
        MovieListViewModel(shared.movieListStore(initialCategory: .nowPlaying))
    }

    func makeFavoritesViewModel() -> FavoritesViewModel {
        FavoritesViewModel(shared.favoritesStore())
    }

    func makeMovieDetailsViewModel(movieId: Int32) -> MovieDetailsViewModel {
        MovieDetailsViewModel(shared.movieDetailsStore(movieId: movieId))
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
