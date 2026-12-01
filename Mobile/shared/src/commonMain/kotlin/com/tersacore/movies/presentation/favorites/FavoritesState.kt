package com.tersacore.movies.presentation.favorites

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.model.Movie

/** Everything the Favorites tab renders. */
data class FavoritesState(val status: FavoritesStatus = FavoritesStatus.Loading)

/** Progress of reading the favorites from the device. */
sealed interface FavoritesStatus {
    data object Loading : FavoritesStatus

    /** Favorites, newest first. */
    data class Loaded(val items: List<FavoriteItem>) : FavoritesStatus {
        val isEmpty: Boolean get() = items.isEmpty()
    }

    /** The local database couldn't be read; [FavoritesIntent.Retry] tries again. */
    data class Failed(val error: DataError) : FavoritesStatus
}

/**
 * A saved movie, with whether it is still unreleased (then it shows its release date in place of a rating; see also
 * [Movie.hasRating]).
 */
data class FavoriteItem(val movie: Movie, val addedAtEpochMillis: Long, val isUnreleased: Boolean)
