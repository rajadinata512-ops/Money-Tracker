package com.example.moneytracker.data.remote

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Memastikan nama koleksi & field sama persis dengan aplikasi Flutter lama
 * (`firestore_service.dart` dan `transaction_model.dart`). Jika salah satu
 * nama berubah, data lama tidak akan terbaca — test ini mencegahnya.
 */
class FirestorePathsTest {

    @Test
    fun transactionsPath_matchesFlutterStructure() {
        assertEquals("users/abc123/transactions", FirestorePaths.transactionsPath("abc123"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun transactionsPath_rejectsBlankUid() {
        FirestorePaths.transactionsPath("  ")
    }

    @Test
    fun fieldNames_matchFlutterTransactionModel() {
        assertEquals(listOf("title", "amount", "date", "type", "category"), FirestorePaths.TRANSACTION_FIELDS)
        assertEquals("income", FirestorePaths.TYPE_INCOME)
        assertEquals("expense", FirestorePaths.TYPE_EXPENSE)
        assertEquals("Lainnya", FirestorePaths.DEFAULT_CATEGORY)
    }
}
