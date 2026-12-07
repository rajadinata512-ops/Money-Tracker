package com.example.moneytracker.ui.components

import com.example.moneytracker.viewmodel.PendingWriteStatus
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingWritesTextTest {

    @Test
    fun certainCount_isStatedExactly() {
        val text = pendingWarningText(PendingWriteStatus(2, isCertain = true), isGuest = false)
        assertTrue(text.startsWith("Ada 2 perubahan"))
        assertTrue(text.contains("masuk lagi di HP ini"))
    }

    @Test
    fun unknownStatus_isNotTreatedAsZero() {
        val status = PendingWriteStatus(0, isCertain = false, isLoaded = false)
        assertTrue(status.needsWarning)
        assertTrue(pendingWarningText(status, isGuest = true).contains("belum bisa dipastikan"))
    }

    @Test
    fun guest_isToldChangesWillNeverBeSent() {
        val text = pendingWarningText(PendingWriteStatus(1, isCertain = false, isLoaded = false), isGuest = true)
        assertTrue(text.contains("setidaknya 1"))
        assertTrue(text.contains("tidak akan pernah terkirim"))
    }

    @Test
    fun certainZero_needsNoWarning() {
        assertFalse(PendingWriteStatus.NONE.needsWarning)
    }

    @Test
    fun loadedButUncounted_saysCountUnknown() {
        val status = PendingWriteStatus(0, isCertain = false, isLoaded = true)
        val text = pendingWarningText(status, isGuest = false)
        assertTrue(status.needsWarning)
        assertTrue(text.contains("jumlah pastinya tidak diketahui"))
        assertFalse(text.contains("belum selesai dimuat"))
    }
}
