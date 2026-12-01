import Shared
import SwiftUI

struct FavoritesList: View {
    let favorites: [FavoriteMovie]
    let transition: Namespace.ID
    let onRemove: (Int32) -> Void

    var body: some View {
        List {
            Section {
                ForEach(favorites, id: \.movie.id) { favorite in
                    row(for: favorite.movie)
                }
            } header: {
                Text(.favoritesCount(favorites.count))
            } footer: {
                Label {
                    Text(.favoritesFooter)
                } icon: {
                    Image(systemName: "iphone")
                }
                .font(.footnote)
            }
        }
        .listStyle(.insetGrouped)
        .animation(.default, value: favorites.map(\.movie.id))
    }

    private func row(for movie: Movie) -> some View {
        NavigationLink(value: MovieRoute(movieId: movie.id)) {
            FavoriteRow(movie: movie) { onRemove(movie.id) }
        }
        .matchedTransitionSource(id: movie.id, in: transition)
        .swipeActions(edge: .trailing, allowsFullSwipe: true) {
            Button(role: .destructive) {
                onRemove(movie.id)
            } label: {
                Label {
                    Text(.actionRemove)
                } icon: {
                    Image(systemName: "heart.slash")
                }
            }
            .tint(Theme.Palette.destructive)
        }
    }
}
