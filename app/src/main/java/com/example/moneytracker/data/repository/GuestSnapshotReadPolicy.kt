package com.example.moneytracker.data.repository

/** Migrasi hanya boleh memakai pembacaan server yang bebas antrean lokal. */
object GuestSnapshotReadPolicy {
    fun isSafe(fromCache: Boolean, hasPendingWrites: Boolean): Boolean =
        !fromCache && !hasPendingWrites
}
