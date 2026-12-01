package com.tersacore.movies.movies.tmdb

import com.tersacore.movies.movies.MovieCatalogUnavailableException
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail

/** TMDB failed or answered with an unexpected status, including 401 for a bad key (502). */
class TmdbUnavailableException(cause: Throwable? = null) :
    MovieCatalogUnavailableException(
        HttpStatus.BAD_GATEWAY,
        ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY, "The movie catalog (TMDB) is currently unavailable."),
        cause,
    )

/**
 * TMDB is rate limiting this service (TMDB 429 becomes 503). [retryAfter] is TMDB's `Retry-After` value, passed on
 * to the client when present.
 */
class TmdbRateLimitedException(val retryAfter: String?) :
    MovieCatalogUnavailableException(
        HttpStatus.SERVICE_UNAVAILABLE,
        ProblemDetail.forStatusAndDetail(
            HttpStatus.SERVICE_UNAVAILABLE,
            "The movie catalog (TMDB) is receiving too many requests. Try again later.",
        ),
        null,
    ) {
    init {
        retryAfter?.let { headers.set(HttpHeaders.RETRY_AFTER, it) }
    }
}

/** TMDB didn't answer within the configured timeouts (504). */
class TmdbTimeoutException(cause: Throwable) :
    MovieCatalogUnavailableException(
        HttpStatus.GATEWAY_TIMEOUT,
        ProblemDetail.forStatusAndDetail(
            HttpStatus.GATEWAY_TIMEOUT,
            "The movie catalog (TMDB) did not respond in time.",
        ),
        cause,
    )
