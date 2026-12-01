import Shared
import SwiftUI

/// The Movies tab: navigation, the Limited-mode chip and pull to refresh around `MovieListContent`.
struct MovieListScreen: View {
    let makeViewModel: () -> MovieListViewModel
    let makeDetailsViewModel: (Int32) -> MovieDetailsViewModel
    let isLimitedMode: Bool
    let onCheckAgain: @MainActor () -> Void
    let onOpenFavorites: @MainActor () -> Void

    @Environment(\.scenePhase) private var scenePhase
    @State private var viewModelStorage = LazyViewModel<MovieListViewModel>()
    @Namespace private var transition

    private var viewModel: MovieListViewModel { viewModelStorage(makeViewModel) }

    var body: some View {
        NavigationStack {
            MovieListContent(
                state: viewModel.state,
                transition: transition,
                send: viewModel.send,
                onRefresh: viewModel.refresh,
                onOpenFavorites: onOpenFavorites
            )
            .navigationTitle(Text(.tabMovies))
            .toolbar { limitedModeItem }
            .navigationDestination(for: MovieRoute.self) { route in
                MovieDetailsScreen(makeViewModel: { makeDetailsViewModel(route.movieId) })
                    .movieZoomTransition(sourceID: route.movieId, in: transition)
            }
        }
        .task { await viewModel.observe() }
        // Not sent at launch: `onChange` skips the initial phase, and the store loads on start anyway.
        .onChange(of: scenePhase) { oldPhase, newPhase in
            if newPhase == .active, oldPhase != .active {
                viewModel.send(MovieListIntentAppBecameActive.shared)
            }
        }
    }

    @ToolbarContentBuilder
    private var limitedModeItem: some ToolbarContent {
        if isLimitedMode {
            ToolbarItem(placement: .topBarTrailing) {
                LimitedModeChip(onCheckAgain: onCheckAgain)
            }
        }
    }
}
