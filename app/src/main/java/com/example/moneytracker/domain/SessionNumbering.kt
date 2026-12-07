package com.example.moneytracker.domain

import com.example.moneytracker.data.model.SessionUser

/**
 * Aturan nomor sesi (`SessionUser.sessionId`), dipakai `AuthRepository`.
 * Dipisah dari repository supaya bisa diuji tanpa Firebase.
 */
object SessionNumbering {

    /**
     * @param previous sesi yang sedang dipublikasikan (null = sedang keluar).
     * @param uid UID pengguna Firebase yang akan dipublikasikan.
     * @param newId pembuat nomor baru (dipanggil hanya jika perlu).
     * @return nomor sesi LAMA jika UID sama dan belum keluar (mis. account
     *   linking tamu -> email/Google, atau profil diperbarui); nomor BARU jika
     *   masuk dari keadaan keluar atau UID berbeda.
     */
    fun sessionIdFor(previous: SessionUser?, uid: String, newId: () -> Long): Long =
        if (previous != null && previous.uid == uid) previous.sessionId else newId()
}
