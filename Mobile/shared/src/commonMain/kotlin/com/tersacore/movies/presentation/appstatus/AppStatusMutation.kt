package com.tersacore.movies.presentation.appstatus

import com.tersacore.movies.domain.model.AppHealth

internal sealed interface AppStatusMutation {
    data class HealthChanged(val health: AppHealth) : AppStatusMutation
}
