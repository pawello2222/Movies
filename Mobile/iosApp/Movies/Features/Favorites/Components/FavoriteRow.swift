import Shared
import SwiftUI

/// Thumbnail, title and metadata, with a heart to remove. Stacks vertically at accessibility text sizes.
struct FavoriteRow: View {
    let movie: Movie
    let onRemove: () -> Void

    @Environment(\.dynamicTypeSize) private var dynamicTypeSize

    var body: some View {
        let layout =
            dynamicTypeSize.isAccessibilitySize
            ? AnyLayout(VStackLayout(alignment: .leading, spacing: Theme.Spacing.s))
            : AnyLayout(HStackLayout(spacing: Theme.Spacing.m))
        layout {
            PosterImageView(url: movie.posterUrl, cornerRadius: Theme.Radius.thumbnail)
                .frame(width: Theme.Size.thumbnailWidth)
            texts
            FavoriteButton(isFavorite: true, action: onRemove)
        }
        .padding(.vertical, Theme.Spacing.xxs)
    }

    private var texts: some View {
        VStack(alignment: .leading, spacing: Theme.Spacing.xs) {
            Text(verbatim: movie.title)
                .font(.headline)
                .lineLimit(dynamicTypeSize.isAccessibilitySize ? nil : 1)
            MovieMetaText(movie: movie)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(verbatim: movie.accessibilitySummary))
    }
}
