package com.example.moneytracker.viewmodel

import com.example.moneytracker.data.model.SessionUser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Permintaan "pindah dari akun tamu" (beserta password sementara) hanya sah
 * selama sesi masih akun tamu yang sama.
 */
class GuestSwitchRequestTest {

    private val request = GuestSwitchRequest.Email(
        email = "nama@email.com",
        password = "rahasia123",
        guestUid = "tamuA",
    )

    @Test
    fun sameGuestSession_isValid() {
        assertTrue(request.isStillValidFor(SessionUser(uid = "tamuA", email = null, isAnonymous = true)))
    }

    @Test
    fun loggedOut_orOtherAccount_orUpgradedGuest_isInvalid() {
        // Logout.
        assertFalse(request.isStillValidFor(null))
        // Sesi berganti ke tamu lain.
        assertFalse(request.isStillValidFor(SessionUser(uid = "tamuB", email = null, isAnonymous = true)))
        // Tamu yang sama sudah di-upgrade (UID sama, bukan anonymous lagi).
        assertFalse(request.isStillValidFor(SessionUser(uid = "tamuA", email = "a@b.co", isAnonymous = false)))
    }

    @Test
    fun toString_hidesPassword() {
        assertFalse(request.toString().contains("rahasia123"))
        assertEquals(true, request.toString().contains("***"))
    }
}
