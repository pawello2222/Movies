import Foundation
import Shared

// Display text derived from shared types. Release status (`isUnreleased`) always comes from the shared state, which
// decides it against the shared clock, so nothing here reads the wall clock. Every formatter takes a `locale` so tests
// can pin it; views use the default.

extension ReleaseDate {
    /// "Feb 12, 2027", in the locale's calendar.
    func displayText(locale: Locale = .autoupdatingCurrent) -> String {
        format(Date.FormatStyle.dateTime.month(.abbreviated).day().year(), locale: locale) ?? isoString
    }

    /// "2027", in the locale's calendar (so it agrees with `displayText`).
    func yearText(locale: Locale = .autoupdatingCurrent) -> String {
        format(Date.FormatStyle.dateTime.year(), locale: locale) ?? String(year)
    }

    /// A release date is a calendar day, not an instant: it is built and formatted in UTC so no time zone shifts it.
    private func format(_ style: Date.FormatStyle, locale: Locale) -> String? {
        var gregorian = Calendar(identifier: .gregorian)
        gregorian.timeZone = .gmt
        let components = DateComponents(year: Int(year), month: Int(month), day: Int(day))
        guard let date = gregorian.date(from: components) else { return nil }
        var style = style.locale(locale)
        style.calendar = locale.calendar
        style.timeZone = .gmt
        return date.formatted(style)
    }
}

/// The compact metadata under a movie's title in lists.
enum MovieMeta: Equatable {
    /// An unreleased movie shows when it comes out ("Coming Feb 12, 2027") in place of a rating.
    case upcoming(releaseDate: String)
    /// "2024 · ★ 7.8"; either part may be missing.
    case released(year: String?, rating: String?)
}

extension Movie {
    /// "7.8"
    func ratingText(locale: Locale = .autoupdatingCurrent) -> String {
        voteAverage.formatted(.number.precision(.fractionLength(1)).locale(locale))
    }

    /// The rating to show, or `nil` when nobody has rated the movie or it isn't out yet.
    func shownRating(isUnreleased: Bool, locale: Locale = .autoupdatingCurrent) -> String? {
        hasRating && !isUnreleased ? ratingText(locale: locale) : nil
    }

    func meta(isUnreleased: Bool, locale: Locale = .autoupdatingCurrent) -> MovieMeta {
        if isUnreleased, let releaseDate {
            return .upcoming(releaseDate: releaseDate.displayText(locale: locale))
        }
        return .released(
            year: releaseDate?.yearText(locale: locale),
            rating: shownRating(isUnreleased: isUnreleased, locale: locale)
        )
    }
}

extension MovieDetails {
    /// "2h 16m"
    func runtimeText(locale: Locale = .autoupdatingCurrent) -> String? {
        runtimeMinutes.map { minutes in
            Duration.seconds(Int64(minutes.int32Value) * 60)
                .formatted(.units(allowed: [.hours, .minutes], width: .narrow).locale(locale))
        }
    }
}

extension MovieDetailsState {
    /// "2024 · 2h 16m · Drama, Thriller"; an unreleased movie leads with its release date ("Feb 12, 2027 · …").
    func metaText(locale: Locale = .autoupdatingCurrent) -> String? {
        guard let movie = displayedMovie else { return nil }
        let date =
            isUnreleased
            ? movie.releaseDate?.displayText(locale: locale)
            : movie.releaseDate?.yearText(locale: locale)
        let genresText = genres.isEmpty ? nil : genres.formatted(.list(type: .and, width: .narrow).locale(locale))
        let parts = [date, details?.runtimeText(locale: locale), genresText].compactMap { $0 }
        return parts.isEmpty ? nil : parts.joined(separator: String(localized: .metaSeparatorSpaced))
    }
}

// MARK: - Accessibility

extension Movie {
    /// A VoiceOver summary: "Dune, 2024, Rated 7.8 out of 10" (plus "In Favorites" when `isFavorite`), joined as a
    /// locale-aware list.
    func accessibilitySummary(
        isUnreleased: Bool,
        isFavorite: Bool = false,
        locale: Locale = .autoupdatingCurrent
    ) -> String {
        var parts = [title]
        switch meta(isUnreleased: isUnreleased, locale: locale) {
        case .upcoming(let releaseDate):
            parts.append(String(localized: .movieReleaseAccessibility(releaseDate), formattedFor: locale))
        case .released(let year, let rating):
            if let year { parts.append(year) }
            if let rating { parts.append(String(localized: .movieRatingAccessibility(rating), formattedFor: locale)) }
        }
        if isFavorite { parts.append(String(localized: .favoriteStateOn, formattedFor: locale)) }
        return parts.formatted(.list(type: .and, width: .narrow).locale(locale))
    }

    /// "Rated 7.8 out of 10, 2,431 ratings", for the details rating line.
    func ratingAccessibilityLabel(locale: Locale = .autoupdatingCurrent) -> String {
        [
            String(localized: .movieRatingAccessibility(ratingText(locale: locale)), formattedFor: locale),
            String(localized: .detailsRatingCount(Int(voteCount)), formattedFor: locale),
        ]
        .formatted(.list(type: .and, width: .narrow).locale(locale))
    }
}

private extension String {
    /// A catalog string with its arguments formatted for `locale`.
    init(localized resource: LocalizedStringResource, formattedFor locale: Locale) {
        var resource = resource
        resource.locale = locale
        self.init(localized: resource)
    }
}
