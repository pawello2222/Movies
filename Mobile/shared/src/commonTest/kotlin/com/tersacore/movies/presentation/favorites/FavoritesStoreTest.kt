package com.tersacore.movies.presentation.favorites

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.error.DataException
import com.tersacore.movies.domain.model.FavoriteMovie
import com.tersacore.movies.domain.model.ReleaseDate
import com.tersacore.movies.domain.repository.FavoritesRepository
import com.tersacore.movies.domain.usecase.ObserveFavoritesUseCase
import com.tersacore.movies.domain.usecase.RemoveFavoriteUseCase
import com.tersacore.movies.presentation.StoreTestHarness
import com.tersacore.movies.support.movie
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest

class FavoritesStoreTest {
    private fun FavoritesState.ids() = (status as FavoritesStatus.Loaded).items.map { it.movie.id }

    /** Reads fail while [failing] is set; everything else goes to [delegate]. */
    private class FlakyFavorites(private val delegate: FavoritesRepository) : FavoritesRepository by delegate {
        var failing = true
        override val favorites: Flow<List<FavoriteMovie>> = flow {
            if (failing) throw DataException(DataError.Storage)
            delegate.favorites.collect { emit(it) }
        }
    }

    @Test
    fun listsAndRemovesFavorites() = runTest {
        val h = StoreTestHarness(this)
        val store = h.favoritesStore()
        assertTrue((store.state.value.status as FavoritesStatus.Loaded).isEmpty)

        h.favorites.add(movie(1))
        h.clock.advance(1)
        h.favorites.add(movie(2))
        assertEquals(listOf(2, 1), store.state.value.ids())

        store.dispatch(FavoritesIntent.Remove(2))
        assertEquals(listOf(1), store.state.value.ids())
        store.close()
    }

    @Test
    fun startsLoading() {
        assertEquals(FavoritesStatus.Loading, FavoritesState().status)
    }

    @Test
    fun aFailedReadIsShownAndRetried() = runTest {
        val h = StoreTestHarness(this)
        h.favorites.add(movie(1))
        val flaky = FlakyFavorites(h.favorites)
        val store = h.favoritesStore(ObserveFavoritesUseCase(flaky))
        assertEquals(FavoritesStatus.Failed(DataError.Storage), store.state.value.status)

        flaky.failing = false
        store.dispatch(FavoritesIntent.Retry)

        assertEquals(listOf(1), store.state.value.ids())
        h.favorites.add(movie(2))
        assertEquals(2, store.state.value.ids().size, "observing again, not a one-off read")
        store.close()
    }

    @Test
    fun marksUnreleasedFavorites() = runTest {
        val h = StoreTestHarness(this)
        h.clock.today = ReleaseDate(2026, 1, 1)
        h.favorites.add(movie(2))

        val store = h.favoritesStore()

        val item = (store.state.value.status as FavoritesStatus.Loaded).items.single()
        assertTrue(item.isUnreleased)
        store.close()
    }

    @Test
    fun aFailedRemoveIsReportedAndChangesNothing() = runTest {
        val h = StoreTestHarness(this)
        h.favorites.add(movie(1))
        val broken = object : FavoritesRepository by h.favorites {
            override suspend fun remove(movieId: Int) = throw DataException(DataError.Storage)
        }
        val failingStore = FavoritesStore(
            observeFavorites = ObserveFavoritesUseCase(h.favorites),
            removeFavorite = RemoveFavoriteUseCase(broken),
            clock = h.clock,
            errorReporter = h.errors,
            dispatcher = h.dispatcher,
        ).also { it.start() }

        failingStore.dispatch(FavoritesIntent.Remove(1))

        assertEquals(listOf<Pair<String, DataError>>("favorites.remove" to DataError.Storage), h.errors.reports)
        assertIs<FavoritesStatus.Loaded>(failingStore.state.value.status)
        assertEquals(listOf(1), failingStore.state.value.ids(), "the state shows the truth: still a favorite")
        failingStore.close()
    }
}
