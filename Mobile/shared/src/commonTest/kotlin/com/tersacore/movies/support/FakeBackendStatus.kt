package com.tersacore.movies.support

import com.tersacore.movies.domain.repository.BackendStatusRepository
import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeBackendStatus(override val isConfigured: Boolean = true) : BackendStatusRepository {
    val healthy = MutableStateFlow(true)
    override val isHealthy = healthy
    override val isHealthyNow: Boolean get() = healthy.value
    var cooldownResets = 0

    override fun resetCooldown() {
        cooldownResets++
    }
}
