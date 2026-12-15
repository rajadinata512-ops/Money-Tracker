package com.example.moneytracker.domain

import com.example.moneytracker.data.model.TransactionDraft
import com.example.moneytracker.data.model.TransactionType
import com.example.moneytracker.utils.JsonParseException
import com.example.moneytracker.utils.SimpleJson
import java.time.Instant

/**
 * Penyalinan transaksi tamu yang BELUM selesai (Tahap 8 final fix).
 *
 * Disimpan terenkripsi di HP (lihat `EncryptedFileTransferStore`) supaya
 * penyalinan bisa dilanjutkan walau aplikasi tertutup setelah pindah akun.
 *
 * @property guestUid UID akun tamu asal.
 * @property targetUid UID akun tujuan; `null` = login ke akun tujuan belum
 *   selesai / belum diketahui (disimpan SEBELUM login).
 * @property targetLabel teks tujuan untuk pesan (email / "akun Google tersebut").
 * @property targetEmail email tujuan (huruf kecil) jika diketahui sebelum
 *   login. Hanya dipakai untuk mengenali akun tujuan bila aplikasi tertutup
 *   tepat setelah login, sebelum [targetUid] sempat dicatat.
 * @property createdAtMillis waktu dibuat (epoch ms) — informasi saja.
 */
data class PendingGuestTransfer(
    val guestUid: String,
    val targetUid: String?,
    val targetLabel: String,
    val targetEmail: String?,
    val createdAtMillis: Long,
    val snapshot: GuestTransferSnapshot,
    val progress: GuestTransferProgress = GuestTransferProgress(),
) {
    val count: Int get() = snapshot.items.size

    // Isi transaksi & UID utuh tidak ikut tercetak ke log / pesan error.
    override fun toString(): String =
        "PendingGuestTransfer(guest=${guestUid.take(6)}…, target=${targetUid?.take(6)}…, items=$count)"
}

/**
 * Penanda WAL lokal (write-ahead log) dalam snapshot terenkripsi.
 * - attemptedIds disimpan SEBELUM transaction Firestore dikirim.
 * - confirmedIds hanya dicatat setelah server mengonfirmasi transaksi dan
 *   penyimpanan checkpoint berhasil.
 * - conflictIds = ID sudah ada sebelum penyalinan; tidak pernah ditimpa.
 *
 * ID attempted yang belum confirmed maupun conflict dianggap TIDAK PASTI:
 * jangan dibuat ulang otomatis, sebab dokumen mungkin telah dihapus pengguna.
 * Codec v1 lama tidak mempunyai daftar attempted: jika UID sudah bound,
 * seluruh ID konservatif dianggap uncertain agar retry versi baru tidak
 * membangkitkan transaksi yang telah dihapus sebelum upgrade.
 */
data class GuestTransferProgress(
    val attemptedIds: Set<String> = emptySet(),
    val confirmedIds: Set<String> = emptySet(),
    val conflictIds: Set<String> = emptySet(),
) {
    val uncertainIds: Set<String> get() = attemptedIds - confirmedIds - conflictIds
}

/**
 * Teks JSON <-> [PendingGuestTransfer]. Murni Kotlin (diuji tanpa Android).
 * Enkripsi dilakukan di lapisan penyimpanan, BUKAN di sini: hasil [encode]
 * tidak pernah ditulis ke disk apa adanya.
 *
 * Tanggal disimpan sebagai detik + nanodetik epoch (presisi `Instant` utuh,
 * tanpa pembulatan); nominal sebagai `Long` rupiah.
 */
object GuestTransferCodec {

    /** Versi format; naikkan jika bentuk JSON berubah. */
    const val VERSION = 2L
    private const val LEGACY_VERSION = 1L

    fun encode(record: PendingGuestTransfer): ByteArray {
        val json = linkedMapOf<String, Any?>(
            "v" to VERSION,
            "guestUid" to record.guestUid,
            "targetUid" to record.targetUid,
            "targetLabel" to record.targetLabel,
            "targetEmail" to record.targetEmail,
            "createdAt" to record.createdAtMillis,
            "skipped" to record.snapshot.skippedCount.toLong(),
            "attempted" to record.progress.attemptedIds.sorted(),
            "confirmed" to record.progress.confirmedIds.sorted(),
            "conflicts" to record.progress.conflictIds.sorted(),
            "items" to record.snapshot.items.map { item ->
                linkedMapOf<String, Any?>(
                    "id" to item.id,
                    "title" to item.draft.title,
                    "amount" to item.draft.amount,
                    "sec" to item.draft.date.epochSecond,
                    "nano" to item.draft.date.nano.toLong(),
                    "type" to item.draft.type.firestoreValue,
                    "category" to item.draft.category,
                    "note" to item.draft.note,
                )
            },
        )
        return SimpleJson.stringify(json).toByteArray(Charsets.UTF_8)
    }

    /** @throws IllegalArgumentException jika isi rusak / versi tidak dikenal. */
    fun decode(bytes: ByteArray): PendingGuestTransfer {
        val root = try {
            SimpleJson.parse(String(bytes, Charsets.UTF_8)) as? Map<*, *>
        } catch (e: JsonParseException) {
            null
        } ?: throw IllegalArgumentException("Data transfer rusak")
        val version = root["v"]
        require(version == VERSION || version == LEGACY_VERSION) { "Versi data transfer tidak dikenal" }
        val guestUid = root["guestUid"] as? String ?: throw IllegalArgumentException("guestUid hilang")
        val items = (root["items"] as? List<*> ?: throw IllegalArgumentException("items hilang")).map { raw ->
            val item = raw as? Map<*, *> ?: throw IllegalArgumentException("item rusak")
            GuestTransferItem(
                id = item["id"] as? String ?: throw IllegalArgumentException("id hilang"),
                draft = TransactionDraft(
                    title = item["title"] as? String ?: throw IllegalArgumentException("title hilang"),
                    amount = item["amount"] as? Long ?: throw IllegalArgumentException("amount hilang"),
                    date = Instant.ofEpochSecond(
                        item["sec"] as? Long ?: throw IllegalArgumentException("tanggal hilang"),
                        item["nano"] as? Long ?: 0L,
                    ),
                    type = TransactionType.fromFirestore(item["type"] as? String)
                        ?: throw IllegalArgumentException("type rusak"),
                    category = item["category"] as? String ?: throw IllegalArgumentException("category hilang"),
                    note = (item["note"] as? String).orEmpty(),
                ),
            )
        }
        return PendingGuestTransfer(
            guestUid = guestUid,
            targetUid = root["targetUid"] as? String,
            targetLabel = root["targetLabel"] as? String ?: "akun tujuan",
            targetEmail = root["targetEmail"] as? String,
            createdAtMillis = root["createdAt"] as? Long ?: 0L,
            snapshot = GuestTransferSnapshot(guestUid, items, ((root["skipped"] as? Long) ?: 0L).toInt()),
            progress = if (version == LEGACY_VERSION) {
                // Pada v1 *terikat*, proses lama mungkin sudah mengirim batch
                // sebelum aplikasi berhenti. Tidak ada penanda mana yang sukses
                // lalu dihapus pengguna. Jangan replay satu pun secara otomatis.
                // Pada v1 *belum bound*, belum ada transaksi yang mungkin dikirim
                // karena kode lama mewajibkan UID tujuan tersimpan lebih dulu.
                val bound = !(root["targetUid"] as? String).isNullOrBlank()
                if (bound) GuestTransferProgress(attemptedIds = items.map { it.id }.toSet())
                else GuestTransferProgress()
            } else {
                fun ids(key: String): Set<String> {
                    val raw = root[key] as? List<*> ?: throw IllegalArgumentException("$key hilang")
                    val strings = raw.map { it as? String ?: throw IllegalArgumentException("$key rusak") }
                    require(strings.size == strings.toSet().size) { "$key berulang" }
                    return strings.toSet()
                }
                val attempted = ids("attempted")
                val confirmed = ids("confirmed")
                val conflicts = ids("conflicts")
                val possible = items.map { it.id }.toSet()
                require(attempted.all { it in possible } &&
                    confirmed.all { it in attempted } && conflicts.all { it in attempted } &&
                    confirmed.intersect(conflicts).isEmpty()) { "Checkpoint transfer tidak konsisten" }
                GuestTransferProgress(attempted, confirmed, conflicts)
            },
        )
    }
}

/**
 * Jenis kegagalan Firestore saat MEMBACA / MENULIS transfer tamu (Tahap 8
 * final fix). Dicocokkan dari nama kode `FirebaseFirestoreException.Code`
 * (string) supaya murni Kotlin dan bisa diuji.
 *
 * Sementara (coba lagi ONLINE; cache tidak cukup untuk migrasi): jaringan tidak tersedia,
 * batas waktu habis, server sibuk.
 * Permanen (TIDAK boleh dianggap masalah jaringan): izin ditolak, belum
 * login, data tidak valid, dan kode lain yang tidak dikenal.
 */
object FirestoreFailurePolicy {

    /** Kode yang dianggap sementara (dokumentasi gRPC / Firestore error codes). */
    val TRANSIENT_CODES = setOf("UNAVAILABLE", "DEADLINE_EXCEEDED", "RESOURCE_EXHAUSTED", "ABORTED")

    /**
     * @param codeName nama `FirebaseFirestoreException.Code`, atau `null` jika bukan error Firestore.
     * @param isIoError kegagalan I/O jaringan (`java.io.IOException`) tanpa kode Firestore.
     */
    fun isTransient(codeName: String?, isIoError: Boolean = false): Boolean =
        if (codeName != null) codeName in TRANSIENT_CODES else isIoError

    /** Izin ditolak / belum login: sesi tidak sah untuk data itu. */
    fun isPermissionProblem(codeName: String?): Boolean =
        codeName == "PERMISSION_DENIED" || codeName == "UNAUTHENTICATED"
}
