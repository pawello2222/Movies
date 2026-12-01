import Shared
import SwiftUI

struct MovieListScreen: View {
    @State private var host: MovieListHost

    init(environment: AppEnvironment) {
        _host = State(initialValue: MovieListHost(environment.graph.movieListStore(initialCategory: .nowPlaying)))
    }

    var body: some View {
        NavigationStack {
            List(host.state.items, id: \.movie.id) { item in
                Text(item.movie.title)
            }
            .navigationTitle(Text(.tabMovies))
        }
        .task { await host.observe() }
    }
}
