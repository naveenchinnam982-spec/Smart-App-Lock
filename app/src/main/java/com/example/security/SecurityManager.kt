package com.example.security

import android.util.Base64
import com.example.data.local.AppLockPreferences
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * SecurityManager handles salted PBKDF2-HMAC-SHA256 credential hashing,
 * strict input validation, constant-time verification, and rate-limited lockout.
 *
 * Never sets a default hardcoded PIN and never logs sensitive secrets.
 */
class SecurityManager(private val preferences: AppLockPreferences) {

    companion object {
        private const val LEGACY_ITERATIONS = 10_000
        private const val STRONG_ITERATIONS = 65_536
        private const val HASH_V2_PREFIX = "v2:"
        private const val KEY_LENGTH = 256
        private const val SALT_LENGTH = 16
        private const val MAX_FAILED_ATTEMPTS = 5
        private const val LOCKOUT_DURATION_MS = 30_000L // 30 seconds
    }

    data class LockoutStatus(
        val isLockedOut: Boolean,
        val remainingSeconds: Int,
        val failedAttempts: Int
    )

    fun isValidPinFormat(pin: String): Boolean {
        return pin.length in 4..6 && pin.all { it.isDigit() }
    }

    fun isValidPatternFormat(pattern: List<Int>): Boolean {
        return pattern.size in 4..9 &&
            pattern.all { it in 0..8 } &&
            pattern.distinct().size == pattern.size
    }

    fun createAndSavePin(pin: String): Boolean {
        if (!isValidPinFormat(pin)) return false
        val salt = generateSalt()
        val hash = hashSecret(pin, salt, STRONG_ITERATIONS)
        val saltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hashEncoded = HASH_V2_PREFIX + Base64.encodeToString(hash, Base64.NO_WRAP)
        preferences.savePin(hashEncoded, saltBase64)
        preferences.resetFailedAttempts()
        return true
    }

    fun changePin(currentPin: String, newPin: String): Boolean {
        if (!isValidPinFormat(newPin)) return false
        if (!verifyPin(currentPin)) return false
        return createAndSavePin(newPin)
    }

    fun verifyPin(inputPin: String): Boolean {
        val status = getLockoutStatus()
        if (status.isLockedOut) return false
        if (!isValidPinFormat(inputPin)) {
            recordFailure()
            return false
        }

        val storedHashRaw = preferences.getPinHash() ?: return false
        val storedSaltBase64 = preferences.getPinSalt() ?: return false

        val isMatch = verifyEncodedSecret(inputPin, storedHashRaw, storedSaltBase64)
        if (isMatch) {
            preferences.resetFailedAttempts()
        } else {
            recordFailure()
        }
        return isMatch
    }

    fun createAndSavePattern(pattern: List<Int>): Boolean {
        if (!isValidPatternFormat(pattern)) return false
        val patternStr = pattern.joinToString("-")
        val salt = generateSalt()
        val hash = hashSecret(patternStr, salt, STRONG_ITERATIONS)
        val saltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hashEncoded = HASH_V2_PREFIX + Base64.encodeToString(hash, Base64.NO_WRAP)
        preferences.savePattern(hashEncoded, saltBase64)
        preferences.resetFailedAttempts()
        return true
    }

    fun verifyPattern(pattern: List<Int>): Boolean {
        val status = getLockoutStatus()
        if (status.isLockedOut) return false
        if (!isValidPatternFormat(pattern)) {
            recordFailure()
            return false
        }

        val storedHashRaw = preferences.getPatternHash() ?: return false
        val storedSaltBase64 = preferences.getPatternSalt() ?: return false

        val patternStr = pattern.joinToString("-")
        val isMatch = verifyEncodedSecret(patternStr, storedHashRaw, storedSaltBase64)
        if (isMatch) {
            preferences.resetFailedAttempts()
        } else {
            recordFailure()
        }
        return isMatch
    }

    private fun verifyEncodedSecret(
        secret: String,
        storedHashRaw: String,
        storedSaltBase64: String
    ): Boolean {
        return try {
            val isV2 = storedHashRaw.startsWith(HASH_V2_PREFIX)
            val hashBase64 = if (isV2) storedHashRaw.removePrefix(HASH_V2_PREFIX) else storedHashRaw
            val iterations = if (isV2) STRONG_ITERATIONS else LEGACY_ITERATIONS

            val salt = Base64.decode(storedSaltBase64, Base64.NO_WRAP)
            val expectedHash = Base64.decode(hashBase64, Base64.NO_WRAP)
            val computedHash = hashSecret(secret, salt, iterations)
            MessageDigest.isEqual(expectedHash, computedHash)
        } catch (_: Exception) {
            false
        }
    }

    private fun recordFailure() {
        val failed = preferences.incrementFailedAttempts()
        if (failed >= MAX_FAILED_ATTEMPTS) {
            preferences.setLockoutUntil(System.currentTimeMillis() + LOCKOUT_DURATION_MS)
        }
    }

    fun shouldTriggerIntruderCapture(): Boolean {
        if (!preferences.isIntruderDetectionEnabled()) return false
        val failed = preferences.getFailedAttempts()
        val threshold = preferences.getMaxFailedBeforeCapture()
        return failed >= threshold
    }

    fun getLockoutStatus(): LockoutStatus {
        val lockoutUntil = preferences.getLockoutUntil()
        val now = System.currentTimeMillis()
        if (lockoutUntil > now) {
            val remainingSec = ((lockoutUntil - now) / 1000).toInt() + 1
            return LockoutStatus(
                isLockedOut = true,
                remainingSeconds = remainingSec,
                failedAttempts = preferences.getFailedAttempts()
            )
        } else if (lockoutUntil > 0L) {
            // Lockout expired, reset failed attempts
            preferences.resetFailedAttempts()
        }
        return LockoutStatus(
            isLockedOut = false,
            remainingSeconds = 0,
            failedAttempts = preferences.getFailedAttempts()
        )
    }

    private fun generateSalt(): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(SALT_LENGTH)
        random.nextBytes(salt)
        return salt
    }

    private fun hashSecret(secret: String, salt: ByteArray, iterations: Int): ByteArray {
        val chars = secret.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, KEY_LENGTH)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }
}
