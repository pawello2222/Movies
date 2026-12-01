package com.tersacore.movies.platform

import com.tersacore.movies.domain.model.ReleaseDate
import com.tersacore.movies.domain.service.Clock

/** The device's wall clock and calendar. */
internal object SystemClock : Clock {
    override fun nowEpochMillis(): Long = currentEpochMillis()

    override fun today(): ReleaseDate = currentLocalDate()
}

internal expect fun currentEpochMillis(): Long

/** Today's Gregorian date in the device's time zone. */
internal expect fun currentLocalDate(): ReleaseDate
