package com.example.moneytracker.viewmodel

/**
 * Satu antrean pemeriksaan pemulihan per sesi autentikasi. Murni Kotlin:
 * dapat diuji tanpa Lifecycle/Firebase. Hasil generasi lama selalu dibuang.
 */
class PendingTransferRecheckGate {
    data class Ticket(val uid: String, val generation: Long, val manual: Boolean)

    private var generation: Long = 0
    private var queuedUid: String? = null
    private var manualRequested = false

    fun onSession(uid: String?) {
        generation++
        queuedUid = uid
        manualRequested = false
    }

    fun request(uid: String, manual: Boolean = false) {
        if (queuedUid != uid) queuedUid = uid
        manualRequested = manualRequested || manual
    }

    fun take(activeUid: String?, busy: Boolean): Ticket? {
        if (busy || activeUid == null || queuedUid != activeUid) return null
        val ticket = Ticket(activeUid, generation, manualRequested)
        queuedUid = null
        manualRequested = false
        return ticket
    }

    fun isCurrent(ticket: Ticket, activeUid: String?, busy: Boolean): Boolean =
        !busy && ticket.uid == activeUid && ticket.generation == generation

    /** Jika busy muncul sesudah lookup dimulai, periksa lagi setelah busy usai. */
    fun defer(ticket: Ticket) {
        if (ticket.generation == generation) request(ticket.uid, ticket.manual)
    }
}
