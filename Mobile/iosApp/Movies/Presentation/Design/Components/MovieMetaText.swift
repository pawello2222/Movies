import Shared
import SwiftUI

/// "2024 · ★ 7.8", or "Coming Feb 12, 2027" for unreleased movies.
struct MovieMetaText: View {
    let movie: Movie

    var body: some View {
        content
            .font(.footnote)
            .monospacedDigit()
            .foregroundStyle(Theme.Palette.textSecondary)
            .lineLimit(1)
    }

    @ViewBuilder
    private var content: some View {
        if movie.isUnreleased(), let date = movie.releaseDate {
            Text(.releaseComing(date.displayText))
        } else {
            HStack(spacing: Theme.Spacing.xs) {
                if let year = movie.yearText {
                    Text(verbatim: year)
                }
                if movie.yearText != nil, movie.hasRating {
                    Text(.metaSeparator)
                }
                if movie.hasRating {
                    Label {
                        Text(verbatim: movie.ratingText)
                    } icon: {
                        Image(systemName: "star.fill").foregroundStyle(Theme.Palette.accent)
                    }
                    .labelStyle(AppCompactLabelStyle())
                }
            }
        }
    }
}
