import Shared
import SwiftUI

struct FavoritesScreen: View {
    @State private var host: FavoritesHost

    init(environment: AppEnvironment) {
        _host = State(initialValue: FavoritesHost(environment.graph.favoritesStore()))
    }

    var body: some View {
        NavigationStack {
            List(host.state.favorites, id: \.movie.id) { favorite in
                Text(favorite.movie.title)
            }
            .navigationTitle(Text(.tabFavorites))
        }
        .task { await host.observe() }
    }
}
