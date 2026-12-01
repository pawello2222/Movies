package com.tersacore.movies.presentation.movielist

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.model.CachedListing
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.model.ReleaseDate
import com.tersacore.movies.domain.service.Clock
import com.tersacore.movies.domain.service.ErrorReporter
import com.tersacore.movies.domain.usecase.CheckListingFreshnessUseCase
import com.tersacore.movies.domain.usecase.LoadNextMoviePageUseCase
import com.tersacore.movies.domain.usecase.ObserveConnectivityUseCase
import com.tersacore.movies.domain.usecase.ObserveFavoriteIdsUseCase
import com.tersacore.movies.domain.usecase.ObserveMovieListingUseCase
import com.tersacore.movies.domain.usecase.RefreshMovieListingUseCase
import com.tersacore.movies.domain.usecase.ToggleFavoriteUseCase
import com.tersacore.movies.presentation.mvi.StoreCore
import com.tersacore.movies.presentation.mvi.resubscribingOnFailure
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

/**
 * MVI store for the Movies tab: category filter, stale-while-revalidate loading and infinite scrolling.
 *
 * The items always come from the on-device cache, observed per category; loads only write to the cache and track
 * their progress in [ListStatus]. A load is reported done only once the cache shows its result, so the status never
 * runs ahead of the items. At most one load runs at a time: a category switch or an explicit refresh cancels the
 * running one, and a next page requested during a refresh runs right after it. Failed loads are retried when the
 * connection comes back.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MovieListStore internal constructor(
    private val observeListing: ObserveMovieListingUseCase,
    private val checkFreshness: CheckListingFreshnessUseCase,
    private val refreshListing: RefreshMovieListingUseCase,
    private val loadNextPage: LoadNextMoviePageUseCase,
    private val observeFavoriteIds: ObserveFavoriteIdsUseCase,
    private val toggleFavorite: ToggleFavoriteUseCase,
    private val observeConnectivity: ObserveConnectivityUseCase,
    private val clock: Clock,
    errorReporter: ErrorReporter,
    dispatcher: CoroutineDispatcher,
    initialCategory: MovieCategory = MovieCategory.NOW_PLAYING,
) {
    /** The latest cache emission for [category]: its listing, or why it couldn't be read. */
    private data class ObservedListing(val category: MovieCategory, val listing: CachedListing?, val error: DataError?)

    /** How a refresh treats a cached listing. */
    private enum class RefreshMode {
        /** Only when stale; keeps the loaded pages (opening, switching category, returning to the app). */
        IF_STALE,

        /** Always; keeps the loaded pages (retrying after a failure). */
        RELOAD,

        /** Always, starting over from page 1 (pull to refresh). */
        RESET,
    }

    private val core = StoreCore(
        initialState = MovieListState(category = initialCategory),
        dispatcher = dispatcher,
        errorReporter = errorReporter,
        reducer = MovieListReducer::reduce,
    )
    private val selectedCategory = MutableStateFlow(initialCategory)
    private val favoriteIds = MutableStateFlow(emptySet<Int>())
    private val today = MutableStateFlow(clock.today())
    private val observed = MutableStateFlow<ObservedListing?>(null)

    // Touched only on the store's (main) dispatcher.
    private var loadJob: Job? = null
    private var isNextPageRequested = false

    val state: StateFlow<MovieListState> = core.state

    /** Starts observing the cache, favorites and connectivity, and revalidates the initial category. Idempotent. */
    fun start() = core.startOnce {
        observeFavoriteIds()
            .resubscribingOnFailure("movies.observeFavorites", core.errorReporter)
            .onEach { favoriteIds.value = it }
            .launchIn(core.scope)
        observeListings()
        observeConnectivityChanges()
        refresh(RefreshMode.IF_STALE)
    }

    fun dispatch(intent: MovieListIntent) {
        when (intent) {
            is MovieListIntent.SelectCategory -> selectCategory(intent.category)

            MovieListIntent.LoadNextPage -> requestNextPage(isRetry = false)

            MovieListIntent.Retry -> retry()

            MovieListIntent.Refresh -> refresh(RefreshMode.RESET)

            is MovieListIntent.ToggleFavorite -> toggle(intent.movieId)

            MovieListIntent.AppBecameActive -> {
                today.value = clock.today()
                if (!isLoading) refresh(RefreshMode.IF_STALE)
            }
        }
    }

    fun close() = core.close()

    private val isLoading: Boolean get() = loadJob?.isActive == true

    private fun observeListings() {
        selectedCategory
            .flatMapLatest { category ->
                val listings = observeListing(category).resubscribingOnFailure(
                    operation = "movies.observeListing",
                    errorReporter = core.errorReporter,
                ) { error ->
                    core.mutate(MovieListMutation.ListingFailed(category, error))
                    observed.value = ObservedListing(category, listing = null, error = error)
                }
                combine(listings, favoriteIds, today) { listing, ids, today ->
                    ObservedListing(category, listing, error = null) to listing.toItems(ids, today)
                }
            }
            .onEach { (observation, items) ->
                val listing = observation.listing
                core.mutate(
                    MovieListMutation.ListingChanged(
                        category = observation.category,
                        items = items,
                        loadedPage = listing?.lastPage ?: 0,
                        totalPages = listing?.totalPages ?: 0,
                    ),
                )
                observed.value = observation
            }
            .launchIn(core.scope)
    }

    private fun observeConnectivityChanges() {
        var wasOnline: Boolean? = null
        observeConnectivity()
            .onEach { isOnline ->
                core.mutate(MovieListMutation.ConnectivityChanged(isOnline))
                if (wasOnline == false && isOnline) recoverFailedLoad()
                wasOnline = isOnline
            }
            .launchIn(core.scope)
    }

    private fun selectCategory(category: MovieCategory) {
        if (category == core.currentState.category) return
        loadJob?.cancel()
        isNextPageRequested = false
        core.mutate(MovieListMutation.CategorySelected(category))
        // An observation left from an earlier visit to this category must not stand in for the new subscription's.
        observed.value = null
        selectedCategory.value = category
        refresh(RefreshMode.IF_STALE)
    }

    private fun retry() {
        if (core.currentState.status is ListStatus.NextPageFailed) {
            requestNextPage(isRetry = true)
        } else {
            refresh(RefreshMode.RELOAD)
        }
    }

    /** Back online: retry what failed while offline, unless something is loading already. */
    private fun recoverFailedLoad() {
        val state = core.currentState
        when {
            state.status is ListStatus.NextPageFailed -> requestNextPage(isRetry = true)
            isLoading -> Unit
            state.status is ListStatus.FirstPageFailed || state.isShowingCachedContent -> refresh(RefreshMode.RELOAD)
        }
    }

    private fun refresh(mode: RefreshMode) {
        val category = core.currentState.category
        loadJob?.cancel()
        // An explicit refresh is marked synchronously (see MovieListState.isReloading); a revalidation only once the
        // cache turned out to be stale, so a fresh one doesn't flicker.
        if (mode != RefreshMode.IF_STALE) core.mutate(MovieListMutation.RefreshStarted(category))
        launchLoad {
            core.attempt(
                operation = "movies.refresh",
                onFailure = { error ->
                    // With a cache, a failure only adds a notice; wait for it so the error screen never flashes.
                    awaitObserved(category)
                    core.mutate(MovieListMutation.RefreshFailed(category, error))
                },
            ) {
                if (mode == RefreshMode.IF_STALE) {
                    if (checkFreshness(awaitObserved(category).listing)) {
                        core.mutate(MovieListMutation.RefreshSucceeded(category))
                        return@attempt
                    }
                    core.mutate(MovieListMutation.RefreshStarted(category))
                }
                val fetchedAt = refreshListing(category, keepLoadedPages = mode != RefreshMode.RESET)
                awaitObserved(category) { (it?.fetchedAtEpochMillis ?: Long.MIN_VALUE) >= fetchedAt }
                core.mutate(MovieListMutation.RefreshSucceeded(category))
            }
        }
    }

    private fun requestNextPage(isRetry: Boolean) {
        val state = core.currentState
        val status = state.status
        when {
            !state.hasMorePages || status == ListStatus.LoadingNextPage -> return

            status is ListStatus.NextPageFailed && !isRetry -> return

            isLoading || (status != ListStatus.Idle && status !is ListStatus.NextPageFailed) -> {
                // Level-triggered: the list may be waiting at its end, so this runs as soon as the refresh is done.
                isNextPageRequested = true
                return
            }
        }
        isNextPageRequested = false
        val category = state.category
        core.mutate(MovieListMutation.NextPageStarted(category))
        launchLoad {
            core.attempt(
                operation = "movies.loadNextPage",
                onFailure = { core.mutate(MovieListMutation.NextPageFailed(category, it)) },
            ) {
                val page = loadNextPage(category)
                if (page != null) awaitObserved(category) { (it?.lastPage ?: 0) >= page }
                core.mutate(MovieListMutation.NextPageFinished(category))
            }
        }
    }

    /** Runs [block] as the one load in progress, then a next page that was requested meanwhile. */
    private fun launchLoad(block: suspend () -> Unit) {
        loadJob = core.scope.launch {
            block()
            val self = currentCoroutineContext().job
            if (loadJob === self) loadJob = null
            if (isNextPageRequested && !isLoading) requestNextPage(isRetry = false)
        }
    }

    /**
     * Waits until the cache has emitted a listing of [category] that satisfies [condition] (or failed to read), so
     * that a load's result is visible before its status says so.
     */
    private suspend fun awaitObserved(
        category: MovieCategory,
        condition: (CachedListing?) -> Boolean = { true },
    ): ObservedListing = observed.filterNotNull().first {
        it.category == category && (it.error != null || condition(it.listing))
    }

    private fun toggle(movieId: Int) {
        val movie = core.currentState.items.firstOrNull { it.movie.id == movieId }?.movie ?: return
        core.launchWrite("favorites.toggle") { toggleFavorite(movie) }
    }
}

private fun CachedListing?.toItems(favoriteIds: Set<Int>, today: ReleaseDate): List<MovieListItem> =
    this?.movies.orEmpty().map {
        MovieListItem(movie = it, isFavorite = it.id in favoriteIds, isUnreleased = it.isUnreleased(today))
    }
