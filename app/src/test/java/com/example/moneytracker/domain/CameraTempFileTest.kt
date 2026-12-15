package com.example.moneytracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraTempFileTest {
    @Test fun uniqueNameOnEveryCapture() {
        val names = (1..120).map { CameraTempFile.newFileName() }
        assertEquals(names.size, names.toSet().size)
    }

    @Test fun generatedNamesOnlyUseAllowedFormat() {
        repeat(80) { assertTrue(CameraTempFile.isManagedFileName(CameraTempFile.newFileName())) }
    }

    @Test fun preventsPathTraversalAndForeignNames() {
        val bad = listOf(
            "../struk_kamera_123456789012345678901234567890ab.jpg",
            "struk_kamera.jpg", "photo.jpg", "struk_kamera_123456789012345678901234567890ab.png",
            "struk_kamera_123456789012345678901234567890ab.jpg/../other",
            "struk_kamera_123456789012345678901234567890ab.jpg?query=x",
            "struk_kamera_123456789012345678901234567890AB.jpg",
        )
        bad.forEach { assertFalse(it, CameraTempFile.isManagedFileName(it)) }
    }

    @Test fun cameraFileComparisonIsExactForLegacyCallers() {
        val uri = "content://com.example.moneytracker.fileprovider/scan/struk_kamera.jpg"
        assertTrue(CameraTempFile.isCameraFile(uri, uri))
        assertFalse(CameraTempFile.isCameraFile("content://media/scan/struk_kamera.jpg", uri))
        assertFalse(CameraTempFile.isCameraFile("", uri))
    }

    @Test fun staleThresholdAtLeastOneDay() {
        assertTrue(CameraTempFile.STALE_AFTER_MS >= 24L * 60 * 60 * 1000)
    }
}
