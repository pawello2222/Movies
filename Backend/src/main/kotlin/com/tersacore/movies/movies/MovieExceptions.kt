package com.tersacore.movies.movies

import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.web.ErrorResponseException

/** TMDB has no movie with this id (404). */
class MovieNotFoundException(movieId: Int) : ErrorResponseException(
    HttpStatus.NOT_FOUND,
    ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "No movie exists with id $movieId."),
    null,
)

/** TMDB failed or answered with an unexpected status, including 401 for a bad key (502). */
class TmdbUnavailableException(cause: Throwable? = null) : ErrorResponseException(
    HttpStatus.BAD_GATEWAY,
    ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY, "The movie catalog (TMDB) is currently unavailable."),
    cause,
)

/** TMDB didn't answer within the configured timeouts (504). */
class TmdbTimeoutException(cause: Throwable) : ErrorResponseException(
    HttpStatus.GATEWAY_TIMEOUT,
    ProblemDetail.forStatusAndDetail(HttpStatus.GATEWAY_TIMEOUT, "The movie catalog (TMDB) did not respond in time."),
    cause,
)
