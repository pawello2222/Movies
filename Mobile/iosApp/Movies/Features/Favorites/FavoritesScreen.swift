import Shared
import SwiftUI

/// The Favorites tab. Reads from the local store only, so it is fully usable offline.
struct FavoritesScreen: View {
    let container: DIContainer
    let onBrowseMovies: @MainActor () -> Void

    @State private var viewModel: FavoritesViewModel
    @Namespace private var transition

    init(container: DIContainer, onBrowseMovies: @escaping @MainActor () -> Void) {
        self.container = container
        self.onBrowseMovies = onBrowseMovies
        _viewModel = State(initialValue: FavoritesViewModel(container.shared.favoritesStore()))
    }

    var body: some View {
        NavigationStack {
            content
                .navigationTitle(Text(.tabFavorites))
                .navigationDestination(for: MovieRoute.self) { route in
                    MovieDetailsScreen(container: container, movieId: route.movieId)
                        .movieZoomTransition(sourceID: route.movieId, in: transition)
                }
        }
        .task { await viewModel.observe() }
    }

    @ViewBuilder
    private var content: some View {
        let state = viewModel.state
        if state.isLoading {
            // Local reads are near-instant; a spinner would only flash.
            Color.clear
        } else if let error = state.error {
            AppStateView(systemImage: "exclamationmark.triangle", title: .favoritesErrorTitle, message: error.message)
        } else if state.isEmpty {
            AppStateView(
                systemImage: "heart",
                title: .favoritesEmptyTitle,
                message: .favoritesEmptyMessage,
                primary: .init(title: .actionBrowseMovies, perform: onBrowseMovies)
            )
        } else {
            FavoritesList(favorites: state.favorites, transition: transition) { movieId in
                viewModel.send(FavoritesIntentRemove(movieId: movieId))
            }
        }
    }
}
