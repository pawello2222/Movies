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

    private let enUS = Locale(identifier: "en_US")

    @Test func releaseDatesFormatInTheLocale() {
        let date = ReleaseDate(year: 2027, month: 2, day: 12)

        #expect(date.displayText(locale: enUS) == "Feb 12, 2027")
        #expect(date.yearText(locale: enUS) == "2027")
    }

    @Test func unreleasedMoviesShowTheirReleaseDateInsteadOfARating() {
        let upcoming = movie(releaseDate: ReleaseDate(year: 2027, month: 2, day: 12))

        #expect(upcoming.meta(isUnreleased: true, locale: enUS) == .upcoming(releaseDate: "Feb 12, 2027"))
        #expect(upcoming.meta(isUnreleased: false, locale: enUS) == .released(year: "2027", rating: "7.8"))
    }

    @Test func ratingIsHiddenWithoutVotes() {
        #expect(movie(releaseDate: nil, voteCount: 0).meta(isUnreleased: false) == .released(year: nil, rating: nil))
    }

    @Test func ratingRoundsToOneDecimalPlaceInTheLocale() {
        #expect(movie(releaseDate: nil, voteAverage: 7.84).ratingText(locale: enUS) == "7.8")
        #expect(movie(releaseDate: nil, voteAverage: 7.84).ratingText(locale: Locale(identifier: "pl_PL")) == "7,8")
    }

    @Test func accessibilitySummaryListsTitleYearRatingAndFavoriteState() {
        let saved = movie(releaseDate: ReleaseDate(year: 2024, month: 5, day: 1))

        #expect(
            saved.accessibilitySummary(isUnreleased: false, isFavorite: true, locale: enUS)
                == "Title, 2024, Rated 7.8 out of 10, In Favorites"
        )
        #expect(saved.accessibilitySummary(isUnreleased: false, locale: enUS) == "Title, 2024, Rated 7.8 out of 10")
    }

    @Test func contentLanguageComesFromTheLocale() {
        #expect(DIContainer.contentLanguage(for: Locale(identifier: "pl_PL")) == "pl-PL")
        #expect(DIContainer.contentLanguage(for: Locale(identifier: "de")) == "de")
        #expect(DIContainer.contentLanguage(for: Locale(identifier: "")) == "en-US")
    }
}
