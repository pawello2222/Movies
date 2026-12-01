package com.tersacore.movies.domain.usecase

import com.tersacore.movies.domain.model.AppHealth
import com.tersacore.movies.platform.PushConnectivityMonitor
import com.tersacore.movies.support.FakeBackendStatus
import kotlin.test.Test
import kotlin.test.assertEquals

class ObserveAppHealthUseCaseTest {
    private val connectivity = PushConnectivityMonitor()

    @Test
    fun offlineWinsOverEverything() {
        val backend = FakeBackendStatus().apply { isHealthy.value = false }
        connectivity.update(isOnline = false)

        assertEquals(AppHealth.OFFLINE, ObserveAppHealthUseCase(connectivity, backend).current)
    }

    @Test
    fun unhealthyBackendMeansLimitedMode() {
        val backend = FakeBackendStatus().apply { isHealthy.value = false }

        assertEquals(AppHealth.LIMITED, ObserveAppHealthUseCase(connectivity, backend).current)
    }

    @Test
    fun withoutBackendTmdbIsTheNormalSource() {
        val backend = FakeBackendStatus(isConfigured = false).apply { isHealthy.value = false }

        assertEquals(AppHealth.NORMAL, ObserveAppHealthUseCase(connectivity, backend).current)
    }
}
