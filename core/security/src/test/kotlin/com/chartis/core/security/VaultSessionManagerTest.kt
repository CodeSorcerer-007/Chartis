package com.chartis.core.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.crypto.spec.SecretKeySpec

class VaultSessionManagerTest {

    @Test
    fun lock_clearsDekAndTempPreviewFiles() {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "chartis_vault_test_${System.nanoTime()}")
        tempDir.mkdirs()
        val leaked = File(tempDir, "preview.pdf").apply { writeText("secret") }

        val session = VaultSessionManager(tempDir)
        val dek = SecretKeySpec(ByteArray(32) { 1 }, "AES")
        session.unlock(dek)
        assertTrue(session.isUnlocked.value)
        assertNotNull(session.getDekOrNull(autoLockSeconds = 60))

        session.lock()
        assertFalse(session.isUnlocked.value)
        assertNull(session.getDekOrNull(autoLockSeconds = 60))
        assertFalse(leaked.exists())
        tempDir.deleteRecursively()
    }
}
