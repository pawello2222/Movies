package com.tersacore.movies.domain.model

/** A calendar date as published by TMDB (`yyyy-MM-dd`), without time zone semantics. Ordered chronologically. */
data class ReleaseDate(val year: Int, val month: Int, val day: Int) : Comparable<ReleaseDate> {
    val isoString: String
        get() = "${year.toString().padStart(4, '0')}-${month.pad()}-${day.pad()}"

    override fun compareTo(other: ReleaseDate): Int = compareValuesBy(this, other, {
        it.year
    }, { it.month }, { it.day })

    companion object {
        private val pattern = Regex("""^(\d{4})-(\d{2})-(\d{2})$""")

        /** Parses `yyyy-MM-dd`; returns `null` for blank or malformed input (TMDB sends `""` for unknown dates). */
        fun parse(value: String?): ReleaseDate? {
            val match = value?.let { pattern.matchEntire(it.trim()) } ?: return null
            val (year, month, day) = match.destructured
            val date = ReleaseDate(year.toInt(), month.toInt(), day.toInt())
            return date.takeIf { it.month in 1..12 && it.day in 1..31 }
        }
    }
}

private fun Int.pad(): String = toString().padStart(2, '0')
