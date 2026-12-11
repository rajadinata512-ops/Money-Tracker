package com.example.moneytracker.data.remote

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.moneytracker.data.model.ReceiptScanError
import com.example.moneytracker.data.model.ReceiptScanException
import com.example.moneytracker.domain.CameraTempFile
import com.example.moneytracker.domain.ScanImageSizing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

/**
 * Menyiapkan foto struk sebelum dikirim ke AI — padanan opsi
 * `pickImage(imageQuality: 85, maxWidth: 2000)` Flutter:
 * 1. Baca ukuran foto tanpa memuat isinya.
 * 2. Baca arah foto (EXIF) — foto kamera HP sering tersimpan miring.
 * 3. Decode dengan `inSampleSize` (hemat memori untuk foto 12–50 MP).
 * 4. Putar + perkecil ke batas [ScanImageSizing] dalam satu langkah.
 * 5. Kompres JPEG kualitas 85.
 *
 * Foto kamera disimpan sementara di cache aplikasi (`cache/scan/`) dan
 * DIHAPUS saat tidak dipakai lagi ([deleteCameraFile]): setelah scan berhasil /
 * gagal / dibatalkan, dan saat kamera dibatalkan atau gagal dibuka.
 * Foto galeri tidak pernah disentuh.
 * Isi foto tidak pernah ditulis ke log.
 *
 * @param context context APPLICATION.
 */
class ReceiptImageLoader(private val context: Context) {

    /** @throws ReceiptScanException [ReceiptScanError.IMAGE_UNREADABLE] jika foto tidak bisa dibaca. */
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
        } catch (e: OutOfMemoryError) {
            throw ReceiptScanException(ReceiptScanError.IMAGE_UNREADABLE, e)
        }
    }

    private fun decodeAndCompress(uri: Uri): ByteArray {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: unreadable()
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) unreadable()

        val orientation = try {
            resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (e: IOException) {
            ExifInterface.ORIENTATION_NORMAL // PNG / WebP tanpa EXIF
        }
        val swapsSides = orientation in SWAPPING_ORIENTATIONS

        // Ukuran SETELAH diputar menentukan batas lebar/tinggi.
        val shownWidth = if (swapsSides) bounds.outHeight else bounds.outWidth
        val shownHeight = if (swapsSides) bounds.outWidth else bounds.outHeight
        val (targetWidth, targetHeight) = ScanImageSizing.targetSize(shownWidth, shownHeight)
        val rawTargetWidth = if (swapsSides) targetHeight else targetWidth
        val rawTargetHeight = if (swapsSides) targetWidth else targetHeight

        val options = BitmapFactory.Options().apply {
            inSampleSize = ScanImageSizing.sampleSize(bounds.outWidth, bounds.outHeight, rawTargetWidth, rawTargetHeight)
        }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: unreadable()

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

    /** Arah EXIF -> transformasi (termasuk foto cermin dari kamera depan). */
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

    private fun unreadable(): Nothing = throw ReceiptScanException(ReceiptScanError.IMAGE_UNREADABLE)

    /** Hapus foto kamera sementara jika [uriString] adalah foto itu (foto galeri tidak disentuh). */
    fun deleteCameraFile(uriString: String) = deleteCameraFile(context, uriString)

    companion object {
        private val SWAPPING_ORIENTATIONS = setOf(
            ExifInterface.ORIENTATION_TRANSPOSE,
            ExifInterface.ORIENTATION_ROTATE_90,
            ExifInterface.ORIENTATION_TRANSVERSE,
            ExifInterface.ORIENTATION_ROTATE_270,
        )

        /** Harus sama dengan `android:authorities` FileProvider di AndroidManifest.xml. */
        private fun authority(context: Context) = "${context.packageName}.fileprovider"

        /** Satu file tetap (ditimpa setiap foto), di folder yang didaftarkan res/xml/file_paths.xml. */
        private fun cameraFile(context: Context) =
            File(File(context.cacheDir, CameraTempFile.FOLDER), CameraTempFile.FILE_NAME)

        private fun cameraUri(context: Context): Uri =
            FileProvider.getUriForFile(context, authority(context), cameraFile(context))

        /**
         * URI tujuan foto kamera (`ActivityResultContracts.TakePicture`).
         * Aplikasi kamera menulis ke sini lewat izin sementara dari FileProvider,
         * jadi aplikasi ini TIDAK butuh izin kamera maupun penyimpanan.
         */
        fun newCameraUri(context: Context): Uri {
            val file = cameraFile(context)
            file.parentFile?.mkdirs()
            file.delete()
            return cameraUri(context)
        }

        /**
         * Hapus foto kamera sementara jika — dan HANYA jika — [uriString] persis
         * URI foto kamera milik aplikasi ini (authority FileProvider aplikasi +
         * `scan/struk_kamera.jpg`). URI galeri (`content://media/...`,
         * Photo Picker, aplikasi lain) tidak pernah cocok, jadi tidak terhapus.
         * Yang dihapus selalu file di cache aplikasi sendiri (path dibentuk dari
         * `context.cacheDir`, bukan dari URI), jadi URI buatan tidak bisa
         * mengarahkan penghapusan ke file lain. Tidak pernah melempar.
         */
        fun deleteCameraFile(context: Context, uriString: String) {
            try {
                if (CameraTempFile.isCameraFile(uriString, cameraUri(context).toString())) cameraFile(context).delete()
            } catch (e: IllegalArgumentException) {
                // FileProvider belum terpasang benar: tidak ada file kamera yang pernah dibuat.
            } catch (e: SecurityException) {
                // Tidak boleh terjadi pada cache sendiri; jangan sampai membuat aplikasi crash.
            }
        }
    }
}
