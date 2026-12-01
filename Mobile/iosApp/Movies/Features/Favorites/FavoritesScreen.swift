import Shared
import SwiftUI

/// The Favorites tab. Reads from the local store only, so it is fully usable offline.
struct FavoritesScreen: View {
    let makeViewModel: () -> FavoritesViewModel
    let makeDetailsViewModel: (Int32) -> MovieDetailsViewModel
    let onBrowseMovies: @MainActor () -> Void

    @State private var viewModelStorage = LazyViewModel<FavoritesViewModel>()
    @Namespace private var transition

    private var viewModel: FavoritesViewModel { viewModelStorage(makeViewModel) }

    var body: some View {
        NavigationStack {
            content
                .navigationTitle(Text(.tabFavorites))
                .navigationDestination(for: MovieRoute.self) { route in
                    MovieDetailsScreen(makeViewModel: { makeDetailsViewModel(route.movieId) })
                        .movieZoomTransition(sourceID: route.movieId, in: transition)
                }
        }
        .task { await viewModel.observe() }
    }

    @ViewBuilder
    private var content: some View {
        switch onEnum(of: viewModel.state.status) {
        case .loading:
            // Local reads are near-instant; a spinner would only flash.
            Color.clear
        case .failed(let failure):
            AppStateView(
                systemImage: "exclamationmark.triangle",
                title: .favoritesErrorTitle,
                message: failure.error.message,
                primary: .init(title: .actionTryAgain) { viewModel.send(FavoritesIntentRetry.shared) }
            )
        case .loaded(let loaded):
            if loaded.isEmpty {
                AppStateView(
                    systemImage: "heart",
                    title: .favoritesEmptyTitle,
                    message: .favoritesEmptyMessage,
                    primary: .init(title: .actionBrowseMovies, perform: onBrowseMovies)
                )
            } else {
                FavoritesList(favorites: loaded.items, transition: transition) { movieId in
                    viewModel.send(FavoritesIntentRemove(movieId: movieId))
                }
            }
        }
    }
}
