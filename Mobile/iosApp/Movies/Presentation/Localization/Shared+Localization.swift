import Foundation
import Shared

extension MovieCategory {
    static let displayOrder: [MovieCategory] = [.nowPlaying, .upcoming, .topRated]

    var title: LocalizedStringResource {
        switch self {
        case .nowPlaying: .categoryNowPlaying
        case .upcoming: .categoryUpcoming
        case .topRated: .categoryTopRated
        }
    }

    var emptyTitle: LocalizedStringResource {
        switch self {
        case .nowPlaying: .moviesEmptyTitleNowPlaying
        case .upcoming: .moviesEmptyTitleUpcoming
        case .topRated: .moviesEmptyTitleTopRated
        }
    }
}

extension DataError {
    /// A full-sentence explanation for full-screen error states.
    var message: LocalizedStringResource {
        switch onEnum(of: self) {
        case .network: .errorMessageNetwork
        case .timeout: .errorMessageTimeout
        case .unauthorized: .errorMessageUnauthorized
        case .notConfigured: .errorMessageNotConfigured
        case .server: .errorMessageServer
        case .storage: .errorMessageStorage
        case .notFound, .client, .serialization, .unknown: .errorMessageGeneric
        }
    }

    /// A short explanation for inline errors (next page).
    var shortMessage: LocalizedStringResource {
        switch onEnum(of: self) {
        case .timeout: .pagingErrorMessageTimeout
        case .network: .pagingErrorMessageNetwork
        default: .pagingErrorMessageGeneric
        }
    }
}
