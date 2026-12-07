package com.example.moneytracker.ui.home

/**
 * Teks banner status sinkron dashboard. Dipisah dari file Compose supaya
 * bisa diuji tanpa Compose.
 *
 * @param hasUncountedPending metadata Firestore (`hasPendingWrites`) masih
 *   menandai perubahan tertunda walaupun tidak ada yang terhitung; tetap
 *   dilaporkan supaya data tidak dianggap sudah tersinkron.
 */
fun syncStatusParts(isFromCache: Boolean, pendingCount: Int, hasUncountedPending: Boolean): List<String> = buildList {
    if (isFromCache) add("Menampilkan data yang tersimpan di HP (offline / belum tersambung server).")
    when {
        pendingCount > 0 -> add("$pendingCount perubahan menunggu konfirmasi server.")
        hasUncountedPending -> add("Ada perubahan yang masih menunggu konfirmasi server.")
    }
}
