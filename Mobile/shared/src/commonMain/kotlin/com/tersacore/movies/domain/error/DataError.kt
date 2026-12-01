package com.tersacore.movies.domain.error

/** Why a data operation failed. Platforms map these to localized copy; the shared module never produces UI strings. */
sealed interface DataError {
    /** The host could not be reached (no route, connection refused, DNS failure, dropped connection). */
    data object Network : DataError

    data object Timeout : DataError

    data object NotFound : DataError

    /** The credentials were rejected (for example an invalid TMDB token). */
    data object Unauthorized : DataError

    data class Server(val statusCode: Int) : DataError

    data class Client(val statusCode: Int) : DataError

    /** The response did not match the expected shape. */
    data object Serialization : DataError

    /** No data source is configured (neither a backend URL nor a TMDB token). */
    data object NotConfigured : DataError

    /** The on-device database failed (for example a full disk). */
    data object Storage : DataError

    data class Unknown(val message: String?) : DataError
}
