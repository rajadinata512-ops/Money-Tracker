package com.example.moneytracker.domain

import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Penanda file yang masih dipakai kamera/pemindaian pada proses ini.
 * `finish` melepas penanda MESKIPUN penghapusan gagal: stale cleanup
 * berkesempatan menghapus berkas yang sudah selesai pada percobaan berikutnya.
 */
class CameraFileLeaseRegistry {
    private val active = ConcurrentHashMap.newKeySet<String>()

    fun acquire(fileName: String) {
        require(CameraTempFile.isManagedFileName(fileName))
        active.add(fileName)
    }

    fun isActive(fileName: String): Boolean = fileName in active

    /** False = masih tertinggal; pemanggil boleh mengulang cleanup kelak. */
    fun finish(fileName: String, delete: () -> Boolean): Boolean {
        return try {
            delete()
        } catch (_: IOException) {
            false
        } catch (_: IllegalStateException) {
            false
        } catch (_: SecurityException) {
            false
        } finally {
            active.remove(fileName)
        }
    }
}
