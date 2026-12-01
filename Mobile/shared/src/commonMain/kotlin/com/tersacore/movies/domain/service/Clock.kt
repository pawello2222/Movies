package com.tersacore.movies.domain.service

import com.tersacore.movies.domain.model.ReleaseDate

/** The current time and calendar date, injectable so that time-based rules are deterministic in tests. */
internal interface Clock {
    fun nowEpochMillis(): Long

    /** Today's date in the user's time zone (Gregorian calendar), comparable with a [ReleaseDate]. */
    fun today(): ReleaseDate
}
