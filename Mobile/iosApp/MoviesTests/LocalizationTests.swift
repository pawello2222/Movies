import Foundation
import Shared
import Testing

@testable import Movies

struct LocalizationTests {
    @Test func categoriesHaveDistinctTitlesAndEmptyTitles() {
        let titles = MovieCategory.displayOrder.map { String(describing: $0.title.key) }
        let emptyTitles = MovieCategory.displayOrder.map { String(describing: $0.emptyTitle.key) }

        #expect(MovieCategory.displayOrder == [.nowPlaying, .upcoming, .topRated])
        #expect(Set(titles).count == 3)
        #expect(Set(emptyTitles).count == 3)
    }

    @Test func errorsMapToActionableMessages() {
        #expect(DataErrorNetwork.shared.message.key == LocalizedStringResource.errorMessageNetwork.key)
        #expect(DataErrorTimeout.shared.message.key == LocalizedStringResource.errorMessageTimeout.key)
        #expect(DataErrorUnauthorized.shared.message.key == LocalizedStringResource.errorMessageUnauthorized.key)
        #expect(DataErrorNotConfigured.shared.message.key == LocalizedStringResource.errorMessageNotConfigured.key)
        #expect(DataErrorServer(statusCode: 502).message.key == LocalizedStringResource.errorMessageServer.key)
        #expect(DataErrorStorage.shared.message.key == LocalizedStringResource.errorMessageStorage.key)
        #expect(DataErrorNotFound.shared.message.key == LocalizedStringResource.errorMessageGeneric.key)
        #expect(DataErrorClient(statusCode: 400).message.key == LocalizedStringResource.errorMessageGeneric.key)
    }

    @Test func inlineErrorsUseShortMessages() {
        #expect(DataErrorTimeout.shared.shortMessage.key == LocalizedStringResource.pagingErrorMessageTimeout.key)
        #expect(DataErrorNetwork.shared.shortMessage.key == LocalizedStringResource.pagingErrorMessageNetwork.key)
        #expect(DataErrorSerialization.shared.shortMessage.key == LocalizedStringResource.pagingErrorMessageGeneric.key)
        #expect(DataErrorStorage.shared.shortMessage.key == LocalizedStringResource.pagingErrorMessageGeneric.key)
    }
}
