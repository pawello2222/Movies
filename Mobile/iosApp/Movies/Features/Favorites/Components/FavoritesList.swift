import Shared
import SwiftUI

struct FavoritesList: View {
    let favorites: [FavoriteItem]
    let transition: Namespace.ID
    let onRemove: (Int32) -> Void

    var body: some View {
        List {
            Section {
                ForEach(favorites, id: \.movie.id) { favorite in
                    row(for: favorite)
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
        .animation(Theme.Motion.listChange, value: favorites.map(\.movie.id))
    }

    private func row(for item: FavoriteItem) -> some View {
        let movie = item.movie
        return NavigationLink(value: MovieRoute(movieId: movie.id)) {
            FavoriteRow(item: item)
        }
        .matchedTransitionSource(id: movie.id, in: transition)
        .swipeActions(edge: .trailing, allowsFullSwipe: true) {
            removeButton(for: movie)
                .tint(Theme.Palette.destructive)
        }
        .contextMenu {
            removeButton(for: movie)
        }
    }

    private func removeButton(for movie: Movie) -> some View {
        Button(role: .destructive) {
            onRemove(movie.id)
        } label: {
            Label {
                Text(.actionRemove)
            } icon: {
                Image(systemName: "heart.slash")
            }
        }
    }
}
