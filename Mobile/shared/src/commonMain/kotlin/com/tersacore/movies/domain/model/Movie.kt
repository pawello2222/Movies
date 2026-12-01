package com.tersacore.movies.domain.model

/** A movie as shown in lists and as the instant (offline-capable) part of the details screen. */
data class Movie(
    val id: Int,
    val title: String,
    val overview: String,
    val releaseDate: ReleaseDate?,
    val voteAverage: Double,
    val voteCount: Int,
    val posterUrl: String?,
    val backdropUrl: String?,
) {
    /** Whether [voteAverage] means anything: a movie nobody has rated has an average of 0, not a bad score. */
    val hasRating: Boolean get() = voteCount > 0

    /** Whether the movie comes out after [today]; such movies show their release date in place of a rating. */
    fun isUnreleased(today: ReleaseDate): Boolean = releaseDate?.let { it > today } ?: false
}
