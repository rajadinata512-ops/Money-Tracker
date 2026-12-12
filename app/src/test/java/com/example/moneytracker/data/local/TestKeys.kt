package com.example.moneytracker.data.local

import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Pengganti Android Keystore di JVM (unit test): kunci AES-256 perangkat
 * lunak, dengan saklar untuk mensimulasikan Keystore yang sedang bermasalah
 * ([keystoreDown]) dan kunci yang hilang ([key] = `null`).
 */
class TestKeys : SnapshotKeyProvider {
    var key: SecretKey? = null
    var keystoreDown = false

    override fun existingKey(): SecretKey? {
        if (keystoreDown) throw SnapshotCipherException.KeystoreUnavailable()
        return key
    }

    override fun getOrCreateKey(): SecretKey = existingKey() ?: newKey().also { key = it }

    companion object {
        fun newKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    }
}

/**
 * Pembungkus penyimpanan dengan kegagalan buatan pada [clear] (penghapusan
 * gagal walau file terbaca). Dipakai untuk menguji discard / pembersihan.
 */
class FlakyClearStore(private val inner: PendingTransferStore) : PendingTransferStore {
    var failClear = false

    override suspend fun save(record: com.example.moneytracker.domain.PendingGuestTransfer) = inner.save(record)

    override suspend fun load() = inner.load()

    override suspend fun clear(): Boolean = if (failClear) false else inner.clear()
}
