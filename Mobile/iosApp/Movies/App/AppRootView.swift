import Shared
import SwiftUI

struct AppRootView: View {
    let container: DIContainer

    @State private var selection: AppTab = .movies
    @State private var statusStorage = LazyViewModel<AppStatusViewModel>()

    private var status: AppStatusViewModel { statusStorage(container.makeAppStatusViewModel) }

    var body: some View {
        let health = status.state.health
        TabView(selection: $selection) {
            Tab(value: AppTab.movies) {
                MovieListScreen(
                    makeViewModel: container.makeMovieListViewModel,
                    makeDetailsViewModel: container.makeMovieDetailsViewModel,
                    isLimitedMode: health == .limited,
                    onCheckAgain: { status.send(AppStatusIntentCheckAgain.shared) },
                    onOpenFavorites: { selection = .favorites }
                )
                .offlineIndicator(health: health)
            } label: {
                Label {
                    Text(.tabMovies)
                } icon: {
                    Image(systemName: "film.stack")
                }
            }
            Tab(value: AppTab.favorites) {
                FavoritesScreen(
                    makeViewModel: container.makeFavoritesViewModel,
                    makeDetailsViewModel: container.makeMovieDetailsViewModel,
                    onBrowseMovies: { selection = .movies }
                )
                .offlineIndicator(health: health)
            } label: {
                Label {
                    Text(.tabFavorites)
                } icon: {
                    Image(systemName: "heart")
                }
            }
        }
        .environment(\.posterImageLoader, container.posterImageLoader)
        .task { await status.observe() }
    }
}
