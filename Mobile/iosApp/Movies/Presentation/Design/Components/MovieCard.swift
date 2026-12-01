import Shared
import SwiftUI

/// A grid cell: poster with a floating heart, title (2 lines) and metadata.
struct MovieCard: View {
    let item: MovieListItem
    let onToggleFavorite: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: Theme.Spacing.s) {
            poster
            caption
        }
    }

    private var poster: some View {
        PosterImageView(url: item.movie.posterUrl)
            .overlay(alignment: .topTrailing) {
                FavoriteButton(isFavorite: item.isFavorite, style: .glass, action: onToggleFavorite)
            }
    }

    private var caption: some View {
        VStack(alignment: .leading, spacing: Theme.Spacing.xxs) {
            Text(verbatim: item.movie.title)
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(.primary)
                .lineLimit(2, reservesSpace: true)
                .multilineTextAlignment(.leading)
            MovieMetaText(meta: item.movie.meta(isUnreleased: item.isUnreleased))
        }
    }
}
