import Shared
import SwiftUI

/// The Favorites tab. Reads from the local store only, so it is fully usable offline.
struct FavoritesScreen: View {
    let environment: AppEnvironment
    let onBrowseMovies: @MainActor () -> Void

    @State private var host: FavoritesHost
    @Namespace private var transition

    init(environment: AppEnvironment, onBrowseMovies: @escaping @MainActor () -> Void) {
        self.environment = environment
        self.onBrowseMovies = onBrowseMovies
        _host = State(initialValue: FavoritesHost(environment.graph.favoritesStore()))
    }

    var body: some View {
        NavigationStack {
            content
                .navigationTitle(Text(.tabFavorites))
                .navigationDestination(for: MovieRoute.self) { route in
                    MovieDetailsScreen(environment: environment, movieId: route.movieId)
                        .navigationTransition(.zoom(sourceID: route.movieId, in: transition))
                }
        }
        .task { await host.observe() }
    }

    @ViewBuilder
    private var content: some View {
        if host.state.isEmpty {
            StateView(
                systemImage: "heart",
                title: .favoritesEmptyTitle,
                message: .favoritesEmptyMessage,
                primary: .init(title: .actionBrowseMovies, perform: onBrowseMovies)
            )
        } else {
            list
        }
    }

    private var list: some View {
        List {
            Section {
                ForEach(host.state.favorites, id: \.movie.id) { favorite in
                    NavigationLink(value: MovieRoute(movieId: favorite.movie.id)) {
                        FavoriteRow(movie: favorite.movie) { remove(favorite.movie.id) }
                    }
                    .matchedTransitionSource(id: favorite.movie.id, in: transition)
                    .swipeActions(edge: .trailing, allowsFullSwipe: true) {
                        Button(role: .destructive) { remove(favorite.movie.id) } label: {
                            Label { Text(.actionRemove) } icon: { Image(systemName: "heart.slash") }
                        }
                        .tint(Theme.Palette.destructive)
                    }
                }
            } header: {
                Text(.favoritesCount(host.state.favorites.count))
            } footer: {
                Label { Text(.favoritesFooter) } icon: { Image(systemName: "iphone") }
                    .font(.footnote)
            }
        }
        .listStyle(.insetGrouped)
        .animation(.default, value: host.state.favorites.map(\.movie.id))
    }

    private func remove(_ movieId: Int32) {
        host.send(FavoritesIntentRemove(movieId: movieId))
    }
}

private struct FavoriteRow: View {
    let movie: Movie
    let onRemove: () -> Void

    var body: some View {
        HStack(spacing: Theme.Spacing.m) {
            PosterImage(url: movie.posterUrl, targetWidth: Theme.Size.thumbnailWidth, cornerRadius: Theme.Radius.thumbnail)
                .frame(width: Theme.Size.thumbnailWidth)
            VStack(alignment: .leading, spacing: Theme.Spacing.xs) {
                Text(verbatim: movie.title)
                    .font(.headline)
                    .lineLimit(1)
                MovieMetaText(movie: movie)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(movie.accessibilitySummary)
            FavoriteButton(isFavorite: true, action: onRemove)
        }
        .padding(.vertical, Theme.Spacing.xxs)
    }
}
