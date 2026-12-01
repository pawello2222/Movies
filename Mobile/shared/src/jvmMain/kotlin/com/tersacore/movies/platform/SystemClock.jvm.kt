package com.tersacore.movies.platform

import com.tersacore.movies.domain.model.ReleaseDate
import java.time.LocalDate

internal actual fun currentEpochMillis(): Long = System.currentTimeMillis()

internal actual fun currentLocalDate(): ReleaseDate =
    LocalDate.now().let { ReleaseDate(it.year, it.monthValue, it.dayOfMonth) }
