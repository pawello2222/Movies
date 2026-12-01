import Shared
import SwiftUI

/// The Movies tab: category filter, poster grid with infinite scrolling, and every loading / empty / error state.
struct MovieListScreen: View {
    let environment: AppEnvironment
    let status: AppStatusHost
    let onOpenFavorites: @MainActor () -> Void

    @State private var host: MovieListHost
    @State private var path: [MovieRoute] = []
    @Namespace private var transition

    init(environment: AppEnvironment, status: AppStatusHost, onOpenFavorites: @escaping @MainActor () -> Void) {
        self.environment = environment
        self.status = status
        self.onOpenFavorites = onOpenFavorites
        _host = State(initialValue: MovieListHost(environment.graph.movieListStore(initialCategory: .nowPlaying)))
    }

    var body: some View {
        NavigationStack(path: $path) {
            MovieListContent(
                state: host.state,
                health: status.state.health,
                transition: transition,
                send: host.send,
                onOpenFavorites: onOpenFavorites
            )
            .navigationTitle(Text(.tabMovies))
            .toolbar { limitedModeItem }
            .refreshable { await refresh() }
            .navigationDestination(for: MovieRoute.self) { route in
                MovieDetailsScreen(environment: environment, movieId: route.movieId)
                    .navigationTransition(.zoom(sourceID: route.movieId, in: transition))
            }
        }
        .task { await host.observe() }
    }

    @ToolbarContentBuilder
    private var limitedModeItem: some ToolbarContent {
        if status.state.health == .limited {
            ToolbarItem(placement: .topBarTrailing) {
                LimitedModeChip {
                    status.send(AppStatusIntentCheckAgain.shared)
                    host.send(MovieListIntentRefresh.shared)
                }
            }
        }
    }

    private func refresh() async {
        host.send(MovieListIntentRefresh.shared)
        await host.waitUntil { state in
            switch onEnum(of: state.status) {
            case .refreshing, .loadingFirstPage: false
            default: true
            }
        }
    }
}

struct MovieRoute: Hashable {
    let movieId: Int32
}
