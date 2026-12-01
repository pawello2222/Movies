package com.tersacore.movies.presentation.appstatus

/** Pure state transitions for the app-wide status. */
internal object AppStatusReducer {
    fun reduce(state: AppStatusState, mutation: AppStatusMutation): AppStatusState = when (mutation) {
        is AppStatusMutation.HealthChanged -> state.copy(health = mutation.health)
    }
}
