import Foundation
import Shared

extension Movie {
    /// A VoiceOver summary: "Dune, 2024, Rated 7.8 out of 10", joined as a locale-aware list.
    var accessibilitySummary: String {
        accessibilityParts.formatted(.list(type: .and, width: .narrow))
    }

    /// The summary plus favorite state, for elements that also expose a favorite action.
    func accessibilitySummary(isFavorite: Bool) -> String {
        let parts = accessibilityParts + (isFavorite ? [String(localized: .favoriteStateOn)] : [])
        return parts.formatted(.list(type: .and, width: .narrow))
    }

    private var accessibilityParts: [String] {
        var parts = [title]
        if isUnreleased(), let date = releaseDate {
            parts.append(String(localized: .movieReleaseAccessibility(date.displayText)))
        } else {
            if let year = yearText { parts.append(year) }
            if hasRating { parts.append(String(localized: .movieRatingAccessibility(ratingText))) }
        }
        return parts
    }
}
