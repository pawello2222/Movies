import Shared
import SwiftUI

/// Details for one movie: the cached snapshot renders instantly; overview extras and the trailer load after.
struct MovieDetailsScreen: View {
    @State private var host: MovieDetailsHost
    @State private var isPlayingTrailer = false

    init(environment: AppEnvironment, movieId: Int32) {
        _host = State(initialValue: MovieDetailsHost(environment.graph.movieDetailsStore(movieId: movieId)))
    }

    var body: some View {
        content
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { favoriteItem }
            .sheet(isPresented: $isPlayingTrailer) {
                if let trailer = host.state.details?.trailer {
                    TrailerPlayerView(trailer: trailer)
                }
            }
            .task { await host.observe() }
    }

    @ViewBuilder
    private var content: some View {
        if let movie = host.state.displayedMovie {
            MovieDetailsContent(
                movie: movie,
                status: host.state.status,
                onPlayTrailer: { isPlayingTrailer = true },
                onRetry: { host.send(MovieDetailsIntentRetry.shared) }
            )
        } else {
            unavailable
        }
    }

    @ViewBuilder
    private var unavailable: some View {
        switch onEnum(of: host.state.status) {
        case .loading:
            ProgressView().frame(maxWidth: .infinity, maxHeight: .infinity)
        case .failed(let failure):
            StateView(
                systemImage: "film",
                title: .detailsUnavailableTitle,
                message: failure.error.message,
                primary: .init(title: .actionTryAgain) { host.send(MovieDetailsIntentRetry.shared) }
            )
        case .loaded:
            EmptyView()
        }
    }

    @ToolbarContentBuilder
    private var favoriteItem: some ToolbarContent {
        if host.state.displayedMovie != nil {
            ToolbarItem(placement: .topBarTrailing) {
                FavoriteButton(isFavorite: host.state.isFavorite) {
                    host.send(MovieDetailsIntentToggleFavorite.shared)
                }
            }
        }
    }
}
