package com.tersacore.movies.presentation.moviedetails

/** Pure state transitions for the details screen. */
internal object MovieDetailsReducer {
    fun reduce(state: MovieDetailsState, mutation: MovieDetailsMutation): MovieDetailsState = when (mutation) {
        // Loaded details take precedence over the snapshot, and so does their release status.
        is MovieDetailsMutation.SnapshotLoaded -> state.copy(
            snapshot = mutation.movie,
            isUnreleased = if (state.details == null) mutation.isUnreleased else state.isUnreleased,
        )

        MovieDetailsMutation.LoadStarted -> state.copy(status = DetailsStatus.Loading)

        is MovieDetailsMutation.Loaded ->
            state.copy(status = DetailsStatus.Loaded(mutation.details), isUnreleased = mutation.isUnreleased)

        is MovieDetailsMutation.Failed -> state.copy(status = DetailsStatus.Failed(mutation.error))

        is MovieDetailsMutation.FavoriteStatusChanged -> state.copy(isFavorite = mutation.isFavorite)
    }
}
