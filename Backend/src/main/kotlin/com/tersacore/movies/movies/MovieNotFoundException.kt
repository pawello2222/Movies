package com.tersacore.movies.movies

import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.web.ErrorResponseException

/** TMDB has no movie with this id (404). */
class MovieNotFoundException(movieId: Int) :
    ErrorResponseException(
        HttpStatus.NOT_FOUND,
        ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "No movie exists with id $movieId."),
        null,
    )
