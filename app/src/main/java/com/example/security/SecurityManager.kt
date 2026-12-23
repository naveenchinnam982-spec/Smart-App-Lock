package com.example.security

import android.os.SystemClock
import android.util.Base64
import com.example.data.local.AppLockPreferences
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * SecurityManager handles salted PBKDF2-HMAC-SHA256 credential hashing,
 * Android Keystore-wrapped preference persistence, constant-time verification,
 * monotonic progressive brute-force lockout, and cryptographic Emergency Recovery Keys.
 *
 * Never sets a default hardcoded PIN, never creates an insecure bypass,
 * and never logs sensitive secrets.
 */
class SecurityManager(private val preferences: AppLockPreferences) {

    companion object {
        private const val LEGACY_ITERATIONS = 10_000
        private const val STRONG_ITERATIONS = 65_536
        private const val HASH_V2_PREFIX = "v2:"
        private const val KEY_LENGTH = 256
        private const val SALT_LENGTH = 16

        const val ATTEMPTS_PER_LOCKOUT_STAGE = 5
        private val PROGRESSIVE_LOCKOUT_DURATIONS_MS = longArrayOf(
            30_000L,  // Stage 1 (5 failures): 30 seconds
            60_000L,  // Stage 2 (10 failures): 1 minute
            120_000L, // Stage 3 (15 failures): 2 minutes
            300_000L  // Stage 4+ (20+ failures): 5 minutes max (never permanent)
        )
        private const val MAX_LOCKOUT_MS = 300_000L
        private const val RECOVERY_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private const val RECOVERY_KEY_LENGTH = 12

        @Volatile
        internal var monotonicClock: () -> Long = { SystemClock.elapsedRealtime() }

        internal fun resetMonotonicClock() {
            monotonicClock = { SystemClock.elapsedRealtime() }
        }
    }

    data class LockoutStatus(
        val isLockedOut: Boolean,
        val remainingSeconds: Int,
        val failedAttempts: Int,
        val lockoutStage: Int = 0,
        val attemptsUntilNextLockout: Int = ATTEMPTS_PER_LOCKOUT_STAGE
    )

    private fun nowMonotonic(): Long = monotonicClock()

    fun isValidPinFormat(pin: String): Boolean {
        return pin.length in 4..6 && pin.all { it.isDigit() }
    }

    fun isValidPatternFormat(pattern: List<Int>): Boolean {
        return pattern.size in 4..9 &&
            pattern.all { it in 0..8 } &&
            pattern.distinct().size == pattern.size
    }

    fun getConfiguredPinLength(): Int = preferences.getPinLength()

    fun createAndSavePin(pin: String): Boolean {
        if (!isValidPinFormat(pin)) return false
        val salt = generateSalt()
        val hash = hashSecret(pin, salt, STRONG_ITERATIONS)
        val saltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hashEncoded = HASH_V2_PREFIX + Base64.encodeToString(hash, Base64.NO_WRAP)
        preferences.savePin(hashEncoded, saltBase64, pin.length)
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

    /**
     * Generates a cryptographically random 12-character Emergency Recovery Key (formatted XXXX-XXXX-XXXX)
     * and stores ONLY its salted PBKDF2-HMAC-SHA256 hash encrypted via Android Keystore.
     */
    fun generateAndSaveRecoveryKey(): String {
        val random = SecureRandom()
        val raw = buildString(RECOVERY_KEY_LENGTH) {
            repeat(RECOVERY_KEY_LENGTH) {
                append(RECOVERY_ALPHABET[random.nextInt(RECOVERY_ALPHABET.length)])
            }
        }
        val salt = generateSalt()
        val hash = hashSecret(raw, salt, STRONG_ITERATIONS)
        val saltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hashEncoded = HASH_V2_PREFIX + Base64.encodeToString(hash, Base64.NO_WRAP)
        preferences.saveRecoveryKey(hashEncoded, saltBase64)
        return raw.chunked(4).joinToString("-")
    }

    fun hasRecoveryKey(): Boolean = preferences.hasRecoveryKey()

    fun verifyRecoveryKey(input: String): Boolean {
        val normalized = input.uppercase().replace("-", "").replace(" ", "").trim()
        if (normalized.length != RECOVERY_KEY_LENGTH) return false
        val storedHashRaw = preferences.getRecoveryKeyHash() ?: return false
        val storedSaltBase64 = preferences.getRecoveryKeySalt() ?: return false
        return verifyEncodedSecret(normalized, storedHashRaw, storedSaltBase64)
    }

    /**
     * Safe Emergency Access: verifies the user's real Emergency Recovery Key and updates
     * the master PIN without any hardcoded bypass.
     */
    fun resetPinWithRecoveryKey(recoveryKey: String, newPin: String): Boolean {
        if (!isValidPinFormat(newPin)) return false
        if (!verifyRecoveryKey(recoveryKey)) return false
        return createAndSavePin(newPin)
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
        if (failed % ATTEMPTS_PER_LOCKOUT_STAGE == 0) {
            val stage = preferences.incrementLockoutStage()
            val durationMs = getLockoutDurationForStage(stage)
            preferences.setLockoutUntil(nowMonotonic() + durationMs)
        }
    }

    fun getLockoutDurationForStage(stage: Int): Long {
        if (stage <= 0) return 0L
        val idx = (stage - 1).coerceIn(0, PROGRESSIVE_LOCKOUT_DURATIONS_MS.lastIndex)
        return PROGRESSIVE_LOCKOUT_DURATIONS_MS[idx]
    }

    fun shouldTriggerIntruderCapture(): Boolean {
        if (!preferences.isIntruderDetectionEnabled()) return false
        val failed = preferences.getFailedAttempts()
        val threshold = preferences.getMaxFailedBeforeCapture()
        return failed >= threshold
    }

    fun getLockoutStatus(): LockoutStatus {
        val lockoutUntil = preferences.getLockoutUntil()
        val now = nowMonotonic()
        val failed = preferences.getFailedAttempts()
        val stage = preferences.getLockoutStage()

        // Guard against stale pre-reboot elapsedRealtime timestamps so users are never stuck locked out
        if (lockoutUntil > now + MAX_LOCKOUT_MS + 5_000L) {
            preferences.clearActiveLockoutOnly()
            return LockoutStatus(
                isLockedOut = false,
                remainingSeconds = 0,
                failedAttempts = failed,
                lockoutStage = stage,
                attemptsUntilNextLockout = computeRemainingAttempts(failed)
            )
        }

        if (lockoutUntil > now) {
            val remainingMs = lockoutUntil - now
            val remainingSec = ((remainingMs + 999L) / 1000L).toInt().coerceAtLeast(1)
            return LockoutStatus(
                isLockedOut = true,
                remainingSeconds = remainingSec,
                failedAttempts = failed,
                lockoutStage = stage,
                attemptsUntilNextLockout = 0
            )
        } else if (lockoutUntil > 0L) {
            // Lockout window expired: clear active timer while keeping stage for progressive backoff until a valid login
            preferences.clearActiveLockoutOnly()
        }

        return LockoutStatus(
            isLockedOut = false,
            remainingSeconds = 0,
            failedAttempts = failed,
            lockoutStage = stage,
            attemptsUntilNextLockout = computeRemainingAttempts(failed)
        )
    }

    private fun computeRemainingAttempts(failedAttempts: Int): Int {
        val remainder = failedAttempts % ATTEMPTS_PER_LOCKOUT_STAGE
        return if (remainder == 0) ATTEMPTS_PER_LOCKOUT_STAGE else (ATTEMPTS_PER_LOCKOUT_STAGE - remainder)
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
