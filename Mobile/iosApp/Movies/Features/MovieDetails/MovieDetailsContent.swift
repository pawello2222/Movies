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
                PosterImage(url: movie.posterUrl, targetWidth: Theme.Size.heroPosterWidth, cornerRadius: Theme.Radius.heroPoster)
                    .frame(width: Theme.Size.heroPosterWidth)
                    .shadow(color: .black.opacity(0.25), radius: 24, y: 12)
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

    private var header: some View {
        VStack(spacing: Theme.Spacing.s) {
            Text(verbatim: movie.title)
                .font(.title.bold())
                .multilineTextAlignment(.center)
                .accessibilityAddTraits(.isHeader)
            metaLine
            if movie.hasRating {
                ratingLine
            }
        }
        .frame(maxWidth: .infinity)
    }

    private var metaLine: some View {
        let parts = [
            movie.isUnreleased() ? movie.releaseDate?.displayText : movie.yearText,
            details?.runtimeText,
            details?.genres.prefix(2).joined(separator: ", "),
        ].compactMap { $0 }.filter { !$0.isEmpty }
        return Text(verbatim: parts.joined(separator: " · "))
            .font(.subheadline)
            .foregroundStyle(Theme.Palette.textSecondary)
            .multilineTextAlignment(.center)
    }

    private var ratingLine: some View {
        HStack(spacing: Theme.Spacing.s) {
            Label {
                Text(verbatim: movie.ratingText).font(.headline) + Text(verbatim: " ") + Text(.detailsRatingScale).font(.subheadline)
            } icon: {
                Image(systemName: "star.fill").foregroundStyle(Theme.Palette.accent)
            }
            .labelStyle(CompactLabelStyle())
            Text(.detailsRatingCount(Int(movie.voteCount)))
                .font(.subheadline)
                .foregroundStyle(Theme.Palette.textSecondary)
        }
        .monospacedDigit()
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(.movieRatingAccessibility(movie.ratingText)) + Text(verbatim: ", ") + Text(.detailsRatingCount(Int(movie.voteCount))))
    }

    @ViewBuilder
    private var lowerSection: some View {
        switch onEnum(of: status) {
        case .loading:
            overview(text: movie.overview, isLoading: movie.overview.isEmpty)
        case .loaded(let loaded):
            if loaded.details.trailer != nil {
                Button(action: onPlayTrailer) {
                    Label { Text(.detailsPlayTrailer) } icon: { Image(systemName: "play.fill") }
                        .font(.headline)
                        .frame(maxWidth: .infinity, minHeight: Theme.Size.primaryButtonHeight)
                }
                .buttonStyle(.borderedProminent)
                .buttonBorderShape(.capsule)
                .foregroundStyle(Theme.Palette.onAccent)
            }
            overview(text: loaded.details.movie.overview, isLoading: false)
        case .failed:
            if !movie.overview.isEmpty {
                overview(text: movie.overview, isLoading: false)
            }
            InlineErrorCard(
                title: .detailsErrorTitle,
                message: .detailsErrorMessage,
                actionTitle: .actionTryAgain,
                action: onRetry
            )
        }
    }

    private func overview(text: String, isLoading: Bool) -> some View {
        VStack(alignment: .leading, spacing: Theme.Spacing.s) {
            Text(.detailsOverview)
                .font(.title3.weight(.semibold))
                .accessibilityAddTraits(.isHeader)
            if isLoading {
                VStack(alignment: .leading, spacing: Theme.Spacing.s) {
                    ForEach(0..<4, id: \.self) { line in
                        Capsule().fill(Theme.Palette.surface).frame(height: 12)
                            .padding(.trailing, line == 3 ? Theme.Spacing.huge * 3 : 0)
                    }
                }
                .shimmer()
                .accessibilityHidden(true)
            } else if text.isEmpty {
                Text(.detailsOverviewEmpty).font(.body).foregroundStyle(Theme.Palette.textSecondary)
            } else {
                Text(verbatim: text).font(.body)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// A heavily blurred, faded copy of the poster behind the details content.
private struct PosterBackdrop: View {
    let url: String?

    var body: some View {
        GeometryReader { proxy in
            PosterImage(url: url, targetWidth: Theme.Size.thumbnailWidth, cornerRadius: 0)
                .frame(width: proxy.size.width)
                .blur(radius: 50)
                .opacity(0.45)
                .mask(LinearGradient(colors: [.black, .clear], startPoint: .top, endPoint: .center))
        }
        .ignoresSafeArea()
        .accessibilityHidden(true)
    }
}
