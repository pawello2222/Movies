package com.tersacore.movies.domain.usecase

import com.tersacore.movies.domain.service.ConnectivityMonitor
import kotlinx.coroutines.flow.Flow

/** Whether the device is online, so screens can say why something failed and retry when the connection returns. */
internal class ObserveConnectivityUseCase(private val connectivity: ConnectivityMonitor) {
    operator fun invoke(): Flow<Boolean> = connectivity.isOnline
}
