import Shared
import SwiftUI

/// Details for one movie: the cached snapshot renders instantly; overview extras and the trailer load after.
struct MovieDetailsScreen: View {
    @State private var viewModel: MovieDetailsViewModel
    @State private var isPlayingTrailer = false

    init(container: DIContainer, movieId: Int32) {
        _viewModel = State(initialValue: MovieDetailsViewModel(container.shared.movieDetailsStore(movieId: movieId)))
    }

    var body: some View {
        content
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { favoriteItem }
            .sheet(isPresented: $isPlayingTrailer) {
                if let trailer = viewModel.state.details?.trailer {
                    TrailerPlayerView(trailer: trailer)
                }
            }
            .task { await viewModel.observe() }
    }

    @ViewBuilder
    private var content: some View {
        if let movie = viewModel.state.displayedMovie {
            MovieDetailsContent(
                movie: movie,
                status: viewModel.state.status,
                onPlayTrailer: { isPlayingTrailer = true },
                onRetry: { viewModel.send(MovieDetailsIntentRetry.shared) }
            )
        } else if case .failed(let failure) = onEnum(of: viewModel.state.status) {
            AppStateView(
                systemImage: "film",
                title: .detailsUnavailableTitle,
                message: failure.error.message,
                primary: .init(title: .actionTryAgain) { viewModel.send(MovieDetailsIntentRetry.shared) }
            )
        } else {
            ProgressView()
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .accessibilityLabel(Text(.loadingDetails))
        }
    }

    @ToolbarContentBuilder
    private var favoriteItem: some ToolbarContent {
        if viewModel.state.displayedMovie != nil {
            ToolbarItem(placement: .topBarTrailing) {
                FavoriteButton(isFavorite: viewModel.state.isFavorite) {
                    viewModel.send(MovieDetailsIntentToggleFavorite.shared)
                }
            }
        }
    }
}
