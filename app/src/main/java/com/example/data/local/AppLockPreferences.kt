package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.data.model.AuthMethod
import com.example.data.model.LockTimeout
import com.example.data.model.SecurityProfile
import com.example.data.model.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class AppLockPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _themeModeFlow = MutableStateFlow(getThemeMode())
    val themeModeFlow: StateFlow<ThemeMode> = _themeModeFlow.asStateFlow()

    private val _isServiceActiveFlow = MutableStateFlow(isServiceEnabled())
    val isServiceActiveFlow: StateFlow<Boolean> = _isServiceActiveFlow.asStateFlow()

    private val _authMethodFlow = MutableStateFlow(getAuthMethod())
    val authMethodFlow: StateFlow<AuthMethod> = _authMethodFlow.asStateFlow()

    private val _isGuestModeFlow = MutableStateFlow(isGuestModeEnabled())
    val isGuestModeFlow: StateFlow<Boolean> = _isGuestModeFlow.asStateFlow()

    private val _isMaxSecurityFlow = MutableStateFlow(isMaximumSecurityMode())
    val isMaxSecurityFlow: StateFlow<Boolean> = _isMaxSecurityFlow.asStateFlow()

    private val _activeProfileFlow = MutableStateFlow(getActiveProfile())
    val activeProfileFlow: StateFlow<SecurityProfile> = _activeProfileFlow.asStateFlow()

    private val _customPhotoPathFlow = MutableStateFlow(getCustomPhotoPath())
    val customPhotoPathFlow: StateFlow<String?> = _customPhotoPathFlow.asStateFlow()

    private val _isAutoUpdateEnabledFlow = MutableStateFlow(isAutoUpdateEnabled())
    val isAutoUpdateEnabledFlow: StateFlow<Boolean> = _isAutoUpdateEnabledFlow.asStateFlow()

    private val _biometricEnabledFlow = MutableStateFlow(isBiometricEnabled())
    val biometricEnabledFlow: StateFlow<Boolean> = _biometricEnabledFlow.asStateFlow()

    companion object {
        private const val PREFS_NAME = "secure_app_lock_prefs"
        private const val KEY_PIN_HASH = "key_pin_hash"
        private const val KEY_PIN_SALT = "key_pin_salt"
        private const val KEY_PATTERN_HASH = "key_pattern_hash"
        private const val KEY_PATTERN_SALT = "key_pattern_salt"
        private const val KEY_AUTH_METHOD = "key_auth_method"
        private const val KEY_IS_SETUP_COMPLETED = "key_is_setup_completed"
        private const val KEY_BIOMETRIC_ENABLED = "key_biometric_enabled"
        private const val KEY_LOCK_TIMEOUT = "key_lock_timeout"
        private const val KEY_THEME_MODE = "key_theme_mode"
        private const val KEY_SERVICE_ENABLED = "key_service_enabled"
        private const val KEY_FAILED_ATTEMPTS = "key_failed_attempts"
        private const val KEY_LOCKOUT_UNTIL = "key_lockout_until"
        private const val KEY_CUSTOM_PHOTO_PATH = "key_custom_photo_path"

        // Advanced features
        private const val KEY_GUEST_MODE = "key_guest_mode"
        private const val KEY_INTRUDER_DETECTION = "key_intruder_detection"
        private const val KEY_MAX_FAILED_BEFORE_CAPTURE = "key_max_failed_before_capture"
        private const val KEY_ACTIVE_PROFILE = "key_active_profile"
        private const val KEY_MAX_SECURITY_MODE = "key_max_security_mode"
        private const val KEY_SECURITY_NOTIFICATIONS = "key_security_notifications"
        private const val KEY_AUTO_UPDATE_ENABLED = "key_auto_update_enabled"
        private const val KEY_LAST_UPDATE_CHECK = "key_last_update_check"
        private const val KEY_APP_VERSION = "key_app_version"
        private const val KEY_UPDATE_SNOOZED_UNTIL = "key_update_snoozed_until"
        private const val KEY_CUSTOM_UPDATE_URL = "key_custom_update_url"
        private const val KEY_SIMULATED_VERSION_CODE = "key_simulated_version_code"
        private const val KEY_SIMULATED_VERSION_NAME = "key_simulated_version_name"
        private const val KEY_SIMULATED_MIN_VERSION = "key_simulated_min_version"
        private const val KEY_SIMULATED_MANDATORY = "key_simulated_mandatory"
        private const val KEY_SIMULATED_NOTES = "key_simulated_notes"
        private const val KEY_SIMULATED_PUBLISHED = "key_simulated_published"

        private const val KEYSTORE_ALIAS = "applock_credential_aes_key"
        private const val ENC_PREFIX = "enc_v1:"

        @Volatile
        private var INSTANCE: AppLockPreferences? = null

        fun getInstance(context: Context): AppLockPreferences {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AppLockPreferences(context).also { INSTANCE = it }
            }
        }
    }

    fun isSetupCompleted(): Boolean {
        return prefs.getBoolean(KEY_IS_SETUP_COMPLETED, false) && (hasPin() || hasPattern())
    }

    fun setSetupCompleted(completed: Boolean) {
        prefs.edit().putBoolean(KEY_IS_SETUP_COMPLETED, completed).apply()
    }

    private fun getOrCreateKeystoreKey(): SecretKey? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return null
        return try {
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val existing = keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey
            if (existing != null) return existing
            val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            val spec = KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGenerator.init(spec)
            keyGenerator.generateKey()
        } catch (_: Exception) {
            null
        }
    }

    private fun protectValue(plain: String): String {
        val key = getOrCreateKeystoreKey() ?: return plain
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + encrypted.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
            ENC_PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (_: Exception) {
            plain
        }
    }

    private fun unprotectValue(stored: String?): String? {
        if (stored == null) return null
        if (!stored.startsWith(ENC_PREFIX)) return stored
        val key = getOrCreateKeystoreKey() ?: return null
        return try {
            val combined = Base64.decode(stored.removePrefix(ENC_PREFIX), Base64.NO_WRAP)
            if (combined.size <= 12) return null
            val iv = combined.copyOfRange(0, 12)
            val cipherText = combined.copyOfRange(12, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherText), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    // --- PIN Management ---
    fun hasPin(): Boolean {
        return !getPinHash().isNullOrEmpty() && !getPinSalt().isNullOrEmpty()
    }

    fun savePin(hash: String, salt: String) {
        prefs.edit()
            .putString(KEY_PIN_HASH, protectValue(hash))
            .putString(KEY_PIN_SALT, protectValue(salt))
            .apply()
    }

    fun getPinHash(): String? = unprotectValue(prefs.getString(KEY_PIN_HASH, null))
    fun getPinSalt(): String? = unprotectValue(prefs.getString(KEY_PIN_SALT, null))

    // --- Pattern Management ---
    fun hasPattern(): Boolean {
        return !getPatternHash().isNullOrEmpty() && !getPatternSalt().isNullOrEmpty()
    }

    fun savePattern(hash: String, salt: String) {
        prefs.edit()
            .putString(KEY_PATTERN_HASH, protectValue(hash))
            .putString(KEY_PATTERN_SALT, protectValue(salt))
            .apply()
    }

    fun getPatternHash(): String? = unprotectValue(prefs.getString(KEY_PATTERN_HASH, null))
    fun getPatternSalt(): String? = unprotectValue(prefs.getString(KEY_PATTERN_SALT, null))

    // --- Auth Method ---
    fun getAuthMethod(): AuthMethod {
        val name = prefs.getString(KEY_AUTH_METHOD, AuthMethod.BIOMETRIC_PIN.name)
        return AuthMethod.fromName(name)
    }

    fun setAuthMethod(method: AuthMethod) {
        prefs.edit().putString(KEY_AUTH_METHOD, method.name).apply()
        _authMethodFlow.value = method
    }

    // --- Biometrics ---
    fun isBiometricEnabled(): Boolean {
        return prefs.getBoolean(KEY_BIOMETRIC_ENABLED, true)
    }

    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC_ENABLED, enabled).apply()
        _biometricEnabledFlow.value = enabled
    }

    // --- Lock Timeout ---
    fun getLockTimeout(): LockTimeout {
        if (isMaximumSecurityMode()) return LockTimeout.IMMEDIATELY
        val name = prefs.getString(KEY_LOCK_TIMEOUT, LockTimeout.IMMEDIATELY.name)
        return LockTimeout.fromName(name)
    }

    fun setLockTimeout(timeout: LockTimeout) {
        prefs.edit().putString(KEY_LOCK_TIMEOUT, timeout.name).apply()
    }

    // --- Theme Mode ---
    fun getThemeMode(): ThemeMode {
        val name = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
        return ThemeMode.fromName(name)
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _themeModeFlow.value = mode
    }

    // --- Service Master Switch ---
    fun isServiceEnabled(): Boolean {
        return prefs.getBoolean(KEY_SERVICE_ENABLED, true)
    }

    fun setServiceEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SERVICE_ENABLED, enabled).apply()
        _isServiceActiveFlow.value = enabled
    }

    // --- Failed Attempts & Lockout ---
    fun getFailedAttempts(): Int {
        return prefs.getInt(KEY_FAILED_ATTEMPTS, 0)
    }

    fun incrementFailedAttempts(): Int {
        val current = getFailedAttempts() + 1
        prefs.edit().putInt(KEY_FAILED_ATTEMPTS, current).apply()
        return current
    }

    fun resetFailedAttempts() {
        prefs.edit()
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_LOCKOUT_UNTIL, 0L)
            .apply()
    }

    fun setLockoutUntil(timestamp: Long) {
        prefs.edit().putLong(KEY_LOCKOUT_UNTIL, timestamp).apply()
    }

    fun getLockoutUntil(): Long {
        return prefs.getLong(KEY_LOCKOUT_UNTIL, 0L)
    }

    // --- Guest Mode ---
    fun isGuestModeEnabled(): Boolean {
        if (isMaximumSecurityMode()) return false
        return prefs.getBoolean(KEY_GUEST_MODE, false)
    }

    fun setGuestModeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_GUEST_MODE, enabled).apply()
        _isGuestModeFlow.value = enabled
    }

    // --- Intruder Detection ---
    fun isIntruderDetectionEnabled(): Boolean {
        return prefs.getBoolean(KEY_INTRUDER_DETECTION, true)
    }

    fun setIntruderDetectionEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_INTRUDER_DETECTION, enabled).apply()
    }

    fun getMaxFailedBeforeCapture(): Int {
        return prefs.getInt(KEY_MAX_FAILED_BEFORE_CAPTURE, 3)
    }

    fun setMaxFailedBeforeCapture(count: Int) {
        prefs.edit().putInt(KEY_MAX_FAILED_BEFORE_CAPTURE, count).apply()
    }

    // --- Security Profiles ---
    fun getActiveProfile(): SecurityProfile {
        if (isMaximumSecurityMode()) return SecurityProfile.MAXIMUM_SECURITY
        val name = prefs.getString(KEY_ACTIVE_PROFILE, SecurityProfile.PERSONAL.name)
        return SecurityProfile.fromName(name)
    }

    fun setActiveProfile(profile: SecurityProfile) {
        prefs.edit().putString(KEY_ACTIVE_PROFILE, profile.name).apply()
        _activeProfileFlow.value = profile
        if (profile == SecurityProfile.MAXIMUM_SECURITY) {
            setMaximumSecurityMode(true)
        } else {
            setMaximumSecurityMode(false)
        }
    }

    // --- Maximum Security Mode ---
    fun isMaximumSecurityMode(): Boolean {
        return prefs.getBoolean(KEY_MAX_SECURITY_MODE, false)
    }

    fun setMaximumSecurityMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MAX_SECURITY_MODE, enabled).apply()
        _isMaxSecurityFlow.value = enabled
        if (enabled) {
            setGuestModeEnabled(false)
        }
    }

    // --- Security Notifications ---
    fun areSecurityNotificationsEnabled(): Boolean {
        return prefs.getBoolean(KEY_SECURITY_NOTIFICATIONS, true)
    }

    fun setSecurityNotificationsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SECURITY_NOTIFICATIONS, enabled).apply()
    }

    // --- Custom Personal Photo ---
    fun getCustomPhotoPath(): String? {
        return prefs.getString(KEY_CUSTOM_PHOTO_PATH, null)
    }

    fun setCustomPhotoPath(path: String?) {
        prefs.edit().putString(KEY_CUSTOM_PHOTO_PATH, path).apply()
        _customPhotoPathFlow.value = path
    }

    // --- Auto-Update Management ---
    fun isAutoUpdateEnabled(): Boolean {
        return prefs.getBoolean(KEY_AUTO_UPDATE_ENABLED, true)
    }

    fun setAutoUpdateEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_UPDATE_ENABLED, enabled).apply()
        _isAutoUpdateEnabledFlow.value = enabled
    }

    fun getLastUpdateCheck(): Long {
        return prefs.getLong(KEY_LAST_UPDATE_CHECK, 0L)
    }

    fun setLastUpdateCheck(timestamp: Long) {
        prefs.edit().putLong(KEY_LAST_UPDATE_CHECK, timestamp).apply()
    }

    fun getAppVersion(): String {
        return prefs.getString(KEY_APP_VERSION, "2.5.0") ?: "2.5.0"
    }

    fun setAppVersion(version: String) {
        prefs.edit().putString(KEY_APP_VERSION, version).apply()
    }

    fun getUpdateSnoozedUntil(): Long {
        return prefs.getLong(KEY_UPDATE_SNOOZED_UNTIL, 0L)
    }

    fun setUpdateSnoozedUntil(timestamp: Long) {
        prefs.edit().putLong(KEY_UPDATE_SNOOZED_UNTIL, timestamp).apply()
    }

    fun getCustomUpdateUrl(): String? {
        return prefs.getString(KEY_CUSTOM_UPDATE_URL, null)
    }

    fun setCustomUpdateUrl(url: String?) {
        prefs.edit().putString(KEY_CUSTOM_UPDATE_URL, url).apply()
    }

    fun getAdminSimulatedVersionCode(): Int? {
        return if (prefs.contains(KEY_SIMULATED_VERSION_CODE)) prefs.getInt(KEY_SIMULATED_VERSION_CODE, 0) else null
    }

    fun setAdminSimulatedVersionCode(code: Int?) {
        if (code == null) prefs.edit().remove(KEY_SIMULATED_VERSION_CODE).apply()
        else prefs.edit().putInt(KEY_SIMULATED_VERSION_CODE, code).apply()
    }

    fun getAdminSimulatedVersionName(): String? {
        return prefs.getString(KEY_SIMULATED_VERSION_NAME, null)
    }

    fun setAdminSimulatedVersionName(name: String?) {
        if (name == null) prefs.edit().remove(KEY_SIMULATED_VERSION_NAME).apply()
        else prefs.edit().putString(KEY_SIMULATED_VERSION_NAME, name).apply()
    }

    fun getAdminSimulatedMinVersion(): Int? {
        return if (prefs.contains(KEY_SIMULATED_MIN_VERSION)) prefs.getInt(KEY_SIMULATED_MIN_VERSION, 0) else null
    }

    fun setAdminSimulatedMinVersion(minVersion: Int?) {
        if (minVersion == null) prefs.edit().remove(KEY_SIMULATED_MIN_VERSION).apply()
        else prefs.edit().putInt(KEY_SIMULATED_MIN_VERSION, minVersion).apply()
    }

    fun getAdminSimulatedMandatory(): Boolean? {
        return if (prefs.contains(KEY_SIMULATED_MANDATORY)) prefs.getBoolean(KEY_SIMULATED_MANDATORY, false) else null
    }

    fun setAdminSimulatedMandatory(mandatory: Boolean?) {
        if (mandatory == null) prefs.edit().remove(KEY_SIMULATED_MANDATORY).apply()
        else prefs.edit().putBoolean(KEY_SIMULATED_MANDATORY, mandatory).apply()
    }

    fun getAdminSimulatedReleaseNotes(): List<String>? {
        val raw = prefs.getString(KEY_SIMULATED_NOTES, null) ?: return null
        return raw.split("||").filter { it.isNotBlank() }
    }

    fun setAdminSimulatedReleaseNotes(notes: List<String>?) {
        if (notes == null) prefs.edit().remove(KEY_SIMULATED_NOTES).apply()
        else prefs.edit().putString(KEY_SIMULATED_NOTES, notes.joinToString("||")).apply()
    }

    fun isAdminSimulatedPublished(): Boolean {
        return prefs.getBoolean(KEY_SIMULATED_PUBLISHED, true)
    }

    fun setAdminSimulatedPublished(published: Boolean) {
        prefs.edit().putBoolean(KEY_SIMULATED_PUBLISHED, published).apply()
    }

    fun clearAllData() {
        prefs.edit().clear().apply()
        _themeModeFlow.value = ThemeMode.SYSTEM
        _isServiceActiveFlow.value = true
        _authMethodFlow.value = AuthMethod.BIOMETRIC_PIN
        _isGuestModeFlow.value = false
        _isMaxSecurityFlow.value = false
        _activeProfileFlow.value = SecurityProfile.PERSONAL
        _customPhotoPathFlow.value = null
        _isAutoUpdateEnabledFlow.value = true
        _biometricEnabledFlow.value = true
    }
}
