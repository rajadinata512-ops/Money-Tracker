package com.example.moneytracker.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingTransferRecheckGateTest {
    @Test fun busyAtLogin_defersUntilAuthenticationFinishes() {
        val gate = PendingTransferRecheckGate()
        gate.onSession("uid-A")
        assertEquals(null, gate.take("uid-A", busy = true))
        val ticket = gate.take("uid-A", busy = false)!!
        assertTrue(gate.isCurrent(ticket, "uid-A", busy = false))
    }

    @Test fun busyAppearsDuringLookup_lookupRerunsAfterBusy() {
        val gate = PendingTransferRecheckGate()
        gate.onSession("uid-A")
        val ticket = gate.take("uid-A", false)!!
        assertFalse(gate.isCurrent(ticket, "uid-A", true))
        gate.defer(ticket)
        assertEquals("uid-A", gate.take("uid-A", false)?.uid)
    }

    @Test fun uidChange_discardsOldLookupResult() {
        val gate = PendingTransferRecheckGate()
        gate.onSession("uid-A")
        val old = gate.take("uid-A", false)!!
        gate.onSession("uid-B")
        assertFalse(gate.isCurrent(old, "uid-B", false))
        assertEquals("uid-B", gate.take("uid-B", false)?.uid)
    }

    @Test fun sameUidNewSession_discardsOldLookupResult() {
        val gate = PendingTransferRecheckGate()
        gate.onSession("uid-A")
        val old = gate.take("uid-A", false)!!
        gate.onSession("uid-A")
        assertFalse(gate.isCurrent(old, "uid-A", false))
    }

    @Test fun manualCheckCanReopenWithoutRestart() {
        val gate = PendingTransferRecheckGate()
        gate.onSession("uid-A")
        gate.take("uid-A", false)
        gate.request("uid-A", manual = true)
        assertTrue(gate.take("uid-A", false)!!.manual)
    }

    @Test fun manualRequestBusy_isStillManualAfterBusy() {
        val gate = PendingTransferRecheckGate()
        gate.onSession("uid-A")
        gate.request("uid-A", true)
        assertEquals(null, gate.take("uid-A", true))
        assertTrue(gate.take("uid-A", false)!!.manual)
    }
}
