package com.example.moneytracker.data.repository

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuestSnapshotReadPolicyTest {
    @Test fun emptyCacheOffline_mustNotCountAsEmptyAccount() {
        assertFalse(GuestSnapshotReadPolicy.isSafe(fromCache = true, hasPendingWrites = false))
    }
    @Test fun partialCacheOnline_mustNotCountAsCompleteAccount() {
        assertFalse(GuestSnapshotReadPolicy.isSafe(fromCache = true, hasPendingWrites = false))
    }
    @Test fun serverDataWithLocalWrites_mustWaitForSync() {
        assertFalse(GuestSnapshotReadPolicy.isSafe(fromCache = false, hasPendingWrites = true))
    }
    @Test fun fullServerSnapshotWithoutPendingWrites_isSafe() {
        assertTrue(GuestSnapshotReadPolicy.isSafe(fromCache = false, hasPendingWrites = false))
    }
}
