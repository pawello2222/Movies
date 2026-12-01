package com.tersacore.movies.data.local

/** Where a favorite stands relative to the backend. Stored in the `favorite.sync_state` column. */
internal enum class SyncState(val dbValue: String) {
    SYNCED("synced"),
    PENDING_ADD("pending_add"),

    /** Removed on this device; a tombstone until the backend confirms the delete. */
    PENDING_DELETE("pending_delete"),

    /** The backend rejected it permanently (e.g. unknown movie); kept on device and never re-sent. */
    LOCAL_ONLY("local_only"),
    ;

    companion object {
        /** The schema's CHECK constraint rules out other values; an unknown one is treated as never-to-sync. */
        fun from(dbValue: String): SyncState = entries.firstOrNull { it.dbValue == dbValue } ?: LOCAL_ONLY
    }
}
