package com.tersacore.movies.presentation.preview

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.model.FavoriteMovie
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.model.MovieDetails
import com.tersacore.movies.domain.model.ReleaseDate
import com.tersacore.movies.domain.model.Trailer
import com.tersacore.movies.presentation.favorites.FavoritesState
import com.tersacore.movies.presentation.moviedetails.DetailsStatus
import com.tersacore.movies.presentation.moviedetails.MovieDetailsState
import com.tersacore.movies.presentation.movielist.ListStatus
import com.tersacore.movies.presentation.movielist.MovieListItem
import com.tersacore.movies.presentation.movielist.MovieListState

/**
 * Deterministic screen states for previews and snapshot tests on every platform, so iOS and Android render
 * exactly the same cases. Poster URLs use the `preview://poster/<id>` scheme; platforms map them to local art.
 */
object PreviewFixtures {
    private val titles = listOf(
        "The Long Tide",
        "Ember & Ash",
        "Northlight",
        "Saltwater Kings",
        "A Quiet Orbit",
        "Copper Valley",
        "Paper Lanterns",
        "The Last Ferry",
    )

    private val upcomingDate = ReleaseDate(2031, 2, 12)

    fun movie(index: Int, released: Boolean = true): Movie = Movie(
        id = index + 1,
        title = titles[index % titles.size],
        overview = "A lighthouse keeper's daughter returns to the island she fled, only to find the tide " +
            "has been keeping her secrets. A quiet, sweeping drama about the places that raise us.",
        releaseDate = if (released) ReleaseDate(2024 + index % 3, 3 + index % 9, 1 + index) else upcomingDate,
        voteAverage = 6.4 + (index % 6) * 0.3,
        voteCount = 1200 + index * 211,
        posterUrl = "preview://poster/${index + 1}",
        backdropUrl = null,
    )

    private fun items(count: Int, favorites: Set<Int> = setOf(2, 5)): List<MovieListItem> =
        (0 until count).map { MovieListItem(movie(it), isFavorite = it + 1 in favorites) }

    // MARK: Movie list

    fun listLoading(): MovieListState = MovieListState(status = ListStatus.LoadingFirstPage)

    fun listLoaded(category: MovieCategory = MovieCategory.NOW_PLAYING): MovieListState = MovieListState(
        category = category,
        items = items(6),
        status = ListStatus.Idle,
        loadedPage = 1,
        totalPages = 5,
        favoriteIds = setOf(2, 5),
    )

    fun listUpcoming(): MovieListState = listLoaded(MovieCategory.UPCOMING).copy(
        items = (0 until 4).map { MovieListItem(movie(it, released = false), isFavorite = false) },
    )

    fun listLoadingNextPage(): MovieListState = listLoaded().copy(status = ListStatus.LoadingNextPage)

    fun listNextPageFailed(): MovieListState = listLoaded().copy(status = ListStatus.NextPageFailed(DataError.Timeout))

    fun listShowingCachedContent(): MovieListState = listLoaded().copy(isShowingCachedContent = true)

    fun listEmpty(category: MovieCategory = MovieCategory.UPCOMING): MovieListState =
        MovieListState(category = category, status = ListStatus.Idle, loadedPage = 1, totalPages = 1)

    fun listFailed(error: DataError = DataError.Network): MovieListState =
        MovieListState(status = ListStatus.FirstPageFailed(error))

    // MARK: Details

    fun detailsLoading(): MovieDetailsState = MovieDetailsState(movieId = 1, movie = movie(0))

    fun detailsLoaded(): MovieDetailsState = MovieDetailsState(
        movieId = 1,
        movie = movie(0),
        status = DetailsStatus.Loaded(
            MovieDetails(
                movie = movie(0),
                runtimeMinutes = 128,
                genres = listOf("Drama", "Mystery"),
                tagline = null,
                trailer = Trailer.of("Official Trailer", "previewKey01"),
            ),
        ),
        isFavorite = true,
    )

    fun detailsFailed(): MovieDetailsState =
        MovieDetailsState(movieId = 1, movie = movie(0), status = DetailsStatus.Failed(DataError.Network))

    // MARK: Favorites

    fun favoritesEmpty(): FavoritesState = FavoritesState(isLoading = false)

    fun favoritesList(): FavoritesState = FavoritesState(
        favorites = listOf(movie(1), movie(4), movie(6, released = false))
            .mapIndexed { index, movie -> FavoriteMovie(movie, addedAtEpochMillis = 1_000L - index) },
        isLoading = false,
    )
}
