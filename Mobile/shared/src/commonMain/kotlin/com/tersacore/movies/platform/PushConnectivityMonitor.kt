package com.tersacore.movies.platform

import com.tersacore.movies.domain.service.ConnectivityMonitor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
