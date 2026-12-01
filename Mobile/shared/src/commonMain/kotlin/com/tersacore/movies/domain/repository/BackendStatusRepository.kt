package com.tersacore.movies.domain.repository

import kotlinx.coroutines.flow.Flow

/** Whether the Movies backend is configured and currently answering. */
internal interface BackendStatusRepository {
    val isConfigured: Boolean

    /** `false` after a backend failure until the backend answers again. Emits the current value first. */
    val isHealthy: Flow<Boolean>

    /** The latest value of [isHealthy]. */
    val isHealthyNow: Boolean

    /** Ends the current cool-down, so the next request probes the backend instead of waiting. */
    fun resetCooldown()
}
