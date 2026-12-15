package com.example.moneytracker.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardTextsTest {

    @Test
    fun syncedOnline_showsNothing() {
        assertTrue(syncStatusParts(isFromCache = false, pendingCount = 0, hasUncountedPending = false).isEmpty())
    }

    @Test
    fun countedPending_isShown() {
        assertEquals(
            listOf("2 perubahan menunggu penyimpanan online. Akan dilanjutkan otomatis saat internet tersedia."),
            syncStatusParts(isFromCache = false, pendingCount = 2, hasUncountedPending = false),
        )
    }

    /** Metadata hasPendingWrites = true tetapi jumlah 0: tetap tidak dianggap tersinkron. */
    @Test
    fun uncountedPending_isStillShown() {
        val parts = syncStatusParts(isFromCache = false, pendingCount = 0, hasUncountedPending = true)
        assertEquals(1, parts.size)
        assertTrue(parts.single().contains("menunggu penyimpanan online"))
    }

    @Test
    fun cacheAndPending_bothShown() {
        assertEquals(2, syncStatusParts(isFromCache = true, pendingCount = 1, hasUncountedPending = false).size)
    }
}
