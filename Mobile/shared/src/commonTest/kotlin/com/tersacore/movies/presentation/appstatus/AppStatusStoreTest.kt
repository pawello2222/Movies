package com.tersacore.movies.presentation.appstatus

import com.tersacore.movies.data.local.SqlDelightFavoritesLocalDataSource
import com.tersacore.movies.data.local.db.MoviesDatabase
import com.tersacore.movies.data.repository.LocalFirstFavoritesRepository
import com.tersacore.movies.domain.model.AppHealth
import com.tersacore.movies.domain.usecase.ObserveAppHealthUseCase
import com.tersacore.movies.domain.usecase.RetryBackendUseCase
import com.tersacore.movies.platform.PushConnectivityMonitor
import com.tersacore.movies.support.FakeBackendStatus
import com.tersacore.movies.support.RecordingErrorReporter
import com.tersacore.movies.support.TestClock
import com.tersacore.movies.support.createTestDriver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class AppStatusStoreTest {
    @Test
    fun followsHealthAndForwardsCheckAgain() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val connectivity = PushConnectivityMonitor()
        val backend = FakeBackendStatus()
        val favorites = LocalFirstFavoritesRepository(
            SqlDelightFavoritesLocalDataSource(MoviesDatabase(createTestDriver()), dispatcher),
            TestClock(),
            synchronizer = null,
        )
        val store = AppStatusStore(
            observeAppHealth = ObserveAppHealthUseCase(connectivity, backend),
            retryBackend = RetryBackendUseCase(backend, favorites),
            errorReporter = RecordingErrorReporter(),
            dispatcher = dispatcher,
        ).also { it.start() }
        assertEquals(AppHealth.NORMAL, store.state.value.health)

        backend.healthy.value = false
        assertEquals(AppHealth.LIMITED, store.state.value.health)

        connectivity.update(isOnline = false)
        assertEquals(AppHealth.OFFLINE, store.state.value.health)

        store.dispatch(AppStatusIntent.CheckAgain)
        assertEquals(1, backend.cooldownResets)
        store.close()
    }
}
