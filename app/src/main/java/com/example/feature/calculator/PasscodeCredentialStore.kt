package com.example.feature.calculator

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.core.auth.findActivity
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Arrays
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

enum class PasscodeVerificationResult {
    NO_PASSCODE_SET,
    MATCHED,
    MISMATCH,
    THROTTLED
}

data class StoredPasscodeRecord(
    val salt: ByteArray,
    val hash: ByteArray,
    val iterations: Int,
    val failedAttempts: Int = 0,
    val lockoutUntilEpochMs: Long = 0L
) {
    fun wipe() {
        Arrays.fill(salt, 0.toByte())
        Arrays.fill(hash, 0.toByte())
    }
}

interface PasscodeStore {
    fun hasPasscode(): Boolean
    fun savePasscode(passcode: CharArray): Result<Unit>
    fun verifyPasscode(passcode: CharArray, nowEpochMs: Long = System.currentTimeMillis()): PasscodeVerificationResult
    fun clearPasscode()
    fun remainingCooldownMs(nowEpochMs: Long = System.currentTimeMillis()): Long
    fun isHapticsEnabled(): Boolean
    fun setHapticsEnabled(enabled: Boolean)
}

object PasscodeCrypto {
    const val MIN_LENGTH = 4
    const val MAX_LENGTH = 12
    const val PBKDF2_ITERATIONS = 120_000
    private const val SALT_BYTES = 16
    private const val HASH_BITS = 256
    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"

    private val secureRandom = SecureRandom()

    fun validatePasscode(passcode: CharArray, confirmation: CharArray? = null): String? {
        if (passcode.isEmpty()) return "Enter a numeric code."
        if (passcode.any { it !in '0'..'9' }) return "Digits only (0–9)."
        if (passcode.size < MIN_LENGTH) return "Use at least $MIN_LENGTH digits."
        if (passcode.size > MAX_LENGTH) return "Use no more than $MAX_LENGTH digits."
        if (confirmation != null && !constantTimeEquals(passcode, confirmation)) {
            return "Codes do not match."
        }
        return null
    }

    fun generateSalt(): ByteArray {
        val salt = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(salt)
        return salt
    }

    fun deriveHash(passcode: CharArray, salt: ByteArray, iterations: Int = PBKDF2_ITERATIONS): ByteArray {
        val spec = PBEKeySpec(passcode, salt, iterations, HASH_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM)
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun verifyHash(passcode: CharArray, record: StoredPasscodeRecord): Boolean {
        val candidate = deriveHash(passcode, record.salt, record.iterations)
        return try {
            MessageDigest.isEqual(candidate, record.hash)
        } finally {
            Arrays.fill(candidate, 0.toByte())
        }
    }

    fun cooldownDurationMs(failedAttempts: Int): Long = when {
        failedAttempts < 5 -> 0L
        failedAttempts < 8 -> 30_000L
        failedAttempts < 10 -> 120_000L
        else -> 300_000L
    }

    fun constantTimeEquals(a: CharArray, b: CharArray): Boolean {
        val maxLen = maxOf(a.size, b.size)
        var diff = a.size xor b.size
        for (i in 0 until maxLen) {
            val ca = if (i < a.size) a[i].code else 0
            val cb = if (i < b.size) b[i].code else 0
            diff = diff or (ca xor cb)
        }
        return diff == 0
    }

    fun wipe(chars: CharArray?) {
        if (chars != null) Arrays.fill(chars, '\u0000')
    }

    fun wipe(bytes: ByteArray?) {
        if (bytes != null) Arrays.fill(bytes, 0.toByte())
    }
}

/**
 * Stores only a salted PBKDF2 hash and silent throttling metadata encrypted with a
 * hardware-backed Android Keystore AES-256-GCM key inside the app's no-backup directory.
 * Never logs or persists raw passcodes.
 */
class AndroidKeystorePasscodeStore(context: Context) : PasscodeStore {
    private val appContext = context.applicationContext
    private val uiPrefs = appContext.getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE)
    private val storageFile: File = File(appContext.noBackupFilesDir ?: appContext.filesDir, CREDENTIAL_FILE_NAME)

    private val lock = Any()
    private var cachedSecretKey: SecretKey? = null
    private var cachedHasPasscode: Boolean? = null

    override fun hasPasscode(): Boolean = synchronized(lock) {
        if (!storageFile.exists()) {
            cachedHasPasscode = false
            return false
        }
        cachedHasPasscode?.let { return it }
        val exists = loadRecord() != null
        cachedHasPasscode = exists
        exists
    }

    override fun savePasscode(passcode: CharArray): Result<Unit> = synchronized(lock) {
        val validationError = PasscodeCrypto.validatePasscode(passcode)
        if (validationError != null) {
            return Result.failure(IllegalArgumentException(validationError))
        }
        var salt: ByteArray? = null
        var hash: ByteArray? = null
        return try {
            salt = PasscodeCrypto.generateSalt()
            hash = PasscodeCrypto.deriveHash(passcode, salt, PasscodeCrypto.PBKDF2_ITERATIONS)
            val record = StoredPasscodeRecord(
                salt = salt,
                hash = hash,
                iterations = PasscodeCrypto.PBKDF2_ITERATIONS,
                failedAttempts = 0,
                lockoutUntilEpochMs = 0L
            )
            persistRecord(record)
            cachedHasPasscode = true
            Result.success(Unit)
        } catch (_: Exception) {
            Result.failure(IllegalStateException("Could not save code securely on this device."))
        } finally {
            PasscodeCrypto.wipe(salt)
            PasscodeCrypto.wipe(hash)
        }
    }

    override fun verifyPasscode(passcode: CharArray, nowEpochMs: Long): PasscodeVerificationResult =
        synchronized(lock) {
            val record = loadRecord() ?: return PasscodeVerificationResult.NO_PASSCODE_SET
            try {
                if (nowEpochMs < record.lockoutUntilEpochMs) {
                    return PasscodeVerificationResult.THROTTLED
                }
                val matched = PasscodeCrypto.verifyHash(passcode, record)
                if (matched) {
                    if (record.failedAttempts > 0 || record.lockoutUntilEpochMs > 0L) {
                        persistRecord(record.copy(failedAttempts = 0, lockoutUntilEpochMs = 0L))
                    }
                    PasscodeVerificationResult.MATCHED
                } else {
                    val attempts = record.failedAttempts + 1
                    val cooldownMs = PasscodeCrypto.cooldownDurationMs(attempts)
                    val lockoutUntil = if (cooldownMs > 0L) nowEpochMs + cooldownMs else 0L
                    persistRecord(
                        record.copy(
                            failedAttempts = attempts,
                            lockoutUntilEpochMs = lockoutUntil
                        )
                    )
                    PasscodeVerificationResult.MISMATCH
                }
            } catch (_: Exception) {
                PasscodeVerificationResult.MISMATCH
            } finally {
                record.wipe()
            }
        }

    override fun clearPasscode() = synchronized(lock) {
        if (storageFile.exists()) {
            storageFile.delete()
        }
        cachedHasPasscode = false
    }

    override fun remainingCooldownMs(nowEpochMs: Long): Long = synchronized(lock) {
        val record = loadRecord() ?: return 0L
        return try {
            (record.lockoutUntilEpochMs - nowEpochMs).coerceAtLeast(0L)
        } finally {
            record.wipe()
        }
    }

    override fun isHapticsEnabled(): Boolean = uiPrefs.getBoolean(KEY_HAPTICS_ENABLED, true)

    override fun setHapticsEnabled(enabled: Boolean) {
        uiPrefs.edit().putBoolean(KEY_HAPTICS_ENABLED, enabled).apply()
    }

    private fun loadRecord(): StoredPasscodeRecord? {
        if (!storageFile.exists()) return null
        return try {
            val raw = storageFile.readBytes()
            if (raw.size < 2) return null
            val ivLen = raw[0].toInt() and 0xFF
            if (ivLen <= 0 || raw.size <= 1 + ivLen) return null
            val iv = raw.copyOfRange(1, 1 + ivLen)
            val cipherText = raw.copyOfRange(1 + ivLen, raw.size)

            val secretKey = getOrCreateKey()
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plainBytes = cipher.doFinal(cipherText)
            try {
                val json = JSONObject(String(plainBytes, Charsets.UTF_8))
                val salt = Base64.decode(json.getString("salt"), Base64.NO_WRAP)
                val hash = Base64.decode(json.getString("hash"), Base64.NO_WRAP)
                val iterations = json.optInt("iterations", PasscodeCrypto.PBKDF2_ITERATIONS)
                val failedAttempts = json.optInt("failedAttempts", 0)
                val lockoutUntil = json.optLong("lockoutUntilEpochMs", 0L)
                StoredPasscodeRecord(salt, hash, iterations, failedAttempts, lockoutUntil)
            } finally {
                PasscodeCrypto.wipe(plainBytes)
            }
        } catch (_: Exception) {
            cachedSecretKey = null
            null
        }
    }

    private fun persistRecord(record: StoredPasscodeRecord) {
        val json = JSONObject().apply {
            put("salt", Base64.encodeToString(record.salt, Base64.NO_WRAP))
            put("hash", Base64.encodeToString(record.hash, Base64.NO_WRAP))
            put("iterations", record.iterations)
            put("failedAttempts", record.failedAttempts)
            put("lockoutUntilEpochMs", record.lockoutUntilEpochMs)
        }
        val plainBytes = json.toString().toByteArray(Charsets.UTF_8)
        try {
            val secretKey = getOrCreateKey()
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val cipherText = cipher.doFinal(plainBytes)

            val combined = ByteArray(1 + iv.size + cipherText.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(cipherText, 0, combined, 1 + iv.size, cipherText.size)

            val parent = storageFile.parentFile
            if (parent != null && !parent.exists()) parent.mkdirs()
            val tmpFile = File(parent, "${storageFile.name}.tmp")
            tmpFile.writeBytes(combined)
            if (!tmpFile.renameTo(storageFile)) {
                storageFile.writeBytes(combined)
                tmpFile.delete()
            }
        } finally {
            PasscodeCrypto.wipe(plainBytes)
        }
    }

    private fun getOrCreateKey(): SecretKey {
        cachedSecretKey?.let { return it }
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null)
        if (existing is SecretKey) {
            cachedSecretKey = existing
            return existing
        }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setKeySize(256)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey().also { cachedSecretKey = it }
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "calc_advanced_aes_key_v1"
        const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
        const val CREDENTIAL_FILE_NAME = "calc_prefs.bin"
        const val UI_PREFS_NAME = "calc_ui_prefs"
        const val KEY_HAPTICS_ENABLED = "haptics_enabled"
    }
}

/**
 * Requires genuine device biometric or screen lock authentication to reset a forgotten
 * numeric code. Never bypasses verification when a device lacks a screen lock.
 */
object DeviceAuthResetHelper {
    private const val ALLOWED_AUTHENTICATORS =
        BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL

    fun canVerify(context: Context): Boolean {
        val manager = BiometricManager.from(context)
        return manager.canAuthenticate(ALLOWED_AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun requestResetVerification(
        context: Context,
        onVerified: () -> Unit,
        onError: (String) -> Unit
    ) {
        val activity = context.findActivity() as? FragmentActivity
        if (activity == null) {
            onError("Device verification is unavailable right now.")
            return
        }
        if (!canVerify(context)) {
            onError("Enable a screen lock or biometric in Android Settings to reset.")
            return
        }
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    onVerified()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                        errorCode != BiometricPrompt.ERROR_CANCELED
                    ) {
                        onError(errString.toString())
                    }
                }
            }
        )
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Verify device lock")
            .setSubtitle("Confirm your identity to reset preferences")
            .setAllowedAuthenticators(ALLOWED_AUTHENTICATORS)
            .build()
        prompt.authenticate(promptInfo)
    }
}
