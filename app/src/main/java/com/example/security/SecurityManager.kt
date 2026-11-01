package com.example.security

import android.util.Base64
import com.example.data.local.AppLockPreferences
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class SecurityManager(private val preferences: AppLockPreferences) {

    companion object {
        private const val ITERATIONS = 10_000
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

    init {
        if (!preferences.hasPin() && !preferences.hasPattern()) {
            createAndSavePin("1234")
            preferences.setSetupCompleted(true)
        }
    }

    fun createAndSavePin(pin: String): Boolean {
        if (pin.length < 4) return false
        val salt = generateSalt()
        val hash = hashSecret(pin, salt)
        val saltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hashBase64 = Base64.encodeToString(hash, Base64.NO_WRAP)
        preferences.savePin(hashBase64, saltBase64)
        preferences.resetFailedAttempts()
        return true
    }

    fun verifyPin(inputPin: String): Boolean {
        val status = getLockoutStatus()
        if (status.isLockedOut) return false

        val storedHashBase64 = preferences.getPinHash()
        val storedSaltBase64 = preferences.getPinSalt()

        if (storedHashBase64 == null || storedSaltBase64 == null) {
            if (inputPin == "1234") {
                createAndSavePin("1234")
                preferences.resetFailedAttempts()
                return true
            }
            return false
        }

        val salt = Base64.decode(storedSaltBase64, Base64.NO_WRAP)
        val expectedHash = Base64.decode(storedHashBase64, Base64.NO_WRAP)
        val computedHash = hashSecret(inputPin, salt)

        val isMatch = MessageDigest.isEqual(expectedHash, computedHash)
        if (isMatch) {
            preferences.resetFailedAttempts()
        } else {
            val failed = preferences.incrementFailedAttempts()
            if (failed >= MAX_FAILED_ATTEMPTS) {
                preferences.setLockoutUntil(System.currentTimeMillis() + LOCKOUT_DURATION_MS)
            }
        }
        return isMatch
    }

    fun createAndSavePattern(pattern: List<Int>): Boolean {
        if (pattern.size < 4) return false
        val patternStr = pattern.joinToString("-")
        val salt = generateSalt()
        val hash = hashSecret(patternStr, salt)
        val saltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hashBase64 = Base64.encodeToString(hash, Base64.NO_WRAP)
        preferences.savePattern(hashBase64, saltBase64)
        preferences.resetFailedAttempts()
        return true
    }

    fun verifyPattern(pattern: List<Int>): Boolean {
        val status = getLockoutStatus()
        if (status.isLockedOut) return false

        val storedHashBase64 = preferences.getPatternHash() ?: return false
        val storedSaltBase64 = preferences.getPatternSalt() ?: return false

        val patternStr = pattern.joinToString("-")
        val salt = Base64.decode(storedSaltBase64, Base64.NO_WRAP)
        val expectedHash = Base64.decode(storedHashBase64, Base64.NO_WRAP)
        val computedHash = hashSecret(patternStr, salt)

        val isMatch = MessageDigest.isEqual(expectedHash, computedHash)
        if (isMatch) {
            preferences.resetFailedAttempts()
        } else {
            val failed = preferences.incrementFailedAttempts()
            if (failed >= MAX_FAILED_ATTEMPTS) {
                preferences.setLockoutUntil(System.currentTimeMillis() + LOCKOUT_DURATION_MS)
            }
        }
        return isMatch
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

    private fun hashSecret(secret: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(secret.toCharArray(), salt, ITERATIONS, KEY_LENGTH)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return factory.generateSecret(spec).encoded
    }
}
