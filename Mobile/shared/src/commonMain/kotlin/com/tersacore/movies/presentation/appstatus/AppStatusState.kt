package com.tersacore.movies.presentation.appstatus

import com.tersacore.movies.domain.model.AppHealth

/** The app-wide status behind the offline capsule and the Limited chip. */
data class AppStatusState(val health: AppHealth = AppHealth.NORMAL)
