import OSLog

/// App loggers. Failures that the UI recovers from silently are still logged for diagnosis.
nonisolated enum Log {
    static let posters = Logger(subsystem: "com.tersacore.movies", category: "posters")
    static let trailer = Logger(subsystem: "com.tersacore.movies", category: "trailer")
    static let app = Logger(subsystem: "com.tersacore.movies", category: "app")
    /// Failures the shared Kotlin module handled without showing them (see `OSLogErrorReporter`).
    static let shared = Logger(subsystem: "com.tersacore.movies", category: "shared")
}
