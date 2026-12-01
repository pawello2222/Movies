package com.tersacore.movies.domain.model

/** App-wide connectivity and data source status, shown as a non-blocking indicator. */
enum class AppHealth {
    /** Online and the backend is answering. */
    NORMAL,

    /** Online, but the backend is unavailable (or not configured), so TMDB is used directly. */
    LIMITED,

    /** No internet connection: cached content and favorites only. */
    OFFLINE,
}
