package com.tersacore.movies.presentation.moviedetails

import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.MovieDetails

/** Everything the details screen renders. */
data class MovieDetailsState(
    val movieId: Int,
    /** The cached snapshot (from a list or favorites); `null` until it loads, or if the movie was never cached. */
    val movie: Movie? = null,
    val status: DetailsStatus = DetailsStatus.Loading,
    val isFavorite: Boolean = false,
) {
    /** The best known version of the movie: fresh details first, then the cached snapshot. */
    val displayedMovie: Movie?
        get() = (status as? DetailsStatus.Loaded)?.details?.movie ?: movie

    val details: MovieDetails? get() = (status as? DetailsStatus.Loaded)?.details
}
