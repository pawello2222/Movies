import Shared
import SwiftUI

struct RootView: View {
    let environment: AppEnvironment

    @State private var selection: AppTab = .movies
    @State private var status: AppStatusHost

    init(environment: AppEnvironment) {
        self.environment = environment
        _status = State(initialValue: AppStatusHost(environment.graph.appStatusStore()))
    }

    var body: some View {
        TabView(selection: $selection) {
            Tab(value: AppTab.movies) {
                MovieListScreen(environment: environment, status: status) { selection = .favorites }
                    .offlineIndicator(health: status.state.health)
            } label: {
                Label {
                    Text(.tabMovies)
                } icon: {
                    Image(systemName: "film.stack")
                }
            }
            Tab(value: AppTab.favorites) {
                FavoritesScreen(environment: environment) { selection = .movies }
                    .offlineIndicator(health: status.state.health)
            } label: {
                Label {
                    Text(.tabFavorites)
                } icon: {
                    Image(systemName: "heart")
                }
            }
        }
        .environment(\.posterPipeline, environment.posterPipeline)
        .task { await status.observe() }
    }
}
