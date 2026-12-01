package com.tersacore.movies.presentation.moviedetails

import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.MovieDetails

/** Everything the details screen renders. */
data class MovieDetailsState(
    val movieId: Int,
    /** The cached snapshot (from a list or favorites); `null` until it loads, or if the movie was never cached. */
    val snapshot: Movie? = null,
    val status: DetailsStatus = DetailsStatus.Loading,
    val isFavorite: Boolean = false,
    /** Whether [displayedMovie] comes out after today; it then shows its release date in place of a rating. */
    val isUnreleased: Boolean = false,
) {
    val details: MovieDetails? get() = (status as? DetailsStatus.Loaded)?.details

    /** The best known version of the movie: fresh details first, then the cached snapshot. */
    val displayedMovie: Movie? get() = details?.movie ?: snapshot

    /** The genres to show: the first [MAX_GENRES], in TMDB's order. */
    val genres: List<String> get() = details?.genres?.take(MAX_GENRES).orEmpty()

    companion object {
        const val MAX_GENRES = 2
    }
}
