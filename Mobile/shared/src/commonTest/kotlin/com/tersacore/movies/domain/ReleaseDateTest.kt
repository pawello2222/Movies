package com.tersacore.movies.domain

import com.tersacore.movies.domain.model.ReleaseDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReleaseDateTest {
    @Test
    fun parsesIsoDate() {
        assertEquals(ReleaseDate(2026, 3, 7), ReleaseDate.parse("2026-03-07"))
    }

    @Test
    fun roundTripsIsoString() {
        assertEquals("2026-03-07", ReleaseDate(2026, 3, 7).isoString)
    }

    @Test
    fun returnsNullForBlankOrMalformedInput() {
        listOf(null, "", " ", "2026-3-7", "2026-13-01", "2026-00-10", "not a date").forEach {
            assertNull(ReleaseDate.parse(it), "expected null for '$it'")
        }
    }
}
