package com.example.moneytracker.domain

import com.example.moneytracker.data.model.SessionUser
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionNumberingTest {

    private var counter = 0L
    private fun next(): Long = ++counter

    @Test
    fun firstLogin_getsNewId() {
        assertEquals(1L, SessionNumbering.sessionIdFor(null, "A", ::next))
    }

    @Test
    fun accountLinking_sameUid_keepsId() {
        val guest = SessionUser("A", null, isAnonymous = true, sessionId = 5)
        assertEquals(5L, SessionNumbering.sessionIdFor(guest, "A", ::next))
        assertEquals(0L, counter)
    }

    @Test
    fun reloginAfterLogout_sameUid_getsNewId() {
        // Setelah keluar, previous = null -> nomor baru walaupun UID sama.
        counter = 5
        assertEquals(6L, SessionNumbering.sessionIdFor(null, "A", ::next))
    }

    @Test
    fun otherUid_getsNewId() {
        val a = SessionUser("A", "a@x.co", isAnonymous = false, sessionId = 1)
        counter = 1
        assertEquals(2L, SessionNumbering.sessionIdFor(a, "B", ::next))
    }
}
