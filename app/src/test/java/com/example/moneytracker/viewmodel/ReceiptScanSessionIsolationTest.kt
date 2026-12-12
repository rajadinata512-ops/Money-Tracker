package com.example.moneytracker.viewmodel

import com.example.moneytracker.data.model.ReceiptScanError
import com.example.moneytracker.data.model.ReceiptScanException
import com.example.moneytracker.data.model.ScannedReceipt
import com.example.moneytracker.data.model.SessionKey
import com.example.moneytracker.data.model.SessionUser
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.lifecycle.SavedStateHandle
import com.example.moneytracker.data.repository.ReceiptScanner
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class ReceiptScanSessionIsolationTest {
    private val a = SessionKey("uid-A", 1)
    private val b = SessionKey("uid-B", 2)
    private val aNew = SessionKey("uid-A", 3)
    private val result = ScannedReceipt("Teh", 10_000L, "Makanan", LocalDate.of(2026, 12, 12), true)

    private class FakeScanner : ReceiptScanner {
        val pending = CompletableDeferred<ScannedReceipt>()
        val calls = mutableListOf<String>()
        val releases = mutableListOf<String>()
        override suspend fun scan(imageUri: String): ScannedReceipt {
            calls.add(imageUri)
            return pending.await()
        }
        override fun release(imageUri: String) { releases.add(imageUri) }
    }

    private lateinit var scanner: FakeScanner
    private lateinit var subject: ReceiptScanViewModel

    @Before fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        scanner = FakeScanner()
        subject = ReceiptScanViewModel(scanner)
    }
    @After fun finish() { Dispatchers.resetMain() }

    @Test fun logoutCancelsPreviousScan() = runTest {
        subject.resetFor(a)
        assertTrue(subject.scan(a, "content://camera/one"))
        subject.resetFor(null)
        assertEquals(ReceiptScanState.Idle, subject.state.value)
        assertFalse(subject.scan(a, "content://camera/old-callback"))
        assertEquals(listOf("content://camera/one"), scanner.calls)
        assertTrue(scanner.releases.contains("content://camera/old-callback"))
    }

    @Test fun oldCameraCallbackCannotStartAfterUserSwitch() = runTest {
        subject.resetFor(a)
        subject.resetFor(b)
        assertFalse(subject.scan(a, "content://camera/old"))
        assertTrue(subject.scan(b, "content://camera/new"))
        assertEquals(listOf("content://camera/new"), scanner.calls)
    }

    @Test fun sameUidNewSessionCannotUseOldCallback() = runTest {
        subject.resetFor(a)
        subject.resetFor(aNew)
        assertFalse(subject.scan(a, "content://camera/old"))
        assertTrue(subject.scan(aNew, "content://camera/new"))
    }

    @Test fun lateResultCannotLeakToNewSession() = runTest {
        subject.resetFor(a)
        subject.scan(a, "content://camera/first")
        subject.resetFor(b)
        scanner.pending.complete(result)
        assertEquals(ReceiptScanState.Idle, subject.state.value)
    }

    @Test fun galleryRejectedFromPreviousSessionGetsReleasedWithoutScanning() = runTest {
        subject.resetFor(null)
        assertFalse(subject.scan(a, "content://media/external/images/1"))
        assertTrue(scanner.calls.isEmpty())
        assertEquals(listOf("content://media/external/images/1"), scanner.releases)
    }
    @Test fun scanWithoutExplicitActiveSessionMustBeRejected() = runTest {
        assertFalse(subject.scan(a, "content://camera/no-session"))
        assertTrue(scanner.calls.isEmpty())
        assertTrue(scanner.releases.contains("content://camera/no-session"))
    }

    @Test fun oldCameraActivityResultAfterSwitchCannotScanNewAccount() = runTest {
        subject.resetFor(a)
        assertTrue(subject.beginCameraLaunch(a, "content://camera/A"))
        subject.resetFor(b)
        assertFalse(subject.completeCameraLaunch(saved = true))
        assertTrue(scanner.calls.isEmpty())
        assertTrue(scanner.releases.contains("content://camera/A"))
    }

    @Test fun oldCameraCallbackSameUidNewSessionIsRejected() = runTest {
        subject.resetFor(a)
        assertTrue(subject.beginCameraLaunch(a, "content://camera/old"))
        subject.resetFor(aNew)
        assertFalse(subject.completeCameraLaunch(saved = true))
        assertTrue(scanner.releases.contains("content://camera/old"))
    }

    @Test fun cancelledCameraCaptureReleasesOnlyItsOwnUri() = runTest {
        subject.resetFor(a)
        assertTrue(subject.beginCameraLaunch(a, "content://camera/cancelled"))
        assertFalse(subject.completeCameraLaunch(saved = false))
        assertEquals(listOf("content://camera/cancelled"), scanner.releases)
    }

    @Test fun oldGalleryCallbackAfterLogoutDoesNotInvokeGemini() = runTest {
        subject.resetFor(a)
        assertTrue(subject.beginGalleryLaunch(a))
        subject.resetFor(null)
        assertFalse(subject.completeGalleryLaunch("content://media/gallery/old"))
        assertTrue(scanner.calls.isEmpty())
        // Release galeri tidak boleh diterjemahkan menjadi deleteContent URI.
        assertTrue(scanner.releases.contains("content://media/gallery/old"))
    }

    @Test fun galleryCallbackSameUidDifferentSessionCannotScan() = runTest {
        subject.resetFor(a)
        assertTrue(subject.beginGalleryLaunch(a))
        subject.resetFor(aNew)
        assertFalse(subject.completeGalleryLaunch("content://media/gallery/old"))
        assertTrue(scanner.calls.isEmpty())
    }

    @Test fun cameraCallbackAfterRotationRetainsLaunchOrigin() = runTest {
        val handle = SavedStateHandle()
        val oldVm = ReceiptScanViewModel(scanner, handle)
        oldVm.resetFor(a)
        assertTrue(oldVm.beginCameraLaunch(a, "content://camera/rotation"))
        val recreated = ReceiptScanViewModel(scanner, handle)
        recreated.resetFor(a)
        assertTrue(recreated.completeCameraLaunch(saved = true))
        assertEquals(listOf("content://camera/rotation"), scanner.calls)
    }

    @Test fun callbackFromPreviousProcessEpochIsRejectedEvenIfSessionNumberReused() = runTest {
        val handle = SavedStateHandle()
        val oldVm = ReceiptScanViewModel(scanner, handle, processNonce = "process-original")
        oldVm.resetFor(a)
        assertTrue(oldVm.beginCameraLaunch(a, "content://camera/recovered"))
        val recreated = ReceiptScanViewModel(scanner, handle, processNonce = "process-restart")
        recreated.resetFor(a)
        assertFalse(recreated.completeCameraLaunch(saved = true))
        assertTrue(scanner.calls.isEmpty())
        assertTrue(scanner.releases.contains("content://camera/recovered"))
    }

    @Test fun authoritativeAuthStreamRejectsCallbackBeforeCollectorProcessesLogout() = runTest {
        val auth = MutableStateFlow<SessionUser?>(
            SessionUser(uid = "uid-A", email = null, isAnonymous = false, sessionId = 1),
        )
        val vm = ReceiptScanViewModel(scanner, SavedStateHandle(), auth)
        assertTrue(vm.beginCameraLaunch(a, "content://camera/pre-logout"))
        // Nilai StateFlow diperbarui langsung, tanpa yield ke collector VM.
        auth.value = null
        assertFalse(vm.completeCameraLaunch(saved = true))
        assertTrue(scanner.calls.isEmpty())
        assertTrue(scanner.releases.contains("content://camera/pre-logout"))
    }

    @Test fun cameraLaunchPendingMustNotBeReplacedByAnotherUri() = runTest {
        subject.resetFor(a)
        assertTrue(subject.beginCameraLaunch(a, "content://camera/first"))
        assertFalse(subject.beginCameraLaunch(a, "content://camera/second"))
        assertTrue(scanner.releases.contains("content://camera/second"))
        assertTrue(subject.completeCameraLaunch(saved = true))
        assertEquals(listOf("content://camera/first"), scanner.calls)
    }
}
