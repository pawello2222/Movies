package com.tersacore.movies.presentation

import com.tersacore.movies.data.local.db.MoviesDatabase
import com.tersacore.movies.data.repository.LocalFirstFavoritesRepository
import com.tersacore.movies.data.repository.OfflineFirstMovieRepository
import com.tersacore.movies.support.FakeMovieRemote
import com.tersacore.movies.support.TestClock
import com.tersacore.movies.support.createTestDriver
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher

/** Real repositories over an in-memory database and a fake network, all on the test scheduler. */
internal class StoreTestHarness(scope: TestScope) {
    val dispatcher = UnconfinedTestDispatcher(scope.testScheduler)
    val clock = TestClock()
    val remote = FakeMovieRemote()
    val database = MoviesDatabase(createTestDriver())
    val movies = OfflineFirstMovieRepository(remote, database, clock, dispatcher, freshnessMillis = 60_000)
    val favorites = LocalFirstFavoritesRepository(database, clock, dispatcher, onLocalChange = {})
}
