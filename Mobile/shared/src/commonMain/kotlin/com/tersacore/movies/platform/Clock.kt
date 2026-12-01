package com.tersacore.movies.platform

/** Wall-clock time, injectable for tests. */
internal fun interface Clock {
    fun nowEpochMillis(): Long

    companion object {
        val System: Clock = Clock { currentEpochMillis() }
    }
}

internal expect fun currentEpochMillis(): Long
