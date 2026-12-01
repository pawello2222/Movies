package com.tersacore.movies.platform

import kotlinx.coroutines.flow.StateFlow

/** Whether the device currently has an internet connection. */
interface ConnectivityMonitor {
    val isOnline: StateFlow<Boolean>
}
