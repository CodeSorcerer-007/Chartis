package com.chartis.core.storage

import android.content.Context
import android.net.Uri
import com.chartis.core.common.AppError
import com.chartis.core.common.FormatUtils
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class BackupDocumentRecord(
    val id: String,
    val title: String,
    val originalFilename: String,
    val format: String,
    val mimeType: String,
    val folderId: String? = null,
    val docType: String = "GENERAL",
    val ocrText: String = "",
    val notes: String = "",
    val isFavorite: Boolean = false,
    val isArchived: Boolean = false,
    val isInVault: Boolean = false,
    val createdAt: Long,
    val modifiedAt: Long,
    val archiveEntryPath: String,
    val sha256: String,
    val sizeBytes: Long,
    val tagIds: List<String> = emptyList(),
    val collectionIds: List<String> = emptyList(),
)

@Serializable
data class BackupFolderRecord(
    val id: String,
    val name: String,
    val parentId: String? = null,
    val colorHex: Long = 0xFF3F51B5L,
    val isPinned: Boolean = false,
    val createdAt: Long,
)

@Serializable
data class BackupTagRecord(
    val id: String,
    val name: String,
    val colorHex: Long = 0xFF546E7AL,
)

@Serializable
data class BackupCollectionRecord(
    val id: String,
    val name: String,
    val description: String = "",
    val createdAt: Long,
)

@Serializable
data class BackupManifest(
    val schemaVersion: Int = 1,
    val createdAt: Long,
    val appVersion: String = "1.0.0",
    val encrypted: Boolean = false,
    val folders: List<BackupFolderRecord> = emptyList(),
    val tags: List<BackupTagRecord> = emptyList(),
    val collections: List<BackupCollectionRecord> = emptyList(),
    val documents: List<BackupDocumentRecord> = emptyList(),
)

data class BackupVerificationResult(
    val documentCount: Int,
    val verifiedChecksums: Int,
    val totalBytes: Long,
    val isEncrypted: Boolean,
)

data class RestorePreview(
    val manifest: BackupManifest,
    val conflictingTitles: List<String>,
    val isEncrypted: Boolean,
)

enum class RestoreConflictPolicy {
    SKIP,
    RENAME,
    REPLACE,
}

/**
 * Explicit, user-initiated backup & restore manager producing `.chartisbackup` archives
 * with per-file SHA-256 checksums, optional AES-256-GCM passphrase encryption, and
 * strict post-write verification before reporting success.
 */
class BackupManager(
    private val context: Context,
    private val fileRepository: FileRepository,
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    fun exportAndVerifyBackup(
        destUri: Uri,
        manifest: BackupManifest,
        sourceFilesByDocId: Map<String, File>,
        passphrase: String?,
        tempDir: File,
    ): Result<BackupVerificationResult> = runCatching {
        tempDir.mkdirs()
        val rawZip = File.createTempFile("chartis_bk_", ".zip", tempDir)
        val finalPayload = File.createTempFile("chartis_bk_out_", ".bin", tempDir)
        try {
            // 1. Write ZIP archive containing manifest.json and all referenced document files
            ZipOutputStream(rawZip.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry(MANIFEST_ENTRY))
                zos.write(json.encodeToString(BackupManifest.serializer(), manifest).toByteArray(Charsets.UTF_8))
                zos.closeEntry()

                for (doc in manifest.documents) {
                    val file = sourceFilesByDocId[doc.id]
                        ?: throw AppError.StorageUnavailable("Document file missing for ${doc.title}.")
                    zos.putNextEntry(ZipEntry(doc.archiveEntryPath))
                    file.inputStream().use { input -> input.copyTo(zos, 16 * 1024) }
                    zos.closeEntry()
                }
            }

            // 2. Optionally encrypt the complete archive before writing to SAF
            if (!passphrase.isNullOrBlank()) {
                encryptBackupZip(rawZip, finalPayload, passphrase)
            } else {
                rawZip.copyTo(finalPayload, overwrite = true)
            }

            // 3. Stream to destination SAF URI
            context.contentResolver.openOutputStream(destUri)?.use { out ->
                finalPayload.inputStream().use { input -> input.copyTo(out, 16 * 1024) }
            } ?: throw AppError.StorageUnavailable("Unable to write to the selected backup destination.")

            // 4. Verify integrity by re-reading the written SAF URI and checking every SHA-256
            val verifyResult = verifyBackupUri(destUri, passphrase, tempDir).getOrThrow()
            if (verifyResult.documentCount != manifest.documents.size) {
                throw AppError.BackupVerificationFailed("Backup document count mismatch after write.")
            }
            verifyResult
        } finally {
            rawZip.delete()
            finalPayload.delete()
        }
    }

    fun verifyBackupUri(
        uri: Uri,
        passphrase: String?,
        tempDir: File,
    ): Result<BackupVerificationResult> = runCatching {
        val (manifest, zipFile, isEnc) = openBackupZip(uri, passphrase, tempDir)
        try {
            var verified = 0
            ZipFile(zipFile).use { zf ->
                for (doc in manifest.documents) {
                    val entry = zf.getEntry(doc.archiveEntryPath)
                        ?: throw AppError.BackupVerificationFailed("Backup missing entry: ${doc.archiveEntryPath}")
                    val actualSha = zf.getInputStream(entry).use { FormatUtils.sha256Hex(it) }
                    if (actualSha != doc.sha256) {
                        throw AppError.BackupVerificationFailed("Checksum mismatch for '${doc.title}'.")
                    }
                    verified++
                }
            }
            BackupVerificationResult(
                documentCount = manifest.documents.size,
                verifiedChecksums = verified,
                totalBytes = zipFile.length(),
                isEncrypted = isEnc,
            )
        } finally {
            zipFile.delete()
        }
    }

    fun previewBackup(
        uri: Uri,
        passphrase: String?,
        existingTitles: Set<String>,
        tempDir: File,
    ): Result<RestorePreview> = runCatching {
        val (manifest, zipFile, isEnc) = openBackupZip(uri, passphrase, tempDir)
        zipFile.delete()
        val lowerExisting = existingTitles.map { it.lowercase() }.toSet()
        val conflicts = manifest.documents.map { it.title }.filter { it.lowercase() in lowerExisting }
        RestorePreview(manifest = manifest, conflictingTitles = conflicts, isEncrypted = isEnc)
    }

    fun isBackupEncrypted(uri: Uri): Boolean = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val magic = ByteArray(4)
            input.read(magic) == 4 && magic.contentEquals(BACKUP_ENC_MAGIC)
        } ?: false
    }.getOrDefault(false)

    fun openBackupZip(
        uri: Uri,
        passphrase: String?,
        tempDir: File,
    ): Triple<BackupManifest, File, Boolean> {
        tempDir.mkdirs()
        val stagedInput = File.createTempFile("chartis_restore_in_", ".bin", tempDir)
        val decryptedZip = File.createTempFile("chartis_restore_zip_", ".zip", tempDir)
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                fileRepository.copyInputToFile(input, stagedInput)
            } ?: throw AppError.StorageUnavailable("Cannot read backup file.")

            val header = ByteArray(4)
            val isEnc = stagedInput.inputStream().use {
                it.read(header) == 4 && header.contentEquals(BACKUP_ENC_MAGIC)
            }

            if (isEnc) {
                if (passphrase.isNullOrBlank()) {
                    throw AppError.PasswordRequired("This backup is encrypted. Enter the backup passphrase.")
                }
                decryptBackupZip(stagedInput, decryptedZip, passphrase)
            } else {
                stagedInput.copyTo(decryptedZip, overwrite = true)
            }

            val manifestBytes = ZipInputStream(decryptedZip.inputStream()).use { zis ->
                var entry = zis.nextEntry
                var found: ByteArray? = null
                while (entry != null) {
                    if (entry.name == MANIFEST_ENTRY) {
                        found = zis.readBytes()
                        break
                    }
                    entry = zis.nextEntry
                }
                found
            } ?: throw AppError.BackupVerificationFailed("Backup archive is missing manifest.json.")

            val manifest = json.decodeFromString(
                BackupManifest.serializer(),
                String(manifestBytes, Charsets.UTF_8),
            )
            return Triple(manifest, decryptedZip, isEnc)
        } catch (t: Throwable) {
            decryptedZip.delete()
            throw t
        } finally {
            stagedInput.delete()
        }
    }

    private fun encryptBackupZip(sourceZip: File, destEncrypted: File, passphrase: String) {
        val random = SecureRandom()
        val salt = ByteArray(16).also(random::nextBytes)
        val iv = ByteArray(12).also(random::nextBytes)
        val key = deriveBackupKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        }
        destEncrypted.outputStream().use { out ->
            out.write(BACKUP_ENC_MAGIC)
            out.write(salt)
            out.write(iv)
            CipherOutputStream(out, cipher).use { cos ->
                sourceZip.inputStream().use { it.copyTo(cos, 16 * 1024) }
            }
        }
    }

    private fun decryptBackupZip(sourceEncrypted: File, destZip: File, passphrase: String) {
        try {
            sourceEncrypted.inputStream().use { input ->
                val magic = ByteArray(4)
                val salt = ByteArray(16)
                val iv = ByteArray(12)
                if (input.read(magic) != 4 || !magic.contentEquals(BACKUP_ENC_MAGIC) ||
                    input.read(salt) != 16 || input.read(iv) != 12
                ) {
                    throw AppError.CorruptFile("Encrypted backup header is malformed.")
                }
                val key = deriveBackupKey(passphrase, salt)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                    init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
                }
                CipherInputStream(input, cipher).use { cis ->
                    destZip.outputStream().use { out ->
                        cis.copyTo(out, 16 * 1024)
                    }
                }
            }
        } catch (e: AppError) {
            throw e
        } catch (e: Exception) {
            throw AppError.InvalidPassword("Incorrect backup passphrase or corrupted archive.")
        }
    }

    private fun deriveBackupKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, 120_000, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }

    companion object {
        const val MANIFEST_ENTRY = "manifest.json"
        private val BACKUP_ENC_MAGIC = "CHB1".toByteArray(Charsets.US_ASCII)
    }
}
