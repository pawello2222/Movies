package com.tersacore.movies.favorites

import java.util.UUID
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.web.ErrorResponseException

/** The movie is already a favorite of this user (409). */
class FavoriteAlreadyExistsException(userId: UUID, movieId: Int, cause: Throwable? = null) :
    ErrorResponseException(
        HttpStatus.CONFLICT,
        ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "Movie $movieId is already a favorite of user $userId."),
        cause,
    )

/** The movie is not a favorite of this user (404). */
class FavoriteNotFoundException(userId: UUID, movieId: Int) :
    ErrorResponseException(
        HttpStatus.NOT_FOUND,
        ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Movie $movieId is not a favorite of user $userId."),
        null,
    )
