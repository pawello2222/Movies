import Shared
import SwiftUI

/// The Favorites tab. Reads from the local store only, so it is fully usable offline.
struct FavoritesScreen: View {
    let environment: AppEnvironment
    let onBrowseMovies: @MainActor () -> Void

    @State private var host: FavoritesHost
    @Namespace private var transition

    init(environment: AppEnvironment, onBrowseMovies: @escaping @MainActor () -> Void) {
        self.environment = environment
        self.onBrowseMovies = onBrowseMovies
        _host = State(initialValue: FavoritesHost(environment.graph.favoritesStore()))
    }

    var body: some View {
        NavigationStack {
            content
                .navigationTitle(Text(.tabFavorites))
                .navigationDestination(for: MovieRoute.self) { route in
                    MovieDetailsScreen(environment: environment, movieId: route.movieId)
                        .movieZoomTransition(sourceID: route.movieId, in: transition)
                }
        }
        .task { await host.observe() }
    }

    @ViewBuilder
    private var content: some View {
        let state = host.state
        if state.isLoading {
            // Local reads are near-instant; a spinner would only flash.
            Color.clear
        } else if let error = state.error {
            StateView(systemImage: "exclamationmark.triangle", title: .favoritesErrorTitle, message: error.message)
        } else if state.isEmpty {
            StateView(
                systemImage: "heart",
                title: .favoritesEmptyTitle,
                message: .favoritesEmptyMessage,
                primary: .init(title: .actionBrowseMovies, perform: onBrowseMovies)
            )
        } else {
            FavoritesList(favorites: state.favorites, transition: transition) { movieId in
                host.send(FavoritesIntentRemove(movieId: movieId))
            }
        }
    }
}
