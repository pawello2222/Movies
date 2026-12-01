package com.tersacore.movies.presentation.appstatus

/** What the user can do with the app-wide status. */
sealed interface AppStatusIntent {
    /** "Check Again": probe the backend right away and retry favorites sync. */
    data object CheckAgain : AppStatusIntent
}
