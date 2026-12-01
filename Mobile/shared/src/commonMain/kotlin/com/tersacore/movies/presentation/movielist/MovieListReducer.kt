package com.tersacore.movies.presentation.movielist

/** Pure state transitions for the movie list. */
internal object MovieListReducer {
    fun reduce(state: MovieListState, mutation: MovieListMutation): MovieListState = when (mutation) {
        is MovieListMutation.CategorySelected -> MovieListState(
            category = mutation.category,
            isOffline = state.isOffline,
        )

        is MovieListMutation.ConnectivityChanged -> state.copy(isOffline = !mutation.isOnline)

        is MovieListMutation.ForCategory -> if (mutation.category == state.category) reduce(state, mutation) else state
    }

    private fun reduce(state: MovieListState, mutation: MovieListMutation.ForCategory): MovieListState =
        when (mutation) {
            is MovieListMutation.ListingChanged -> state.copy(
                items = mutation.items,
                loadedPage = mutation.loadedPage,
                totalPages = mutation.totalPages,
            ).withStatusMatchingItems()

            is MovieListMutation.ListingFailed ->
                if (state.items.isEmpty()) state.copy(status = ListStatus.FirstPageFailed(mutation.error)) else state

            is MovieListMutation.RefreshStarted -> state.copy(
                status = if (state.items.isEmpty()) ListStatus.LoadingFirstPage else ListStatus.Refreshing,
            )

            is MovieListMutation.RefreshSucceeded -> state.copy(
                status = if (state.isReloading) ListStatus.Idle else state.status,
                refreshError = null,
            )

            is MovieListMutation.RefreshFailed -> if (state.items.isEmpty()) {
                state.copy(status = ListStatus.FirstPageFailed(mutation.error))
            } else {
                state.copy(status = ListStatus.Idle, refreshError = mutation.error)
            }

            is MovieListMutation.NextPageStarted -> state.copy(status = ListStatus.LoadingNextPage)

            is MovieListMutation.NextPageFinished ->
                if (state.status == ListStatus.LoadingNextPage) state.copy(status = ListStatus.Idle) else state

            is MovieListMutation.NextPageFailed -> state.copy(status = ListStatus.NextPageFailed(mutation.error))
        }

    /**
     * The first-page statuses differ only in whether there is something to show, so they follow the items: cached
     * items arriving during a load turn "loading" into "refreshing", and a failure with cached items becomes a notice.
     */
    private fun MovieListState.withStatusMatchingItems(): MovieListState {
        val status = status
        return when {
            status == ListStatus.LoadingFirstPage && items.isNotEmpty() -> copy(status = ListStatus.Refreshing)

            status == ListStatus.Refreshing && items.isEmpty() -> copy(status = ListStatus.LoadingFirstPage)

            status is ListStatus.FirstPageFailed && items.isNotEmpty() ->
                copy(status = ListStatus.Idle, refreshError = status.error)

            else -> this
        }
    }
}
