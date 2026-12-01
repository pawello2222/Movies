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
                    Text(verbatim: "·")
                }
                if movie.hasRating {
                    Label {
                        Text(verbatim: movie.ratingText)
                    } icon: {
                        Image(systemName: "star.fill").foregroundStyle(Theme.Palette.accent)
                    }
                    .labelStyle(CompactLabelStyle())
                }
            }
        }
    }
}

extension Movie {
    /// A VoiceOver summary: "Dune, 2024, Rated 7.8 out of 10".
    var accessibilitySummary: Text {
        var parts = [Text(verbatim: title)]
        if isUnreleased(), let date = releaseDate {
            parts.append(Text(.movieReleaseAccessibility(date.displayText)))
        } else {
            if let year = yearText { parts.append(Text(verbatim: year)) }
            if hasRating { parts.append(Text(.movieRatingAccessibility(ratingText))) }
        }
        return parts.dropFirst().reduce(parts[0]) { $0 + Text(verbatim: ", ") + $1 }
    }
}

/// Icon and title with a tight gap, for inline metadata.
struct CompactLabelStyle: LabelStyle {
    func makeBody(configuration: Configuration) -> some View {
        HStack(spacing: Theme.Spacing.xxs) {
            configuration.icon.imageScale(.small)
            configuration.title
        }
    }
}
