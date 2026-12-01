package com.tersacore.movies.movies

import org.springframework.http.HttpStatusCode
import org.springframework.http.ProblemDetail
import org.springframework.web.ErrorResponseException

/**
 * The movie catalog (TMDB) could not answer right now: it failed, timed out or is rate limiting this service.
 * Unlike [MovieNotFoundException], this says nothing about the movie, so callers that can work without the catalog
 * (favorites) may carry on and retry later.
 */
abstract class MovieCatalogUnavailableException(status: HttpStatusCode, body: ProblemDetail, cause: Throwable?) :
    ErrorResponseException(status, body, cause)
