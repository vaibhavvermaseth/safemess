package com.safemess.app.security

import com.safemess.app.crypto.AppLockHelper
import com.safemess.app.crypto.OnDeviceTranslator
import com.safemess.app.ui.SafeMessViewModel
import com.safemess.app.ui.components.formatLocalDateTime
import com.safemess.app.ui.components.formatShortTimestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class SecurityChecksTest {

    @Test
    fun `handle normalization strips leading at-sign and lowercases`() {
        assertEquals("divyansh.labs_1", SafeMessViewModel.normalizeHandle("  @Divyansh.Labs_1 "))
        assertEquals("alice_99", SafeMessViewModel.normalizeHandle("@@Alice_99"))
    }

    @Test
    fun `handle validator matches instagram rules and rejects unsafe inputs`() {
        assertTrue(SafeMessViewModel.isValidHandle("alice_99"))
        assertTrue(SafeMessViewModel.isValidHandle("divyansh.labs"))
        assertTrue(SafeMessViewModel.isValidHandle("a1b"))

        assertFalse(SafeMessViewModel.isValidHandle("ab")) // too short
        assertFalse(SafeMessViewModel.isValidHandle(".leading"))
        assertFalse(SafeMessViewModel.isValidHandle("trailing."))
        assertFalse(SafeMessViewModel.isValidHandle("bad..dots"))
        assertFalse(SafeMessViewModel.isValidHandle("bad char"))
        assertFalse(SafeMessViewModel.isValidHandle("a".repeat(31)))
    }

    @Test
    fun `normalizeHandle removes whitespace and special prefix edge cases`() {
        assertEquals("john.doe_1", SafeMessViewModel.normalizeHandle("  @@@John.Doe_1  "))
        assertEquals("", SafeMessViewModel.normalizeHandle("   "))
        assertTrue(SafeMessViewModel.isValidHandle("a".repeat(30)))
        assertFalse(SafeMessViewModel.isValidHandle("admin.user-bad"))
    }

    @Test
    fun `app lock salted pin hashing and constant time verification`() {
        val salt1 = AppLockHelper.generateSalt()
        val salt2 = AppLockHelper.generateSalt()
        assertEquals(32, salt1.length)
        assertNotEquals(salt1, salt2)

        val hash1 = AppLockHelper.hashPin("258096", salt1)
        val hash2 = AppLockHelper.hashPin("258096", salt2)
        assertEquals(64, hash1.length)
        assertNotEquals(hash1, hash2)

        assertTrue(AppLockHelper.verifyPin("258096", salt1, hash1))
        assertFalse(AppLockHelper.verifyPin("258095", salt1, hash1))
        assertFalse(AppLockHelper.verifyPin("", salt1, hash1))
        assertFalse(AppLockHelper.verifyPin("258096", "", hash1))
    }

    @Test
    fun `utc timestamps convert to user local timezone such as IST`() {
        val prev = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"))
            assertEquals("10:57", formatShortTimestamp("2026-12-10 05:27:00"))
            assertEquals("2026-12-10 10:57:00", formatLocalDateTime("2026-12-10 05:27:00"))
            assertEquals("05:29", formatShortTimestamp("2026-12-09T23:59:00Z"))
        } finally {
            TimeZone.setDefault(prev)
        }
    }

    @Test
    fun `on device translator script detection identifies hindi and latin scripts`() {
        assertEquals("hi", OnDeviceTranslator.detectScriptLanguage("नमस्ते दोस्त", "en"))
        assertEquals("en", OnDeviceTranslator.detectScriptLanguage("Hello friend", "hi"))
    }
}
