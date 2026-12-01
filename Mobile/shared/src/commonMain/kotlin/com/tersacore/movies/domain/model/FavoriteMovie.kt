package com.tersacore.movies.domain.model

/** A movie the user saved, with when it was saved (favorites are listed newest first). */
data class FavoriteMovie(val movie: Movie, val addedAtEpochMillis: Long)
