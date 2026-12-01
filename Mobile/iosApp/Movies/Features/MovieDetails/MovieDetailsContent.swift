import Shared
import SwiftUI

struct MovieDetailsContent: View {
    let movie: Movie
    let status: DetailsStatus
    let onPlayTrailer: () -> Void
    let onRetry: () -> Void

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var hasAppeared = false

    private var details: MovieDetails? {
        (status as? DetailsStatusLoaded)?.details
    }

    var body: some View {
        ScrollView {
            VStack(spacing: Theme.Spacing.xl) {
                poster
                header
                    .opacity(hasAppeared ? 1 : 0)
                    .offset(y: hasAppeared || reduceMotion ? 0 : Theme.Motion.detailsContentOffset)
                lowerSection
                    .opacity(hasAppeared ? 1 : 0)
            }
            .padding(.horizontal, Theme.Spacing.screenMargin)
            .padding(.top, Theme.Spacing.l)
            .padding(.bottom, Theme.Spacing.huge)
        }
        .background { PosterBackdrop(url: movie.posterUrl) }
        .onAppear {
            withAnimation(Theme.Motion.appear) { hasAppeared = true }
        }
    }

    // MARK: - Header

    private var poster: some View {
        PosterImageView(url: movie.posterUrl, cornerRadius: Theme.Radius.heroPoster)
            .frame(width: Theme.Size.heroPosterWidth)
            .shadow(color: Theme.Shadow.heroColor, radius: Theme.Shadow.heroRadius, y: Theme.Shadow.heroOffsetY)
    }

    private var header: some View {
        VStack(spacing: Theme.Spacing.s) {
            Text(verbatim: movie.title)
                .font(.title.bold())
                .multilineTextAlignment(.center)
                .accessibilityAddTraits(.isHeader)
            metaLine
            if movie.hasRating {
                RatingLine(movie: movie)
            }
        }
        .frame(maxWidth: .infinity)
    }

    private var metaLine: some View {
        let parts = [
            movie.isUnreleased() ? movie.releaseDate?.displayText : movie.yearText,
            details?.runtimeText,
            details?.genresText,
        ].compactMap { $0 }
        return Text(verbatim: parts.joined(separator: String(localized: .metaSeparatorSpaced)))
            .font(.subheadline)
            .foregroundStyle(Theme.Palette.textSecondary)
            .multilineTextAlignment(.center)
    }

    // MARK: - Lower section

    @ViewBuilder
    private var lowerSection: some View {
        switch onEnum(of: status) {
        case .loading:
            OverviewSection(text: movie.overview, isLoading: movie.overview.isEmpty)
        case .loaded(let loaded):
            if loaded.details.trailer != nil {
                playTrailerButton
            }
            OverviewSection(text: loaded.details.movie.overview, isLoading: false)
        case .failed:
            if !movie.overview.isEmpty {
                OverviewSection(text: movie.overview, isLoading: false)
            }
            AppInlineErrorCard(
                title: .detailsErrorTitle,
                message: .detailsErrorMessage,
                actionTitle: .actionTryAgain,
                action: onRetry
            )
        }
    }

    private var playTrailerButton: some View {
        Button(action: onPlayTrailer) {
            Label {
                Text(.detailsPlayTrailer)
            } icon: {
                Image(systemName: "play.fill")
            }
            .font(.headline)
            .frame(maxWidth: .infinity, minHeight: Theme.Size.primaryButtonHeight)
        }
        .buttonStyle(.borderedProminent)
        .buttonBorderShape(.capsule)
        .foregroundStyle(Theme.Palette.onAccent)
    }
}

/// "★ 7.8 / 10 · 2,431 ratings", stacking vertically when it doesn't fit (large text).
private struct RatingLine: View {
    let movie: Movie

    var body: some View {
        ViewThatFits {
            HStack(spacing: Theme.Spacing.s) {
                score; count
            }
            VStack(spacing: Theme.Spacing.xs) {
                score; count
            }
        }
        .monospacedDigit()
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(
            Text(
                verbatim: [
                    String(localized: .movieRatingAccessibility(movie.ratingText)),
                    String(localized: .detailsRatingCount(Int(movie.voteCount))),
                ].formatted(.list(type: .and, width: .narrow))
            )
        )
    }

    private var score: some View {
        Label {
            Text(.detailsRatingValue(movie.ratingText)).font(.headline)
        } icon: {
            Image(systemName: "star.fill").foregroundStyle(Theme.Palette.accent)
        }
        .labelStyle(AppCompactLabelStyle())
    }

    private var count: some View {
        Text(.detailsRatingCount(Int(movie.voteCount)))
            .font(.subheadline)
            .foregroundStyle(Theme.Palette.textSecondary)
    }
}

private struct OverviewSection: View {
    let text: String
    let isLoading: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: Theme.Spacing.s) {
            Text(.detailsOverview)
                .font(.title3.weight(.semibold))
                .accessibilityAddTraits(.isHeader)
            content(for: text)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    @ViewBuilder
    private func content(for text: String) -> some View {
        if isLoading {
            VStack(alignment: .leading, spacing: Theme.Spacing.s) {
                ForEach(0..<4, id: \.self) { line in
                    Capsule()
                        .fill(Theme.Palette.skeleton)
                        .frame(height: Theme.Size.skeletonLineHeight)
                        .padding(.trailing, line == 3 ? Theme.Size.heroPosterWidth / 2 : 0)
                }
            }
            .shimmer()
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(Text(.loadingDetails))
        } else if text.isEmpty {
            Text(.detailsOverviewEmpty).font(.body).foregroundStyle(Theme.Palette.textSecondary)
        } else {
            Text(verbatim: text).font(.body)
        }
    }
}
