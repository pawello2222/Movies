import Shared
import SwiftUI

struct RootView: View {
    let environment: AppEnvironment

    var body: some View {
        TabView {
            Tab {
                MovieListScreen(environment: environment)
            } label: {
                Label { Text(.tabMovies) } icon: { Image(systemName: "film.stack") }
            }
            Tab {
                FavoritesScreen(environment: environment)
            } label: {
                Label { Text(.tabFavorites) } icon: { Image(systemName: "heart") }
            }
        }
    }
}
