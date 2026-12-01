package com.tersacore.movies.presentation

import com.tersacore.movies.domain.model.AppHealth
import com.tersacore.movies.platform.ConnectivityMonitor
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

data class AppStatusState(val health: AppHealth = AppHealth.NORMAL)

sealed interface AppStatusIntent {
    /** "Check Again": probe the backend right away and retry favorites sync. */
    data object CheckAgain : AppStatusIntent
}

internal sealed interface AppStatusMutation {
    data class HealthChanged(val health: AppHealth) : AppStatusMutation
}

internal object AppStatusReducer {
    fun reduce(state: AppStatusState, mutation: AppStatusMutation): AppStatusState = when (mutation) {
        is AppStatusMutation.HealthChanged -> state.copy(health = mutation.health)
    }
}

/**
 * Derives the app-wide status. Without a configured backend, TMDB is the intended source rather than a degraded
 * one, so the app reports [AppHealth.NORMAL] while online.
 */
internal fun appHealth(isOnline: Boolean, isBackendHealthy: Boolean, hasBackend: Boolean): AppHealth = when {
    !isOnline -> AppHealth.OFFLINE
    hasBackend && !isBackendHealthy -> AppHealth.LIMITED
    else -> AppHealth.NORMAL
}

/** MVI store for the app-wide, non-blocking offline / limited-mode indicator. */
class AppStatusStore internal constructor(
    private val connectivity: ConnectivityMonitor,
    private val isBackendHealthy: StateFlow<Boolean>,
    private val hasBackend: Boolean,
    private val onCheckAgain: () -> Unit,
    dispatcher: CoroutineDispatcher,
) {
    private val core = StoreCore(
        initialState = AppStatusState(appHealth(connectivity.isOnline.value, isBackendHealthy.value, hasBackend)),
        dispatcher = dispatcher,
        reducer = AppStatusReducer::reduce,
    )

    val state: StateFlow<AppStatusState> = core.state

    /** Starts observing connectivity and backend health. Idempotent. */
    fun start() = core.startOnce {
        combine(connectivity.isOnline, isBackendHealthy) { online, healthy -> appHealth(online, healthy, hasBackend) }
            .onEach { core.mutate(AppStatusMutation.HealthChanged(it)) }
            .launchIn(core.scope)
    }

    fun dispatch(intent: AppStatusIntent) {
        when (intent) {
            AppStatusIntent.CheckAgain -> onCheckAgain()
        }
    }

    fun close() = core.close()
}
