package com.chartis.core.security

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import javax.crypto.SecretKey

/**
 * Holds the unlocked Vault DEK purely in volatile memory and enforces inactivity auto-lock
 * plus immediate cleanup of temporary decrypted vault previews.
 */
class VaultSessionManager(
    private val vaultPreviewTempDir: File,
) {
    @Volatile
    private var activeDek: SecretKey? = null

    @Volatile
    private var lastTouchedAtMillis: Long = 0L

    private val _isUnlocked = MutableStateFlow(false)
    val isUnlocked: StateFlow<Boolean> = _isUnlocked.asStateFlow()

    fun unlock(dek: SecretKey) {
        activeDek = dek
        lastTouchedAtMillis = System.currentTimeMillis()
        _isUnlocked.value = true
    }

    fun touch() {
        if (activeDek != null) {
            lastTouchedAtMillis = System.currentTimeMillis()
        }
    }

    fun getDekOrNull(autoLockSeconds: Int): SecretKey? {
        val current = activeDek ?: return null
        if (autoLockSeconds > 0) {
            val elapsedSec = (System.currentTimeMillis() - lastTouchedAtMillis) / 1000L
            if (elapsedSec > autoLockSeconds) {
                lock()
                return null
            }
        }
        lastTouchedAtMillis = System.currentTimeMillis()
        return current
    }

    fun lock() {
        activeDek = null
        lastTouchedAtMillis = 0L
        _isUnlocked.value = false
        clearTempVaultFiles()
    }

    fun clearTempVaultFiles() {
        if (vaultPreviewTempDir.exists()) {
            vaultPreviewTempDir.listFiles()?.forEach { it.deleteRecursively() }
        }
    }
}
