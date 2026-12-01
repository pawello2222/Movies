package com.tersacore.movies.presentation.favorites

import com.tersacore.movies.presentation.StoreTestHarness
import com.tersacore.movies.support.add
import com.tersacore.movies.support.movie
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class FavoritesStoreTest {
    @Test
    fun listsAndRemovesFavorites() = runTest {
        val h = StoreTestHarness(this)
        val store = h.favoritesStore()
        assertTrue(store.state.value.isEmpty)

        h.favorites.add(movie(1))
        h.clock.advance(1)
        h.favorites.add(movie(2))
        assertEquals(listOf(2, 1), store.state.value.favorites.map { it.movie.id })

        store.dispatch(FavoritesIntent.Remove(2))
        assertEquals(listOf(1), store.state.value.favorites.map { it.movie.id })
        store.close()
    }

    @Test
    fun isNotEmptyWhileLoading() {
        assertFalse(FavoritesState().isEmpty)
    }
}
