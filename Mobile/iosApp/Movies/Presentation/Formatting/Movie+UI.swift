import Foundation
import Shared

extension ReleaseDate {
    var date: Date? {
        Calendar(identifier: .gregorian).date(from: DateComponents(year: Int(year), month: Int(month), day: Int(day)))
    }

    /// "Feb 12, 2027"
    var displayText: String {
        date?.formatted(.dateTime.month(.abbreviated).day().year()) ?? isoString
    }
}

extension Movie {
    var yearText: String? {
        releaseDate.map { String($0.year) }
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

    var posterURL: String? { posterUrl }
}

extension MovieDetails {
    /// "2h 16m"
    var runtimeText: String? {
        runtimeMinutes.map { Duration.seconds(Int64($0.int32Value) * 60).formatted(.units(allowed: [.hours, .minutes], width: .narrow)) }
    }
}
