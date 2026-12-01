import Shared
import SwiftUI

struct AppRootView: View {
    let container: DIContainer

    @State private var selection: AppTab = .movies
    @State private var status: AppStatusViewModel

    init(container: DIContainer) {
        self.container = container
        _status = State(initialValue: AppStatusViewModel(container.shared.appStatusStore()))
    }

    var body: some View {
        TabView(selection: $selection) {
            Tab(value: AppTab.movies) {
                MovieListScreen(container: container, status: status) { selection = .favorites }
                    .offlineIndicator(health: status.state.health)
            } label: {
                Label {
                    Text(.tabMovies)
                } icon: {
                    Image(systemName: "film.stack")
                }
            }
            Tab(value: AppTab.favorites) {
                FavoritesScreen(container: container) { selection = .movies }
                    .offlineIndicator(health: status.state.health)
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
