package com.example.moneytracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

class HistoryMonthSelectionTest {
    private val now = YearMonth.of(2026, 12)
    private val august = YearMonth.of(2026, 8)
    private val november = YearMonth.of(2026, 11)

    @Test fun emptyInitialCacheDoesNotSettleSelection() {
        val result = HistoryMonthSelection(now).onSnapshot(null, serverVerified = false)
        assertEquals(now, result.month)
        assertTrue(!result.serverSnapshotAccepted)
    }

    @Test fun firstCacheSnapshotCanChooseProvisionalMonth() {
        val result = HistoryMonthSelection(now).onSnapshot(august, serverVerified = false)
        assertEquals(august, result.month)
        assertTrue(!result.serverSnapshotAccepted)
    }

    @Test fun newerServerSnapshotSupersedesProvisionalCache() {
        val cache = HistoryMonthSelection(now).onSnapshot(august, serverVerified = false)
        val server = cache.onSnapshot(november, serverVerified = true)
        assertEquals(november, server.month)
        assertTrue(server.serverSnapshotAccepted)
    }

    @Test fun verifiedEmptySnapshotSettlesOnCurrentMonth() {
        val result = HistoryMonthSelection(now).onSnapshot(null, serverVerified = true)
        assertEquals(now, result.month)
        assertTrue(result.serverSnapshotAccepted)
    }

    @Test fun verifiedServerAfterEmptyCacheCanFindNewestMonth() {
        val cache = HistoryMonthSelection(now).onSnapshot(null, serverVerified = false)
        assertEquals(november, cache.onSnapshot(november, serverVerified = true).month)
    }

    @Test fun userChoiceWinsAgainstLaterServerResults() {
        val selected = HistoryMonthSelection(now).chooseManually(august)
        assertEquals(august, selected.onSnapshot(november, serverVerified = true).month)
    }

    @Test fun userChoiceWinsAgainstPartialCacheUpdates() {
        val selected = HistoryMonthSelection(now).chooseManually(august)
        assertEquals(august, selected.onSnapshot(november, serverVerified = false).month)
    }

    @Test fun addingTransactionAfterServerVerifiedDoesNotMoveMonth() {
        val verified = HistoryMonthSelection(now).onSnapshot(august, serverVerified = true)
        assertEquals(august, verified.onSnapshot(november, serverVerified = true).month)
    }

    @Test fun manualChoiceAfterServerVerifiedStillWorks() {
        val verified = HistoryMonthSelection(now).onSnapshot(november, serverVerified = true)
        assertEquals(august, verified.chooseManually(august).month)
    }

    @Test fun retryingSameSnapshotDoesNotChangeState() {
        val verified = HistoryMonthSelection(now).onSnapshot(november, serverVerified = true)
        assertEquals(verified, verified.onSnapshot(november, serverVerified = true))
    }

    @Test fun newSessionStartsUnselectedAndUnsettled() {
        val oldSession = HistoryMonthSelection(now).chooseManually(august)
        val newSession = HistoryMonthSelection(now)
        assertTrue(oldSession.manuallyChosen)
        assertTrue(!newSession.manuallyChosen && !newSession.serverSnapshotAccepted)
    }
}
