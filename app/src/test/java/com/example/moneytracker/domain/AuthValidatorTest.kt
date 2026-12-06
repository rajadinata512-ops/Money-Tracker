package com.example.moneytracker.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Memastikan validasi form sama dengan Flutter (`login_screen_custom.dart`).
 */
class AuthValidatorTest {

    @Test
    fun validEmails_pass() {
        assertNull(AuthValidator.validateEmail("nama@email.com"))
        assertNull(AuthValidator.validateEmail("pengguna.baru@mail.kampus.ac.id"))
        // Spasi di awal/akhir diabaikan (Flutter: value.trim()).
        assertNull(AuthValidator.validateEmail("  nama@email.com  "))
    }

    @Test
    fun emptyEmail_isRequired() {
        assertEquals(AuthValidator.MSG_EMAIL_REQUIRED, AuthValidator.validateEmail(""))
        assertEquals(AuthValidator.MSG_EMAIL_REQUIRED, AuthValidator.validateEmail("   "))
    }

    @Test
    fun invalidEmails_areRejected() {
        // Tanpa TLD: bug lama Flutter yang sudah diperbaiki di regex.
        assertEquals(AuthValidator.MSG_EMAIL_INVALID, AuthValidator.validateEmail("user@localhost"))
        assertEquals(AuthValidator.MSG_EMAIL_INVALID, AuthValidator.validateEmail("tanpa-at.com"))
        assertEquals(AuthValidator.MSG_EMAIL_INVALID, AuthValidator.validateEmail("nama@email.c"))
        assertEquals(AuthValidator.MSG_EMAIL_INVALID, AuthValidator.validateEmail("nama@@email.com"))
        assertEquals(AuthValidator.MSG_EMAIL_INVALID, AuthValidator.validateEmail("na ma@email.com"))
    }

    @Test
    fun password_minimumSixCharacters() {
        assertEquals(AuthValidator.MSG_PASSWORD_REQUIRED, AuthValidator.validatePassword(""))
        // 5 karakter = kurang 1 dari batas 6.
        assertEquals(AuthValidator.MSG_PASSWORD_TOO_SHORT, AuthValidator.validatePassword("12345"))
        // Tepat 6 karakter = batas minimal, lolos.
        assertNull(AuthValidator.validatePassword("123456"))
    }

    @Test
    fun password_isNotTrimmed() {
        // 6 spasi tetap 6 karakter; password tidak dipotong seperti email.
        assertNull(AuthValidator.validatePassword("      "))
    }
}
