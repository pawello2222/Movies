import Foundation
import Shared
import Testing
@testable import Movies

struct MovieFormattingTests {
    private func movie(releaseDate: ReleaseDate?, voteCount: Int32 = 10) -> Movie {
        Movie(
            id: 1,
            title: "Title",
            overview: "",
            releaseDate: releaseDate,
            voteAverage: 7.84,
            voteCount: voteCount,
            posterUrl: nil,
            backdropUrl: nil
        )
    }

    @Test func yearComesFromTheReleaseDate() {
        #expect(movie(releaseDate: ReleaseDate(year: 2024, month: 5, day: 1)).yearText == "2024")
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

    @Test func ratingUsesOneDecimalPlace() {
        let expected = 7.84.formatted(.number.precision(.fractionLength(1)))

        #expect(movie(releaseDate: nil).ratingText == expected)
    }
}

struct LocalizationTests {
    @Test func everyCategoryHasATitleAndEmptyTitle() {
        let keys = MovieCategory.displayOrder.map { String(describing: $0.title.key) }

        #expect(MovieCategory.displayOrder == [.nowPlaying, .upcoming, .topRated])
        #expect(Set(keys).count == 3)
    }

    @Test func errorsMapToActionableMessages() {
        #expect(DataErrorNetwork.shared.message.key == LocalizedStringResource.errorMessageNetwork.key)
        #expect(DataErrorTimeout.shared.message.key == LocalizedStringResource.errorMessageTimeout.key)
        #expect(DataErrorUnauthorized.shared.message.key == LocalizedStringResource.errorMessageUnauthorized.key)
        #expect(DataErrorNotConfigured.shared.message.key == LocalizedStringResource.errorMessageNotConfigured.key)
        #expect(DataErrorServer(statusCode: 502).message.key == LocalizedStringResource.errorMessageServer.key)
        #expect(DataErrorNotFound.shared.message.key == LocalizedStringResource.errorMessageGeneric.key)
    }

    @Test func inlineErrorsUseShortMessages() {
        #expect(DataErrorTimeout.shared.shortMessage.key == LocalizedStringResource.pagingErrorMessageTimeout.key)
        #expect(DataErrorNetwork.shared.shortMessage.key == LocalizedStringResource.pagingErrorMessageNetwork.key)
        #expect(DataErrorSerialization.shared.shortMessage.key == LocalizedStringResource.pagingErrorMessageGeneric.key)
    }
}
