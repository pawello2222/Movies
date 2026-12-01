import Shared
import SwiftUI

/// "2024 · ★ 7.8", or "Coming Feb 12, 2027" for unreleased movies (see `Movie.meta(isUnreleased:)`).
struct MovieMetaText: View {
    let meta: MovieMeta

    var body: some View {
        content
            .font(.footnote)
            .monospacedDigit()
            .foregroundStyle(Theme.Palette.textSecondary)
            .lineLimit(1)
    }

    @ViewBuilder
    private var content: some View {
        switch meta {
        case .upcoming(let releaseDate):
            Text(.releaseComing(releaseDate))
        case .released(let year, let rating):
            HStack(spacing: Theme.Spacing.xs) {
                if let year {
                    Text(verbatim: year)
                }
                if year != nil, rating != nil {
                    Text(.metaSeparator)
                }
                if let rating {
                    Label {
                        Text(verbatim: rating)
                    } icon: {
                        Image(systemName: "star.fill").foregroundStyle(Theme.Palette.accent)
                    }
                    .labelStyle(AppCompactLabelStyle())
                }
            }
        }
    }
}
