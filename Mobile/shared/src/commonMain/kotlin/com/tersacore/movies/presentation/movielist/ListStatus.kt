package com.tersacore.movies.presentation.movielist

import com.tersacore.movies.domain.error.DataError

/** What the movie list is doing right now. */
sealed interface ListStatus {
    data object Idle : ListStatus

    /** Nothing to show yet. */
    data object LoadingFirstPage : ListStatus

    /** Cached items are shown while the listing reloads. */
    data object Refreshing : ListStatus

    data object LoadingNextPage : ListStatus

    /** Nothing cached and the first page failed. */
    data class FirstPageFailed(val error: DataError) : ListStatus

    data class NextPageFailed(val error: DataError) : ListStatus
}
