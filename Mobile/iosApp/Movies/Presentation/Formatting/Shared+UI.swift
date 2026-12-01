import Foundation
import Shared

extension ReleaseDate {
    var date: Date? {
        Calendar(identifier: .gregorian).date(from: DateComponents(year: Int(year), month: Int(month), day: Int(day)))
    }

    /// "Feb 12, 2027", in the user's calendar and locale.
    var displayText: String {
        date?.formatted(.dateTime.month(.abbreviated).day().year()) ?? isoString
    }

    /// "2027", in the user's calendar (so it agrees with `displayText`).
    var yearText: String {
        date?.formatted(.dateTime.year()) ?? String(year)
    }
}

extension Movie {
    var yearText: String? {
        releaseDate?.yearText
    }

    /// "7.8"
    var ratingText: String {
        voteAverage.formatted(.number.precision(.fractionLength(1)))
    }

    var hasRating: Bool {
        voteCount > 0
    }

    /// Upcoming movies show their release date in place of a rating.
    func isUnreleased(now: Date = .now) -> Bool {
        guard let date = releaseDate?.date else { return false }
        return date > now
    }
}

extension MovieDetails {
    /// "2h 16m"
    var runtimeText: String? {
        runtimeMinutes.map { minutes in
            Duration.seconds(Int64(minutes.int32Value) * 60)
                .formatted(.units(allowed: [.hours, .minutes], width: .narrow))
        }
    }

    /// "Drama, Thriller", joined as a locale-aware list.
    var genresText: String? {
        let names = Array(genres.prefix(2))
        return names.isEmpty ? nil : names.formatted(.list(type: .and, width: .narrow))
    }
}
