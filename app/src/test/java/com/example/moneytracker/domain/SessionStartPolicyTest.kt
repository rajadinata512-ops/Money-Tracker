package com.example.moneytracker.domain

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Menguji aturan pembukaan aplikasi (perbaikan bug B02): akun tamu otomatis
 * hanya dibuat pada pemakaian pertama.
 */
class SessionStartPolicyTest {

    @Test
    fun activeSession_isRestored() {
        assertEquals(
            SessionStartAction.RESTORE_SESSION,
            SessionStartPolicy.decide(hasActiveSession = true, hasHadSessionBefore = true),
        )
        assertEquals(
            SessionStartAction.RESTORE_SESSION,
            SessionStartPolicy.decide(hasActiveSession = true, hasHadSessionBefore = false),
        )
    }

    @Test
    fun firstUse_signsInAsGuestAutomatically() {
        assertEquals(
            SessionStartAction.AUTO_GUEST,
            SessionStartPolicy.decide(hasActiveSession = false, hasHadSessionBefore = false),
        )
    }

    @Test
    fun afterLogout_showsLogin_insteadOfNewGuest() {
        assertEquals(
            SessionStartAction.SHOW_LOGIN,
            SessionStartPolicy.decide(hasActiveSession = false, hasHadSessionBefore = true),
        )
    }
}
