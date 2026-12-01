import Foundation
import OSLog
import Shared

/// Logs the failures the shared module handles without UI (favorite writes, background sync, unexpected exceptions).
/// The shared module calls it from any thread, so it holds no state; it never throws.
nonisolated final class OSLogErrorReporter: NSObject, ErrorReporter, Sendable {
    func report(operation: String, error: DataError, cause: KotlinThrowable?) {
        // The cause's message can quote request details, so it stays private in release logs.
        Log.shared.error(
            """
            \(operation, privacy: .public) failed: \(String(describing: error), privacy: .public); \
            cause: \(cause?.message ?? "none", privacy: .private)
            """
        )
    }
}
