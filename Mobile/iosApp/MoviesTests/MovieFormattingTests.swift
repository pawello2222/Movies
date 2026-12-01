import Foundation
import Shared
import Testing

@testable import Movies

struct MovieFormattingTests {
    private func movie(releaseDate: ReleaseDate?, voteCount: Int32 = 10, voteAverage: Double = 7.84) -> Movie {
        Movie(
            id: 1,
            title: "Title",
            overview: "",
            releaseDate: releaseDate,
            voteAverage: voteAverage,
            voteCount: voteCount,
            posterUrl: nil,
            backdropUrl: nil
        )
    }

    @Test func yearComesFromTheReleaseDate() {
        let year = movie(releaseDate: ReleaseDate(year: 2024, month: 5, day: 1)).yearText

        #expect(year?.contains("2024") == true)
        #expect(movie(releaseDate: nil).yearText == nil)
    }

    @Test func futureReleasesAreUnreleased() throws {
        let now = try #require(ReleaseDate(year: 2026, month: 12, day: 1).date)

        #expect(movie(releaseDate: ReleaseDate(year: 2026, month: 12, day: 2)).isUnreleased(now: now))
        #expect(!movie(releaseDate: ReleaseDate(year: 2026, month: 11, day: 30)).isUnreleased(now: now))
        #expect(!movie(releaseDate: nil).isUnreleased(now: now))
    }

    @Test func ratingIsHiddenWithoutVotes() {
        #expect(movie(releaseDate: nil, voteCount: 0).hasRating == false)
        #expect(movie(releaseDate: nil, voteCount: 3).hasRating)
    }

    @Test func ratingRoundsToOneDecimalPlace() {
        let text = movie(releaseDate: nil, voteAverage: 7.84).ratingText

        #expect(text == "7.8" || text == "7,8")
    }

    @Test func releaseDateTextContainsTheYear() {
        #expect(ReleaseDate(year: 2027, month: 2, day: 12).displayText.contains("2027"))
    }

    @Test func accessibilitySummaryMentionsTitleAndFavoriteState() {
        let saved = movie(releaseDate: ReleaseDate(year: 2024, month: 5, day: 1))

        let summary = saved.accessibilitySummary(isFavorite: true)

        #expect(summary.hasPrefix("Title"))
        #expect(summary.contains(String(localized: .favoriteStateOn)))
        #expect(!saved.accessibilitySummary.contains(String(localized: .favoriteStateOn)))
    }
}
