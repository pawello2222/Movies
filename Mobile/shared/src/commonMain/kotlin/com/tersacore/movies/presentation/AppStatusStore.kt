package com.tersacore.movies.presentation

import com.tersacore.movies.data.remote.SourceHealthTracker
import com.tersacore.movies.domain.model.AppHealth
import com.tersacore.movies.platform.ConnectivityMonitor
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

data class AppStatusState(
    val health: AppHealth = AppHealth.NORMAL,
)

sealed interface AppStatusIntent {
    /** "Check Again": probe the backend on the next request and retry favorites sync. */
    data object CheckAgain : AppStatusIntent
}

internal sealed interface AppStatusMutation {
    data class HealthChanged(val health: AppHealth) : AppStatusMutation
}

internal object AppStatusReducer {
    fun reduce(state: AppStatusState, mutation: AppStatusMutation): AppStatusState = when (mutation) {
        is AppStatusMutation.HealthChanged -> state.copy(health = mutation.health)
    }

    fun health(isOnline: Boolean, isBackendHealthy: Boolean, hasBackend: Boolean): AppHealth = when {
        !isOnline -> AppHealth.OFFLINE
        !hasBackend || !isBackendHealthy -> AppHealth.LIMITED
        else -> AppHealth.NORMAL
    }
}

/** MVI store for the app-wide, non-blocking offline / limited-mode indicator. */
class AppStatusStore internal constructor(
    connectivity: ConnectivityMonitor,
    private val health: SourceHealthTracker,
    hasBackend: Boolean,
    private val onCheckAgain: () -> Unit,
    dispatcher: CoroutineDispatcher,
) {
    private val core = StoreCore<AppStatusState, AppStatusMutation, Nothing>(
        initialState = AppStatusState(),
        dispatcher = dispatcher,
        reducer = AppStatusReducer::reduce,
    )

    val state: StateFlow<AppStatusState> = core.state

    init {
        combine(connectivity.isOnline, health.isBackendHealthy) { online, healthy ->
            AppStatusReducer.health(online, healthy, hasBackend)
        }
            .onEach { core.mutate(AppStatusMutation.HealthChanged(it)) }
            .launchIn(core.scope)
    }

    fun dispatch(intent: AppStatusIntent) {
        when (intent) {
            AppStatusIntent.CheckAgain -> {
                health.resetCooldown()
                onCheckAgain()
            }
        }
    }

    fun close() = core.close()
}
