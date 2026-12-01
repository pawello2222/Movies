import Shared
import SwiftUI

/// A grid cell: poster with a floating heart, title (2 lines) and metadata.
struct MovieCard: View {
    let item: MovieListItem
    let onToggleFavorite: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: Theme.Spacing.s) {
            PosterImage(url: item.movie.posterUrl, targetWidth: Theme.Size.gridPosterWidth)
                .overlay(alignment: .topTrailing) {
                    FavoriteButton(isFavorite: item.isFavorite, style: .glass, action: onToggleFavorite)
                        .padding(Theme.Spacing.xxs)
                }
            VStack(alignment: .leading, spacing: Theme.Spacing.xxs) {
                Text(verbatim: item.movie.title)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(.primary)
                    .lineLimit(2, reservesSpace: true)
                    .multilineTextAlignment(.leading)
                MovieMetaText(movie: item.movie)
            }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(item.movie.accessibilitySummary)
            .accessibilityAddTraits(.isButton)
        }
    }
}

/// A placeholder cell shown while the first page loads.
struct MovieCardSkeleton: View {
    var body: some View {
        VStack(alignment: .leading, spacing: Theme.Spacing.s) {
            RoundedRectangle(cornerRadius: Theme.Radius.poster, style: .continuous)
                .fill(Theme.Palette.surface)
                .aspectRatio(Theme.Size.posterAspectRatio, contentMode: .fit)
            Capsule().fill(Theme.Palette.surface).frame(height: 12).padding(.trailing, Theme.Spacing.xxl)
            Capsule().fill(Theme.Palette.surface).frame(width: 64, height: 10)
        }
        .shimmer()
        .accessibilityHidden(true)
    }
}
