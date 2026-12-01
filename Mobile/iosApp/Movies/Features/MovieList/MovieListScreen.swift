import Shared
import SwiftUI

/// The Movies tab: navigation, the Limited-mode chip and pull to refresh around `MovieListContent`.
struct MovieListScreen: View {
    let environment: AppEnvironment
    let status: AppStatusHost
    let onOpenFavorites: @MainActor () -> Void

    @State private var host: MovieListHost
    @Namespace private var transition

    init(environment: AppEnvironment, status: AppStatusHost, onOpenFavorites: @escaping @MainActor () -> Void) {
        self.environment = environment
        self.status = status
        self.onOpenFavorites = onOpenFavorites
        _host = State(initialValue: MovieListHost(environment.graph.movieListStore(initialCategory: .nowPlaying)))
    }

    var body: some View {
        NavigationStack {
            content
                .navigationTitle(Text(.tabMovies))
                .toolbar { limitedModeItem }
                .navigationDestination(for: MovieRoute.self) { route in
                    MovieDetailsScreen(environment: environment, movieId: route.movieId)
                        .movieZoomTransition(sourceID: route.movieId, in: transition)
                }
        }
        .task { await host.observe() }
    }

    private var content: some View {
        MovieListContent(
            state: host.state,
            health: status.state.health,
            transition: transition,
            send: host.send,
            onRefresh: host.refresh,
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
