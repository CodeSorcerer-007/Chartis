package com.chartis.core.security

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.chartis.core.common.AppError
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

private val Context.vaultDataStore by preferencesDataStore(name = "chartis_vault_prefs")

data class VaultStatus(
    val isConfigured: Boolean = false,
    val hasPin: Boolean = false,
    val hasBiometric: Boolean = false,
    val biometricAvailableOnDevice: Boolean = false,
    val biometricKeyInvalidated: Boolean = false,
    val autoLockSeconds: Int = 120,
)

/**
 * Cryptographic manager for the Chartis Private Vault.
 *
 * - Files inside the vault are encrypted with a random 256-bit DEK using AES-256-GCM
 *   with a fresh 12-byte IV per file (`CHV1` header).
 * - The DEK is never stored in plain preferences:
 *   - PIN mode wraps the DEK using PBKDF2WithHmacSHA256 (120k iterations) AND Keystore AES-GCM.
 *   - Biometric mode wraps a separate copy of the DEK using a Keystore key bound to
 *     user authentication, surfaced via [BiometricPrompt.CryptoObject].
 */
class VaultCryptoManager(private val context: Context) {

    private val keyStore: KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    private val secureRandom = SecureRandom()

    val statusFlow: Flow<VaultStatus> = context.vaultDataStore.data.map { prefs ->
        val bioAvailable = canAuthenticateBiometrics()
        VaultStatus(
            isConfigured = prefs[KEY_CONFIGURED] == true,
            hasPin = !prefs[KEY_PIN_WRAPPED_DEK].isNullOrEmpty(),
            hasBiometric = !prefs[KEY_BIO_WRAPPED_DEK].isNullOrEmpty(),
            biometricAvailableOnDevice = bioAvailable,
            biometricKeyInvalidated = prefs[KEY_BIO_INVALIDATED] == true,
            autoLockSeconds = prefs[KEY_AUTO_LOCK_SECONDS] ?: 120,
        )
    }

    fun canAuthenticateBiometrics(): Boolean {
        val manager = BiometricManager.from(context)
        return manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
            BiometricManager.BIOMETRIC_SUCCESS
    }

    suspend fun setAutoLockSeconds(seconds: Int) {
        context.vaultDataStore.edit { it[KEY_AUTO_LOCK_SECONDS] = seconds.coerceAtLeast(0) }
    }

    /**
     * Initializes or updates the Vault with a user PIN (required for strong recoverable access)
     * and optional Biometric enrollment. Returns the active DEK on success.
     */
    suspend fun configureVaultWithPin(pin: String): Result<SecretKey> = runCatching {
        require(pin.length >= 4) { "Vault PIN must be at least 4 characters." }
        val dek = generateDek()
        val salt = ByteArray(16).also(secureRandom::nextBytes)
        val kek = deriveKek(pin, salt)
        val pinWrapped = aesGcmEncryptSoftware(kek, dek.encoded)
        val keystoreMaster = getOrCreateMasterKey()
        val doubleWrapped = aesGcmEncryptKeystore(keystoreMaster, pinWrapped)

        context.vaultDataStore.edit { prefs ->
            prefs[KEY_CONFIGURED] = true
            prefs[KEY_PIN_SALT] = Base64.encodeToString(salt, Base64.NO_WRAP)
            prefs[KEY_PIN_WRAPPED_DEK] = Base64.encodeToString(doubleWrapped, Base64.NO_WRAP)
            prefs.remove(KEY_BIO_WRAPPED_DEK)
            prefs[KEY_BIO_INVALIDATED] = false
        }
        dek
    }

    suspend fun changePin(currentPin: String, newPin: String): Result<Unit> = runCatching {
        require(newPin.length >= 4) { "New PIN must be at least 4 characters." }
        val dek = unlockWithPin(currentPin).getOrThrow()
        val salt = ByteArray(16).also(secureRandom::nextBytes)
        val kek = deriveKek(newPin, salt)
        val pinWrapped = aesGcmEncryptSoftware(kek, dek.encoded)
        val doubleWrapped = aesGcmEncryptKeystore(getOrCreateMasterKey(), pinWrapped)
        context.vaultDataStore.edit { prefs ->
            prefs[KEY_PIN_SALT] = Base64.encodeToString(salt, Base64.NO_WRAP)
            prefs[KEY_PIN_WRAPPED_DEK] = Base64.encodeToString(doubleWrapped, Base64.NO_WRAP)
        }
    }

    suspend fun unlockWithPin(pin: String): Result<SecretKey> = runCatching {
        val prefs = context.vaultDataStore.data.first()
        val saltB64 = prefs[KEY_PIN_SALT] ?: throw AppError.VaultLocked("Vault PIN is not configured.")
        val wrappedB64 = prefs[KEY_PIN_WRAPPED_DEK] ?: throw AppError.VaultLocked("Vault PIN is not configured.")

        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val doubleWrapped = Base64.decode(wrappedB64, Base64.NO_WRAP)
        val keystoreMaster = getOrCreateMasterKey()
        val pinWrapped = try {
            aesGcmDecrypt(keystoreMaster, doubleWrapped)
        } catch (e: KeyPermanentlyInvalidatedException) {
            throw AppError.VaultKeyInvalidated(cause = e)
        } catch (e: Exception) {
            throw AppError.VaultKeyInvalidated("Keystore master key could not unwrap vault data.", e)
        }

        val kek = deriveKek(pin, salt)
        val dekBytes = try {
            aesGcmDecrypt(kek, pinWrapped)
        } catch (e: Exception) {
            throw AppError.InvalidPassword("Incorrect Vault PIN.")
        }
        SecretKeySpec(dekBytes, "AES")
    }

    /**
     * Prepares a Cipher for BiometricPrompt encryption (enrollment) of the currently unlocked DEK.
     */
    fun createBiometricEnrollCipher(): Result<Cipher> = runCatching {
        if (!canAuthenticateBiometrics()) {
            throw AppError.OperationFailed("ERR_BIO_UNAVAILABLE", "No strong biometrics enrolled on this device.")
        }
        createBiometricKey()
        val key = keyStore.getKey(ALIAS_BIO_KEY, null) as SecretKey
        Cipher.getInstance(AES_GCM).apply { init(Cipher.ENCRYPT_MODE, key) }
    }

    suspend fun saveBiometricWrappedDek(dek: SecretKey, authenticatedCipher: Cipher): Result<Unit> = runCatching {
        val encrypted = authenticatedCipher.doFinal(dek.encoded)
        val iv = authenticatedCipher.iv
        val blob = ByteArray(1 + iv.size + encrypted.size).apply {
            this[0] = iv.size.toByte()
            System.arraycopy(iv, 0, this, 1, iv.size)
            System.arraycopy(encrypted, 0, this, 1 + iv.size, encrypted.size)
        }
        context.vaultDataStore.edit { prefs ->
            prefs[KEY_CONFIGURED] = true
            prefs[KEY_BIO_WRAPPED_DEK] = Base64.encodeToString(blob, Base64.NO_WRAP)
            prefs[KEY_BIO_INVALIDATED] = false
        }
    }

    /**
     * Prepares a Cipher for BiometricPrompt decryption to unlock the DEK.
     * Detects KeyPermanentlyInvalidatedException if device biometrics changed.
     */
    suspend fun createBiometricUnlockCipher(): Result<Cipher> = runCatching {
        val prefs = context.vaultDataStore.data.first()
        val blobB64 = prefs[KEY_BIO_WRAPPED_DEK]
            ?: throw AppError.VaultLocked("Biometric unlock is not enabled for the vault.")
        val blob = Base64.decode(blobB64, Base64.NO_WRAP)
        val ivLen = blob[0].toInt() and 0xFF
        val iv = blob.copyOfRange(1, 1 + ivLen)
        val key = keyStore.getKey(ALIAS_BIO_KEY, null) as? SecretKey
            ?: throw AppError.VaultKeyInvalidated()
        try {
            Cipher.getInstance(AES_GCM).apply {
                init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            }
        } catch (e: KeyPermanentlyInvalidatedException) {
            context.vaultDataStore.edit {
                it[KEY_BIO_INVALIDATED] = true
                it.remove(KEY_BIO_WRAPPED_DEK)
            }
            throw AppError.VaultKeyInvalidated(cause = e)
        }
    }

    suspend fun unwrapDekWithBiometricCipher(authenticatedCipher: Cipher): Result<SecretKey> = runCatching {
        val prefs = context.vaultDataStore.data.first()
        val blobB64 = prefs[KEY_BIO_WRAPPED_DEK]
            ?: throw AppError.VaultLocked("Biometric wrapper missing.")
        val blob = Base64.decode(blobB64, Base64.NO_WRAP)
        val ivLen = blob[0].toInt() and 0xFF
        val ciphertext = blob.copyOfRange(1 + ivLen, blob.size)
        val dekBytes = authenticatedCipher.doFinal(ciphertext)
        SecretKeySpec(dekBytes, "AES")
    }

    suspend fun disableBiometricUnlock() {
        context.vaultDataStore.edit {
            it.remove(KEY_BIO_WRAPPED_DEK)
            it[KEY_BIO_INVALIDATED] = false
        }
        runCatching { keyStore.deleteEntry(ALIAS_BIO_KEY) }
    }

    suspend fun resetVaultKeysCompletely() {
        context.vaultDataStore.edit { it.clear() }
        runCatching { keyStore.deleteEntry(ALIAS_MASTER_KEY) }
        runCatching { keyStore.deleteEntry(ALIAS_BIO_KEY) }
    }

    fun encryptStream(dek: SecretKey, input: InputStream, output: OutputStream) {
        val iv = ByteArray(12).also(secureRandom::nextBytes)
        val cipher = Cipher.getInstance(AES_GCM).apply {
            init(Cipher.ENCRYPT_MODE, dek, GCMParameterSpec(128, iv))
        }
        output.write(FILE_MAGIC)
        output.write(iv)
        CipherOutputStream(output, cipher).use { cos ->
            input.copyTo(cos, bufferSize = 16 * 1024)
        }
    }

    fun encryptFile(dek: SecretKey, source: File, destEncrypted: File) {
        val tmp = File(destEncrypted.parentFile, "${destEncrypted.name}.tmp")
        source.inputStream().use { input ->
            tmp.outputStream().use { output ->
                encryptStream(dek, input, output)
            }
        }
        if (destEncrypted.exists()) destEncrypted.delete()
        if (!tmp.renameTo(destEncrypted)) {
            tmp.copyTo(destEncrypted, overwrite = true)
            tmp.delete()
        }
    }

    fun decryptFile(dek: SecretKey, sourceEncrypted: File, destPlain: File) {
        sourceEncrypted.inputStream().use { input ->
            val magic = ByteArray(4)
            if (input.read(magic) != 4 || !magic.contentEquals(FILE_MAGIC)) {
                throw AppError.CorruptFile("Encrypted vault file header is invalid.")
            }
            val iv = ByteArray(12)
            if (input.read(iv) != 12) {
                throw AppError.CorruptFile("Encrypted vault file IV is truncated.")
            }
            val cipher = Cipher.getInstance(AES_GCM).apply {
                init(Cipher.DECRYPT_MODE, dek, GCMParameterSpec(128, iv))
            }
            val tmp = File(destPlain.parentFile, "${destPlain.name}.tmp")
            CipherInputStream(input, cipher).use { cis ->
                tmp.outputStream().use { out ->
                    cis.copyTo(out, bufferSize = 16 * 1024)
                }
            }
            if (destPlain.exists()) destPlain.delete()
            if (!tmp.renameTo(destPlain)) {
                tmp.copyTo(destPlain, overwrite = true)
                tmp.delete()
            }
        }
    }

    fun isEncryptedVaultFile(file: File): Boolean {
        if (!file.exists() || file.length() < 16) return false
        return runCatching {
            file.inputStream().use { input ->
                val magic = ByteArray(4)
                input.read(magic) == 4 && magic.contentEquals(FILE_MAGIC)
            }
        }.getOrDefault(false)
    }

    private fun generateDek(): SecretKey {
        val bytes = ByteArray(32).also(secureRandom::nextBytes)
        return SecretKeySpec(bytes, "AES")
    }

    private fun deriveKek(pin: String, salt: ByteArray): SecretKey {
        val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }

    private fun aesGcmEncryptSoftware(key: SecretKey, plaintext: ByteArray): ByteArray {
        val iv = ByteArray(12).also(secureRandom::nextBytes)
        val cipher = Cipher.getInstance(AES_GCM).apply {
            init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        }
        val cipherText = cipher.doFinal(plaintext)
        return ByteArray(iv.size + cipherText.size).apply {
            System.arraycopy(iv, 0, this, 0, iv.size)
            System.arraycopy(cipherText, 0, this, iv.size, cipherText.size)
        }
    }

    private fun aesGcmEncryptKeystore(key: SecretKey, plaintext: ByteArray): ByteArray {
        // Android Keystore enforces randomized encryption and rejects caller-supplied IVs.
        val cipher = Cipher.getInstance(AES_GCM).apply {
            init(Cipher.ENCRYPT_MODE, key)
        }
        val iv = cipher.iv
        require(iv.size == 12) { "Unexpected Keystore GCM IV length: ${iv.size}" }
        val cipherText = cipher.doFinal(plaintext)
        return ByteArray(iv.size + cipherText.size).apply {
            System.arraycopy(iv, 0, this, 0, iv.size)
            System.arraycopy(cipherText, 0, this, iv.size, cipherText.size)
        }
    }

    private fun aesGcmDecrypt(key: SecretKey, payload: ByteArray): ByteArray {
        require(payload.size > 12) { "Encrypted payload too short." }
        val iv = payload.copyOfRange(0, 12)
        val cipherText = payload.copyOfRange(12, payload.size)
        val cipher = Cipher.getInstance(AES_GCM).apply {
            init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        }
        return cipher.doFinal(cipherText)
    }

    private fun getOrCreateMasterKey(): SecretKey {
        keyStore.getKey(ALIAS_MASTER_KEY, null)?.let { return it as SecretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            ALIAS_MASTER_KEY,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun createBiometricKey() {
        runCatching { keyStore.deleteEntry(ALIAS_BIO_KEY) }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val builder = KeyGenParameterSpec.Builder(
            ALIAS_BIO_KEY,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
        }
        generator.init(builder.build())
        generator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val ALIAS_MASTER_KEY = "chartis_vault_master_key"
        private const val ALIAS_BIO_KEY = "chartis_vault_bio_key"
        private const val AES_GCM = "AES/GCM/NoPadding"
        private const val PBKDF2_ITERATIONS = 120_000
        private val FILE_MAGIC = "CHV1".toByteArray(Charsets.US_ASCII)

        private val KEY_CONFIGURED = booleanPreferencesKey("vault_configured")
        private val KEY_PIN_SALT = stringPreferencesKey("vault_pin_salt")
        private val KEY_PIN_WRAPPED_DEK = stringPreferencesKey("vault_pin_wrapped_dek")
        private val KEY_BIO_WRAPPED_DEK = stringPreferencesKey("vault_bio_wrapped_dek")
        private val KEY_BIO_INVALIDATED = booleanPreferencesKey("vault_bio_invalidated")
        private val KEY_AUTO_LOCK_SECONDS = intPreferencesKey("vault_auto_lock_seconds")
    }
}
