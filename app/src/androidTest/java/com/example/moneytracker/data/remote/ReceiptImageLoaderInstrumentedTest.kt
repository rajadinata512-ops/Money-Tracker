package com.example.moneytracker.data.remote

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.moneytracker.domain.CameraTempFile
import com.example.moneytracker.domain.ScanImageSizing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import kotlinx.coroutines.runBlocking
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.moneytracker.data.model.ReceiptScanError
import com.example.moneytracker.data.model.ReceiptScanException
import java.io.ByteArrayOutputStream
import java.io.IOException
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Membutuhkan Android runner + FileProvider dari manifest proyek sebenarnya. */
@RunWith(AndroidJUnit4::class)
class ReceiptImageLoaderInstrumentedTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun twoCapturesHaveDifferentUrisAndFiles() {
        val first = ReceiptImageLoader.newCameraUri(context)
        val second = ReceiptImageLoader.newCameraUri(context)
        try {
            assertNotEquals(first, second)
            assertNotEquals(first.lastPathSegment, second.lastPathSegment)
            assertTrue(File(File(context.cacheDir, CameraTempFile.FOLDER), first.lastPathSegment!!).exists())
            assertTrue(File(File(context.cacheDir, CameraTempFile.FOLDER), second.lastPathSegment!!).exists())
        } finally {
            ReceiptImageLoader.deleteCameraFile(context, first.toString())
            ReceiptImageLoader.deleteCameraFile(context, second.toString())
        }
    }

    @Test fun oldScanCleanupCannotDeleteNewScanPhoto() {
        val first = ReceiptImageLoader.newCameraUri(context)
        val second = ReceiptImageLoader.newCameraUri(context)
        val newFile = File(File(context.cacheDir, CameraTempFile.FOLDER), second.lastPathSegment!!)
        try {
            ReceiptImageLoader.deleteCameraFile(context, first.toString())
            assertTrue(newFile.exists())
        } finally {
            ReceiptImageLoader.deleteCameraFile(context, second.toString())
        }
    }

    @Test fun galleryAndForgedUriNeverDeleteCameraPhoto() {
        val camera = ReceiptImageLoader.newCameraUri(context)
        val file = File(File(context.cacheDir, CameraTempFile.FOLDER), camera.lastPathSegment!!)
        try {
            ReceiptImageLoader.deleteCameraFile(context, "content://media/external/images/media/42")
            ReceiptImageLoader.deleteCameraFile(context, camera.toString() + "/../../other.jpg")
            ReceiptImageLoader.deleteCameraFile(context, camera.toString() + "?override=yes")
            assertTrue(file.exists())
        } finally {
            ReceiptImageLoader.deleteCameraFile(context, camera.toString())
        }
    }

    @Test fun staleFileCleanedButActiveFilePreserved() {
        val dir = File(context.cacheDir, CameraTempFile.FOLDER).apply { mkdirs() }
        val stale = File(dir, CameraTempFile.newFileName())
        val activeUri = ReceiptImageLoader.newCameraUri(context)
        val activeFile = File(dir, activeUri.lastPathSegment!!)
        val old = System.currentTimeMillis() - CameraTempFile.STALE_AFTER_MS - 60_000
        try {
            stale.createNewFile()
            assertTrue(stale.setLastModified(old))
            assertTrue(activeFile.setLastModified(old))
            ReceiptImageLoader.cleanupStaleCameraFiles(context)
            assertFalse(stale.exists())
            assertTrue(activeFile.exists())
        } finally {
            stale.delete()
            ReceiptImageLoader.deleteCameraFile(context, activeUri.toString())
        }
    }
    /** Android riil: bounds-only decodeStream() menghasilkan null untuk JPEG VALID. */
    @Test fun loadJpegReadsValidJpegWithBoundsOnlyDecode() = runBlocking {
        val uri = ReceiptImageLoader.newCameraUri(context)
        try {
            val bitmap = Bitmap.createBitmap(320, 200, Bitmap.Config.ARGB_8888)
            try {
                context.contentResolver.openOutputStream(uri)!!.use { output ->
                    assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 87, output))
                }
            } finally { bitmap.recycle() }
            val encoded = ReceiptImageLoader(context).loadJpeg(uri.toString())
            assertTrue(encoded.isNotEmpty())
            val decoded = BitmapFactory.decodeByteArray(encoded, 0, encoded.size)
            assertTrue(decoded.width > 0 && decoded.height > 0)
            decoded.recycle()
        } finally {
            ReceiptImageLoader.deleteCameraFile(context, uri.toString())
        }
    }

    @Test fun loadJpegRejectsEmptyCameraFile() = runBlocking {
        val uri = ReceiptImageLoader.newCameraUri(context)
        try { assertUnreadable(uri.toString()) }
        finally { ReceiptImageLoader.deleteCameraFile(context, uri.toString()) }
    }

    @Test fun loadJpegRejectsCorruptedJpeg() = runBlocking {
        val uri = ReceiptImageLoader.newCameraUri(context)
        try {
            context.contentResolver.openOutputStream(uri)!!.use { it.write(byteArrayOf(1, 2, 3, 4, 5)) }
            assertUnreadable(uri.toString())
        } finally { ReceiptImageLoader.deleteCameraFile(context, uri.toString()) }
    }

    @Test fun loadJpegResizesLargeJpegWithoutUnboundedDecodedOutput() = runBlocking {
        val uri = ReceiptImageLoader.newCameraUri(context)
        try {
            val bitmap = Bitmap.createBitmap(3000, 2000, Bitmap.Config.ARGB_8888)
            try {
                context.contentResolver.openOutputStream(uri)!!.use {
                    assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it))
                }
            } finally { bitmap.recycle() }
            val encoded = ReceiptImageLoader(context).loadJpeg(uri.toString())
            val decoded = BitmapFactory.decodeByteArray(encoded, 0, encoded.size)
            assertTrue(decoded.width > 0 && decoded.height > 0)
            assertTrue(decoded.width <= ScanImageSizing.MAX_WIDTH)
            assertTrue(decoded.height <= ScanImageSizing.MAX_HEIGHT)
            assertTrue(decoded.width < 3000)
            decoded.recycle()
        } finally { ReceiptImageLoader.deleteCameraFile(context, uri.toString()) }
    }

    @Test fun oldLegacyCameraFileMayBeCleanedOnlyAfterStaleThreshold() {
        val directory = File(context.cacheDir, CameraTempFile.FOLDER).apply { mkdirs() }
        val legacy = File(directory, CameraTempFile.FILE_NAME)
        val old = System.currentTimeMillis() - CameraTempFile.STALE_AFTER_MS - 120_000
        try {
            legacy.writeBytes(byteArrayOf(1))
            assertTrue(legacy.setLastModified(old))
            ReceiptImageLoader.cleanupStaleCameraFiles(context)
            assertFalse(legacy.exists())
        } finally { legacy.delete() }
    }

    private suspend fun assertUnreadable(uri: String) {
        try {
            ReceiptImageLoader(context).loadJpeg(uri)
            fail("Seharusnya tidak menerima gambar rusak/kosong")
        } catch (e: ReceiptScanException) {
            assertEquals(ReceiptScanError.IMAGE_UNREADABLE, e.error)
        }
    }
}
