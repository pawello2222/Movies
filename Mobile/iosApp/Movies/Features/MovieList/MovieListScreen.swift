import Shared
import SwiftUI

/// The Movies tab: navigation, the Limited-mode chip and pull to refresh around `MovieListContent`.
struct MovieListScreen: View {
    let container: DIContainer
    let status: AppStatusViewModel
    let onOpenFavorites: @MainActor () -> Void

    @State private var viewModel: MovieListViewModel
    @Namespace private var transition

    init(container: DIContainer, status: AppStatusViewModel, onOpenFavorites: @escaping @MainActor () -> Void) {
        self.container = container
        self.status = status
        self.onOpenFavorites = onOpenFavorites
        _viewModel = State(
            initialValue: MovieListViewModel(container.shared.movieListStore(initialCategory: .nowPlaying))
        )
    }

    var body: some View {
        NavigationStack {
            content
                .navigationTitle(Text(.tabMovies))
                .toolbar { limitedModeItem }
                .navigationDestination(for: MovieRoute.self) { route in
                    MovieDetailsScreen(container: container, movieId: route.movieId)
                        .movieZoomTransition(sourceID: route.movieId, in: transition)
                }
        }
        .task { await viewModel.observe() }
    }

    private var content: some View {
        MovieListContent(
            state: viewModel.state,
            health: status.state.health,
            transition: transition,
            send: viewModel.send,
            onRefresh: viewModel.refresh,
            onOpenFavorites: onOpenFavorites
        )
    }

    @ToolbarContentBuilder
    private var limitedModeItem: some ToolbarContent {
        if status.state.health == .limited {
            ToolbarItem(placement: .topBarTrailing) {
                LimitedModeChip { status.send(AppStatusIntentCheckAgain.shared) }
            }
        }
    }
}
