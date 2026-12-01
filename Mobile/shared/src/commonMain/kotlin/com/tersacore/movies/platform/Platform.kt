package com.tersacore.movies.platform

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Runtime configuration supplied by the host app. A `null` or blank value disables that data source. */
data class AppConfig(
    val backendBaseUrl: String?,
    val tmdbAccessToken: String?,
    val language: String = "en-US",
)

/** Wall-clock time, injectable for tests. */
fun interface Clock {
    fun nowEpochMillis(): Long

    companion object {
        val System: Clock = Clock { currentEpochMillis() }
    }
}

internal expect fun currentEpochMillis(): Long

interface ConnectivityMonitor {
    val isOnline: StateFlow<Boolean>
}

/**
 * A [ConnectivityMonitor] the host app pushes updates into (for example from `NWPathMonitor` on iOS).
 * Starts optimistic so the first request is attempted.
 */
class PushConnectivityMonitor(initiallyOnline: Boolean = true) : ConnectivityMonitor {
    private val state = MutableStateFlow(initiallyOnline)
    override val isOnline: StateFlow<Boolean> = state.asStateFlow()

    fun update(isOnline: Boolean) {
        state.value = isOnline
    }
}
