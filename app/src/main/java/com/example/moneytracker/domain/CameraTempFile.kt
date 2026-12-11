package com.example.moneytracker.domain

/**
 * Aturan foto kamera sementara Scan Struk (Tahap 7) — murni Kotlin supaya bisa
 * diuji tanpa Android. Dipakai ReceiptImageLoader.
 *
 * Satu file tetap `cache/scan/struk_kamera.jpg` milik aplikasi (ditimpa setiap
 * foto, dihapus setelah tidak dipakai). Folder ini juga yang didaftarkan di
 * `res/xml/file_paths.xml` (`<cache-path name="scan" path="scan/" />`).
 */
object CameraTempFile {

    const val FOLDER = "scan"
    const val FILE_NAME = "struk_kamera.jpg"

    /**
     * `true` HANYA jika [candidateUri] sama persis dengan [ownCameraUri]
     * (URI FileProvider foto kamera aplikasi ini). URI galeri / Photo Picker /
     * aplikasi lain tidak pernah cocok, jadi tidak pernah dihapus.
     */
    fun isCameraFile(candidateUri: String, ownCameraUri: String): Boolean =
        candidateUri.isNotEmpty() && candidateUri == ownCameraUri
}
