package com.tersacore.movies.data.remote

/** A favorite as stored by the backend. */
internal data class RemoteFavorite(
    val movieId: Int,
    val title: String,
    val overview: String,
    val posterUrl: String?,
    val backdropUrl: String?,
    val releaseDate: String?,
    val voteAverage: Double,
    val voteCount: Int,
    val addedAtEpochMillis: Long?,
    /**
     * The backend stored it while TMDB was unavailable and hasn't filled in the movie yet: every movie field is a
     * placeholder (empty title, no images, zero votes) and must not be shown or stored as the movie's snapshot.
     */
    val snapshotPending: Boolean = false,
)
