package com.example.moneytracker.data.local

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Kunci AES-256 di Android Keystore untuk salinan transfer tamu (Tahap 8).
 *
 * - Kunci dibuat sekali dengan alias [GUEST_TRANSFER_ALIAS] dan tidak bisa
 *   diekspor dari perangkat.
 * - [existingKey] TIDAK membuat kunci: `null` berarti kunci memang tidak ada
 *   (mis. data aplikasi dihapus), sehingga file lama dinyatakan tidak bisa
 *   dipulihkan — bukan didekripsi dengan kunci baru yang pasti salah.
 * - Gangguan membuka Keystore -> [SnapshotCipherException.KeystoreUnavailable]
 *   (sementara; file tidak dihapus).
 */
object AndroidKeystoreKeys : SnapshotKeyProvider {

    private const val PROVIDER = "AndroidKeyStore"

    const val GUEST_TRANSFER_ALIAS = "moneytracker_guest_transfer_v1"

    override fun existingKey(): SecretKey? = withKeyStore { keyStore ->
        if (!keyStore.containsAlias(GUEST_TRANSFER_ALIAS)) {
            null
        } else {
            keyStore.getKey(GUEST_TRANSFER_ALIAS, null) as? SecretKey
                ?: throw SnapshotCipherException.KeyLost() // alias ada tetapi bukan kunci AES yang bisa dipakai
        }
    }

    override fun getOrCreateKey(): SecretKey = existingKey() ?: withKeyStore {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(
                GUEST_TRANSFER_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        generator.generateKey()
    }

    private inline fun <T> withKeyStore(block: (KeyStore) -> T): T = try {
        block(KeyStore.getInstance(PROVIDER).apply { load(null) })
    } catch (e: SnapshotCipherException) {
        throw e
    } catch (e: GeneralSecurityException) {
        if (e.hasPermanentKeyFailure()) throw SnapshotCipherException.KeyLost(e)
        throw SnapshotCipherException.KeystoreUnavailable(e)
    } catch (e: ProviderException) {
        if (e.hasPermanentKeyFailure()) throw SnapshotCipherException.KeyLost(e)
        throw SnapshotCipherException.KeystoreUnavailable(e)
    } catch (e: java.io.IOException) {
        throw SnapshotCipherException.KeystoreUnavailable(e)
    }
}
