package com.tersacore.movies.presentation.appstatus

import com.tersacore.movies.domain.model.AppHealth
import com.tersacore.movies.domain.usecase.ObserveAppHealthUseCase
import com.tersacore.movies.domain.usecase.RetryBackendUseCase
import com.tersacore.movies.platform.PushConnectivityMonitor
import com.tersacore.movies.support.FakeBackendStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class AppStatusStoreTest {
    @Test
    fun followsHealthAndForwardsCheckAgain() = runTest {
        val connectivity = PushConnectivityMonitor()
        val backend = FakeBackendStatus()
        val store = AppStatusStore(
            observeAppHealth = ObserveAppHealthUseCase(connectivity, backend),
            retryBackend = RetryBackendUseCase(backend),
            dispatcher = UnconfinedTestDispatcher(testScheduler),
        ).also { it.start() }
        assertEquals(AppHealth.NORMAL, store.state.value.health)

        backend.isHealthy.value = false
        assertEquals(AppHealth.LIMITED, store.state.value.health)

        connectivity.update(isOnline = false)
        assertEquals(AppHealth.OFFLINE, store.state.value.health)

        store.dispatch(AppStatusIntent.CheckAgain)
        assertEquals(1, backend.retries)
        store.close()
    }
}
