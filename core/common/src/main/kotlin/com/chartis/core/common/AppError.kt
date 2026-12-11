package com.chartis.core.common

/**
 * Typed domain errors ensuring honest, actionable error reporting without leaking
 * sensitive document contents or filenames into diagnostic logs.
 */
sealed class AppError(
    val code: String,
    val userMessage: String,
    cause: Throwable? = null,
) : Exception(userMessage, cause) {

    class PermissionDenied(val permission: String, message: String) :
        AppError("ERR_PERMISSION", message)

    class CameraFailure(message: String, cause: Throwable? = null) :
        AppError("ERR_CAMERA", message, cause)

    class UnsupportedFormat(val formatName: String, message: String) :
        AppError("ERR_UNSUPPORTED_FORMAT", message)

    class PasswordRequired(message: String = "This PDF is password-protected.") :
        AppError("ERR_PASSWORD_REQUIRED", message)

    class InvalidPassword(message: String = "Incorrect password. Unable to decrypt file.") :
        AppError("ERR_INVALID_PASSWORD", message)

    class CorruptFile(message: String, cause: Throwable? = null) :
        AppError("ERR_CORRUPT_FILE", message, cause)

    class StorageUnavailable(message: String, cause: Throwable? = null) :
        AppError("ERR_STORAGE", message, cause)

    class OcrFailure(message: String, cause: Throwable? = null) :
        AppError("ERR_OCR", message, cause)

    class VaultLocked(message: String = "Vault is locked. Authenticate to access protected documents.") :
        AppError("ERR_VAULT_LOCKED", message)

    class VaultKeyInvalidated(
        message: String = "Device security or biometrics changed. Unlock with your Vault PIN or reset vault keys.",
        cause: Throwable? = null,
    ) : AppError("ERR_VAULT_KEY_INVALIDATED", message, cause)

    class BackupVerificationFailed(message: String, cause: Throwable? = null) :
        AppError("ERR_BACKUP_VERIFY", message, cause)

    class OperationFailed(code: String, message: String, cause: Throwable? = null) :
        AppError(code, message, cause)
}

fun Throwable.toUserMessage(): String = when (this) {
    is AppError -> userMessage
    is SecurityException -> "Permission or security check failed."
    else -> message?.takeIf { it.isNotBlank() } ?: "An unexpected error occurred."
}
