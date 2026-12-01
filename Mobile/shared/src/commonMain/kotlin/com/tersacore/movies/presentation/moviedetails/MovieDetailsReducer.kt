package com.tersacore.movies.presentation.moviedetails

/** Pure state transitions for the details screen. */
internal object MovieDetailsReducer {
    fun reduce(state: MovieDetailsState, mutation: MovieDetailsMutation): MovieDetailsState = when (mutation) {
        is MovieDetailsMutation.SnapshotLoaded -> state.copy(movie = mutation.movie ?: state.movie)

        MovieDetailsMutation.LoadStarted -> state.copy(status = DetailsStatus.Loading)

        is MovieDetailsMutation.Loaded ->
            state.copy(movie = mutation.details.movie, status = DetailsStatus.Loaded(mutation.details))

        is MovieDetailsMutation.Failed -> state.copy(status = DetailsStatus.Failed(mutation.error))

        is MovieDetailsMutation.FavoriteStatusChanged -> state.copy(isFavorite = mutation.isFavorite)
    }
}
