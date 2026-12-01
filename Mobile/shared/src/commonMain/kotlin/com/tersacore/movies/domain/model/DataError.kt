package com.tersacore.movies.domain.model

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

    data class Unknown(val message: String?) : DataError
}

/** Carries a [DataError] through suspend call chains; caught and turned into state by repositories and stores. */
class DataException(
    val error: DataError,
    cause: Throwable? = null,
) : Exception(error.toString(), cause)
