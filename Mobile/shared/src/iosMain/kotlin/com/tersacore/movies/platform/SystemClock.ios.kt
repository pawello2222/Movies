package com.tersacore.movies.platform

import com.tersacore.movies.domain.model.ReleaseDate
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarIdentifierGregorian
import platform.Foundation.NSCalendarUnitDay
import platform.Foundation.NSCalendarUnitMonth
import platform.Foundation.NSCalendarUnitYear
import platform.Foundation.NSDate
import platform.Foundation.timeIntervalSince1970

internal actual fun currentEpochMillis(): Long = (NSDate().timeIntervalSince1970 * 1000).toLong()

internal actual fun currentLocalDate(): ReleaseDate {
    // TMDB dates are Gregorian; the user's own calendar (e.g. Buddhist) would number the year differently.
    val calendar = NSCalendar.calendarWithIdentifier(NSCalendarIdentifierGregorian) ?: NSCalendar.currentCalendar
    val components = calendar.components(NSCalendarUnitYear or NSCalendarUnitMonth or NSCalendarUnitDay, NSDate())
    return ReleaseDate(components.year.toInt(), components.month.toInt(), components.day.toInt())
}
