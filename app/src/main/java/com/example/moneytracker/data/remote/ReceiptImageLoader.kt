package com.example.moneytracker.data.remote

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.moneytracker.data.model.ReceiptScanError
import com.example.moneytracker.data.model.ReceiptScanException
import com.example.moneytracker.domain.CameraTempFile
import com.example.moneytracker.domain.CameraFileLeaseRegistry
import com.example.moneytracker.domain.ScanImageSizing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

/**
 * Decode EXIF, resize, compress sesuai Tahap 7. Setiap capture memakai file unik.
 * Gallery/Photo Picker sama sekali tidak dihapus oleh release().
 */
class ReceiptImageLoader(private val context: Context) {

    suspend fun loadJpeg(uriString: String): ByteArray = withContext(Dispatchers.IO) {
        try {
            decodeAndCompress(Uri.parse(uriString))
        } catch (e: ReceiptScanException) {
            throw e
        } catch (e: IOException) {
            throw ReceiptScanException(ReceiptScanError.IMAGE_UNREADABLE, e)
        } catch (e: SecurityException) {
            throw ReceiptScanException(ReceiptScanError.IMAGE_UNREADABLE, e)
        } catch (e: IllegalArgumentException) {
            throw ReceiptScanException(ReceiptScanError.IMAGE_UNREADABLE, e)
        } catch (e: IllegalStateException) {
            throw ReceiptScanException(ReceiptScanError.IMAGE_UNREADABLE, e)
        } catch (e: OutOfMemoryError) {
            throw ReceiptScanException(ReceiptScanError.IMAGE_UNREADABLE, e)
        }
    }

    private fun decodeAndCompress(uri: Uri): ByteArray {
        val resolver = context.contentResolver
        // Check the file signature, not only its provider MIME type.
        val signature = ByteArray(5)
        val count = resolver.openInputStream(uri)?.use { input ->
            var n = 0
            while (n < signature.size) {
                val read = input.read(signature, n, signature.size - n)
                if (read <= 0) break
                n += read
            }
            n
        } ?: unreadable()
        if (count == 5 && String(signature, Charsets.US_ASCII) == "%PDF-") {
            return renderReceiptPdf(uri)
        }
        // BitmapFactory.decodeStream MENGEMBALIKAN null ketika inJustDecodeBounds=true.
        // Itu bukan kegagalan decoding; lihat hanya hasil outWidth/outHeight.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsStream = resolver.openInputStream(uri) ?: unreadable()
        boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) unreadable()

        val orientation = try {
            resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (e: IOException) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val swapsSides = orientation in SWAPPING_ORIENTATIONS
        val shownWidth = if (swapsSides) bounds.outHeight else bounds.outWidth
        val shownHeight = if (swapsSides) bounds.outWidth else bounds.outHeight
        val (targetWidth, targetHeight) = ScanImageSizing.targetSize(shownWidth, shownHeight)
        val rawTargetWidth = if (swapsSides) targetHeight else targetWidth
        val rawTargetHeight = if (swapsSides) targetWidth else targetHeight

        val options = BitmapFactory.Options().apply {
            inSampleSize = ScanImageSizing.sampleSize(
                bounds.outWidth, bounds.outHeight, rawTargetWidth, rawTargetHeight,
            )
        }
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: unreadable()
        val matrix = Matrix().apply {
            postScale(rawTargetWidth.toFloat() / decoded.width, rawTargetHeight.toFloat() / decoded.height)
            applyOrientation(this, orientation)
        }
        val output = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        try {
            return ByteArrayOutputStream().use { stream ->
                if (!output.compress(Bitmap.CompressFormat.JPEG, ScanImageSizing.JPEG_QUALITY, stream)) unreadable()
                stream.toByteArray()
            }
        } finally {
            if (output !== decoded) output.recycle()
            decoded.recycle()
        }
    }

    // A local, bounded copy supplies a seekable descriptor even for cloud providers.
    // Only a single-page receipt is accepted, to avoid silently ignoring other pages.
    private fun renderReceiptPdf(uri: Uri): ByteArray {
        val temp = File.createTempFile("receipt_pdf_", ".pdf", context.cacheDir)
        try {
            val input = context.contentResolver.openInputStream(uri) ?: unreadable()
            input.use { source ->
                temp.outputStream().use { target ->
                    val buffer = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val n = source.read(buffer)
                        if (n <= 0) break
                        total += n
                        if (total > 20L * 1024 * 1024) unreadable()
                        target.write(buffer, 0, n)
                    }
                }
            }
            val fd = ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = try { PdfRenderer(fd) } catch (e: Exception) {
                fd.close()
                throw e
            }
            renderer.use { pdf ->
                if (pdf.pageCount != 1) unreadable()
                pdf.openPage(0).use { page ->
                    if (page.width <= 0 || page.height <= 0) unreadable()
                    val scale = minOf(
                        ScanImageSizing.MAX_WIDTH.toDouble() / page.width,
                        ScanImageSizing.MAX_HEIGHT.toDouble() / page.height,
                        4.0,
                    )
                    val width = (page.width * scale).toInt().coerceAtLeast(1)
                    val height = (page.height * scale).toInt().coerceAtLeast(1)
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    try {
                        bitmap.eraseColor(android.graphics.Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        return ByteArrayOutputStream().use { out ->
                            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, ScanImageSizing.JPEG_QUALITY, out)) unreadable()
                            out.toByteArray()
                        }
                    } finally {
                        bitmap.recycle()
                    }
                }
            }
        } finally {
            temp.delete()
        }
    }

    private fun applyOrientation(matrix: Matrix, orientation: Int) {
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.postRotate(90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.postRotate(-90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(-90f)
        }
    }

    private fun unreadable(): Nothing =
        throw ReceiptScanException(ReceiptScanError.IMAGE_UNREADABLE)

    fun deleteCameraFile(uriString: String) = deleteCameraFile(context, uriString)

    companion object {
        private val SWAPPING_ORIENTATIONS = setOf(
            ExifInterface.ORIENTATION_TRANSPOSE,
            ExifInterface.ORIENTATION_ROTATE_90,
            ExifInterface.ORIENTATION_TRANSVERSE,
            ExifInterface.ORIENTATION_ROTATE_270,
        )

        /** Foto yang ditangani proses aktif tidak boleh dibersihkan sebagai foto kedaluwarsa. */
        private val fileLeases = CameraFileLeaseRegistry()

        private fun authority(context: Context) = "${context.packageName}.fileprovider"
        private fun cameraDirectory(context: Context): File {
            val base = try { context.cacheDir.canonicalFile } catch (e: IOException) {
                throw IllegalStateException("Cache aplikasi tidak dapat dibaca", e)
            }
            val dir = try { File(base, CameraTempFile.FOLDER).canonicalFile } catch (e: IOException) {
                throw IllegalStateException("Direktori foto sementara tidak dapat dibaca", e)
            }
            // Menolak direktori `scan` jika dialihkan menjadi symlink ke luar cache.
            if (dir.parentFile != base) throw SecurityException("Direktori foto tidak berada di cache aplikasi")
            return dir
        }

        /**
         * TakePicture menulis ke URI FileProvider masing-masing, tidak memerlukan izin CAMERA.
         * Tidak menghapus foto capture lain yang mungkin masih dipakai.
         */
        fun newCameraUri(context: Context): Uri {
            cleanupStaleCameraFiles(context)
            val directory = cameraDirectory(context)
            if (!directory.isDirectory && !directory.mkdirs()) {
                throw IllegalStateException("Direktori foto sementara tidak dapat dibuat")
            }
            repeat(4) {
                val file = File(directory, CameraTempFile.newFileName())
                val created = try {
                    file.createNewFile()
                } catch (e: IOException) {
                    // HomeScreen menangani RuntimeException dari operasi kamera.
                    throw IllegalStateException("File foto sementara tidak dapat dibuat", e)
                }
                if (created) {
                    fileLeases.acquire(file.name)
                    try {
                        return FileProvider.getUriForFile(context, authority(context), file)
                    } catch (e: RuntimeException) {
                        fileLeases.finish(file.name) { !file.exists() || file.delete() }
                        throw e
                    }
                }
            }
            throw IllegalStateException("Tidak dapat mengalokasikan file foto unik")
        }

        /**
         * Hanya FileProvider aplikasi, root `scan`, nama acak valid, dan URI kanonis
         * yang boleh diterjemahkan ke file privat. URI pihak lain/path traversal
         * tidak pernah dipakai untuk membangun path penghapusan.
         */
        private fun ownedFileOrNull(context: Context, uriString: String): File? {
            val uri = Uri.parse(uriString)
            if (uri.scheme != "content" || uri.authority != authority(context)) return null
            if (uri.query != null || uri.fragment != null) return null
            val segments = uri.pathSegments
            if (segments.size != 2 || segments[0] != CameraTempFile.FOLDER) return null
            val name = segments[1]
            if (!CameraTempFile.isManagedFileName(name)) return null
            val dir = cameraDirectory(context).canonicalFile
            val file = File(dir, name).canonicalFile
            if (file.parentFile != dir) return null
            if (FileProvider.getUriForFile(context, authority(context), file).toString() != uriString) return null
            return file
        }

        /**
         * Mengakhiri kepemilikan file meskipun delete() gagal. Dengan begitu
         * file yang tertinggal tidak terkunci di daftar aktif selama proses hidup.
         * Hanya URI FileProvider valid milik aplikasi yang diperbolehkan.
         */
        fun deleteCameraFile(context: Context, uriString: String) {
            try {
                val file = ownedFileOrNull(context, uriString) ?: return
                fileLeases.finish(file.name) { !file.exists() || file.delete() }
            } catch (_: IOException) {
                // File tetap tersedia untuk stale cleanup berikutnya.
            } catch (_: IllegalArgumentException) {
                // Bukan URI kamera milik aplikasi / FileProvider salah konfigurasi.
            } catch (_: IllegalStateException) {
                // Cache tidak tersedia sementara.
            } catch (_: SecurityException) {
                // Tidak membuka atau menghapus file di luar folder yang diizinkan.
            }
        }

        /**
         * Hanya foto yang tidak lagi digunakan dan sudah cukup tua yang dibuang.
         * Legacy `struk_kamera.jpg` juga boleh dibuang setelah tujuh hari;
         * foto lama yang masih digunakan tidak bisa dideteksi lintas proses,
         * sehingga TTL ini sengaja konservatif.
         */
        fun cleanupStaleCameraFiles(context: Context, nowMillis: Long = System.currentTimeMillis()) {
            try {
                val dir = cameraDirectory(context).canonicalFile
                val candidates = dir.listFiles() ?: return
                candidates.forEach { candidate ->
                    val name = candidate.name
                    val managed = CameraTempFile.isManagedFileName(name) || name == CameraTempFile.FILE_NAME
                    if (!managed || fileLeases.isActive(name) || !candidate.isFile) return@forEach
                    val modified = candidate.lastModified()
                    if (modified <= 0L || modified > nowMillis) return@forEach
                    if (nowMillis - modified < CameraTempFile.STALE_AFTER_MS) return@forEach
                    if (candidate.canonicalFile.parentFile != dir) return@forEach
                    // Gagal delete? Tetap tidak aktif; retry pada cleanup selanjutnya.
                    candidate.delete()
                }
            } catch (_: IOException) {
                // Tidak mengekspos path, nama file, atau data foto di Logcat.
            } catch (_: SecurityException) {
                // Direktori tidak dapat diakses saat ini.
            } catch (_: IllegalArgumentException) {
                // Sistem file/metadata tidak valid.
            } catch (_: IllegalStateException) {
                // Cache aplikasi belum siap; jangan crash.
            }
        }
    }
}
