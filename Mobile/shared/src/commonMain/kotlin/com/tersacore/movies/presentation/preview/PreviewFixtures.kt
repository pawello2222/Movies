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
 * Deterministic screen states for previews and snapshot tests on every platform, built from one set of movies so
 * iOS and Android render exactly the same cases. Snapshot tests pass the recorded demo movies
 * (`MoviesTests/Fixtures/demo-movies.json`); [placeholder] needs no data.
 */
class PreviewFixtures(
    /** At least six released movies; the second and fifth are favorites. */
    private val nowPlaying: List<Movie>,
    /** Unreleased movies (release dates in the future). */
    private val upcoming: List<Movie>,
    private val details: MovieDetails,
) {
    init {
        require(nowPlaying.size >= MIN_NOW_PLAYING) { "PreviewFixtures needs at least $MIN_NOW_PLAYING movies" }
        require(upcoming.isNotEmpty()) { "PreviewFixtures needs at least one upcoming movie" }
    }

    private val favoriteIds = setOf(nowPlaying[1].id, nowPlaying[4].id)

    private fun items(movies: List<Movie>) = movies.map { MovieListItem(it, isFavorite = it.id in favoriteIds) }

    // MARK: Movie list

    fun listLoading(): MovieListState = MovieListState(status = ListStatus.LoadingFirstPage)

    fun listLoaded(): MovieListState = MovieListState(
        category = MovieCategory.NOW_PLAYING,
        items = items(nowPlaying),
        status = ListStatus.Idle,
        loadedPage = 1,
        totalPages = 5,
        favoriteIds = favoriteIds,
    )

    fun listUpcoming(): MovieListState = listLoaded().copy(category = MovieCategory.UPCOMING, items = items(upcoming))

    fun listLoadingNextPage(): MovieListState = listLoaded().copy(status = ListStatus.LoadingNextPage)

    fun listNextPageFailed(): MovieListState = listLoaded().copy(status = ListStatus.NextPageFailed(DataError.Timeout))

    fun listShowingCachedContent(): MovieListState = listLoaded().copy(isShowingCachedContent = true)

    fun listEmpty(category: MovieCategory = MovieCategory.UPCOMING): MovieListState =
        MovieListState(category = category, status = ListStatus.Idle, loadedPage = 1, totalPages = 1)

    fun listFailed(error: DataError = DataError.Network): MovieListState =
        MovieListState(status = ListStatus.FirstPageFailed(error))

    // MARK: Details

    fun detailsLoading(): MovieDetailsState = MovieDetailsState(movieId = details.movie.id, movie = details.movie)

    fun detailsLoaded(): MovieDetailsState = MovieDetailsState(
        movieId = details.movie.id,
        movie = details.movie,
        status = DetailsStatus.Loaded(details),
        isFavorite = true,
    )

    fun detailsFailed(): MovieDetailsState = MovieDetailsState(
        movieId = details.movie.id,
        movie = details.movie,
        status = DetailsStatus.Failed(DataError.Network),
    )

    // MARK: Favorites

    fun favoritesEmpty(): FavoritesState = FavoritesState(isLoading = false)

    fun favoritesList(): FavoritesState = FavoritesState(
        favorites = listOf(nowPlaying[1], nowPlaying[4], upcoming.first())
            .mapIndexed { index, movie -> FavoriteMovie(movie, addedAtEpochMillis = 1_000L - index) },
        isLoading = false,
    )

    companion object {
        private const val MIN_NOW_PLAYING = 6

        /** Generated movies with `preview://poster/<id>` art, for previews that have no recorded data at hand. */
        val placeholder: PreviewFixtures by lazy {
            val released = (0 until MIN_NOW_PLAYING).map {
                placeholderMovie(
                    it,
                    ReleaseDate(
                        2024 + it % 3,
                        3 + it,
                        1 + it,
                    ),
                )
            }
            val upcoming = (0 until 4).map { placeholderMovie(MIN_NOW_PLAYING + it, ReleaseDate(2031, 2 + it, 12)) }
            PreviewFixtures(
                nowPlaying = released,
                upcoming = upcoming,
                details = MovieDetails(
                    movie = released.first(),
                    runtimeMinutes = 128,
                    genres = listOf("Drama", "Mystery"),
                    tagline = null,
                    trailer = Trailer.of("Official Trailer", "previewKey01"),
                ),
            )
        }

        private val placeholderTitles = listOf(
            "The Long Tide", "Ember & Ash", "Northlight", "Saltwater Kings", "A Quiet Orbit",
            "Copper Valley", "Paper Lanterns", "The Last Ferry", "Glass Harbour", "Night Train",
        )

        private fun placeholderMovie(index: Int, releaseDate: ReleaseDate) = Movie(
            id = index + 1,
            title = placeholderTitles[index % placeholderTitles.size],
            overview = "A lighthouse keeper's daughter returns to the island she fled, only to find the tide " +
                "has been keeping her secrets.",
            releaseDate = releaseDate,
            voteAverage = 6.4 + (index % 6) * 0.3,
            voteCount = 1200 + index * 211,
            posterUrl = "preview://poster/${index + 1}",
            backdropUrl = null,
        )
    }
}
