package com.example.moneytracker.domain

import java.util.UUID

/** Nama foto sementara hanya berasal dari generator internal; bukan path dari pengguna. */
object CameraTempFile {
    const val FOLDER = "scan"

    /** Nama historis: dipertahankan untuk kompatibilitas, TIDAK untuk capture baru. */
    const val FILE_NAME = "struk_kamera.jpg"
    private const val PREFIX = "struk_kamera_"
    private const val SUFFIX = ".jpg"
    private val MANAGED_NAME = Regex("^struk_kamera_[0-9a-f]{32}\\.jpg$")

    /** Tujuh hari menghindari penghapusan foto yang masih menunggu Activity kamera. */
    const val STALE_AFTER_MS = 7L * 24 * 60 * 60 * 1000

    fun newFileName(): String = PREFIX + UUID.randomUUID().toString().replace("-", "") + SUFFIX

    fun isManagedFileName(fileName: String): Boolean = MANAGED_NAME.matches(fileName)

    /** API lama untuk source/test tahap sebelumnya; tidak cukup sebagai validasi path. */
    fun isCameraFile(candidateUri: String, ownCameraUri: String): Boolean =
        candidateUri.isNotEmpty() && candidateUri == ownCameraUri
}
