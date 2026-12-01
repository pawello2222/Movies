package com.tersacore.movies.support

import com.tersacore.movies.domain.repository.BackendStatusRepository
import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeBackendStatus(override val isConfigured: Boolean = true) : BackendStatusRepository {
    override val isHealthy = MutableStateFlow(true)
    var retries = 0

    override fun retryNow() {
        retries++
    }
}
