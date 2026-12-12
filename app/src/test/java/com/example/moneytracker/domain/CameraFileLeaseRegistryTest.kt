package com.example.moneytracker.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class CameraFileLeaseRegistryTest {
    private val name = CameraTempFile.newFileName()

    @Test fun failureToDeleteDoesNotKeepFinishedFileActiveForever() {
        val leases = CameraFileLeaseRegistry()
        leases.acquire(name)
        assertFalse(leases.finish(name) { false })
        assertFalse(leases.isActive(name))
        assertTrue(leases.finish(name) { true })
    }

    @Test fun ioFailureStillReleasesLeaseForLaterCleanup() {
        val leases = CameraFileLeaseRegistry()
        leases.acquire(name)
        assertFalse(leases.finish(name) { throw IOException("simulated") })
        assertFalse(leases.isActive(name))
        var retried = false
        assertTrue(leases.finish(name) { retried = true; true })
        assertTrue(retried)
    }

    @Test fun illegalStateFailureStillReleasesLease() {
        val leases = CameraFileLeaseRegistry()
        leases.acquire(name)
        assertFalse(leases.finish(name) { throw IllegalStateException("simulated") })
        assertFalse(leases.isActive(name))
    }

    @Test fun activeCaptureIsProtectedUntilItsOwnRelease() {
        val leases = CameraFileLeaseRegistry()
        leases.acquire(name)
        assertTrue(leases.isActive(name))
        assertTrue(leases.finish(name) { true })
        assertFalse(leases.isActive(name))
    }

    @Test(expected = IllegalArgumentException::class)
    fun nonManagedNameCannotBecomeActive() {
        CameraFileLeaseRegistry().acquire("../other.jpg")
    }
}
