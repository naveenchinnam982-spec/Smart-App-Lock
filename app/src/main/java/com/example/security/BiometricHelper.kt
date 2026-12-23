package com.example.security

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * BiometricHelper manages hardware and enrollment checks and executes
 * BiometricPrompt authentication for fingerprint, face recognition, and iris modalities.
 */
object BiometricHelper {

    enum class BiometricType {
        FINGERPRINT,
        FACE,
        IRIS,
        MULTIPLE,
        GENERIC,
        NONE
    }

    enum class BiometricAvailability(val message: String) {
        AVAILABLE("Biometric authentication is ready"),
        NOT_ENROLLED("No biometrics enrolled. Register fingerprint or face in Settings"),
        NO_HARDWARE("This device does not have biometric hardware"),
        UNAVAILABLE("Biometric sensor is currently unavailable"),
        SECURITY_UPDATE_REQUIRED("Security update required for biometric hardware")
    }

    private const val AUTHENTICATORS =
        BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK

    /**
     * Checks detailed biometric availability on the device.
     */
    fun checkAvailability(context: Context): BiometricAvailability {
        val biometricManager = BiometricManager.from(context)
        return when (biometricManager.canAuthenticate(AUTHENTICATORS)) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricAvailability.AVAILABLE
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricAvailability.NOT_ENROLLED
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> BiometricAvailability.NO_HARDWARE
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> BiometricAvailability.UNAVAILABLE
            BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED -> BiometricAvailability.SECURITY_UPDATE_REQUIRED
            else -> BiometricAvailability.UNAVAILABLE
        }
    }

    /**
     * True if the device supports biometric hardware (even if not enrolled yet).
     */
    fun isBiometricSupported(context: Context): Boolean {
        val status = checkAvailability(context)
        return status == BiometricAvailability.AVAILABLE || status == BiometricAvailability.NOT_ENROLLED
    }

    /**
     * True if biometric hardware is present and ready to authenticate immediately.
     */
    fun isBiometricAvailable(context: Context): Boolean {
        return checkAvailability(context) == BiometricAvailability.AVAILABLE
    }

    /**
     * True if at least one biometric (fingerprint or face) is enrolled.
     */
    fun hasEnrolledBiometrics(context: Context): Boolean {
        return checkAvailability(context) == BiometricAvailability.AVAILABLE
    }

    /**
     * True if the device has biometric hardware sensors.
     */
    fun hasBiometricHardware(context: Context): Boolean {
        return checkAvailability(context) != BiometricAvailability.NO_HARDWARE
    }

    /**
     * Identifies the primary biometric hardware sensor available on the device.
     */
    fun getAvailableBiometricType(context: Context): BiometricType {
        val pm = context.packageManager
        val hasFingerprint = pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
        val hasFace = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            pm.hasSystemFeature(PackageManager.FEATURE_FACE)
        } else {
            false
        }
        val hasIris = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            pm.hasSystemFeature(PackageManager.FEATURE_IRIS)
        } else {
            false
        }

        val count = (if (hasFingerprint) 1 else 0) + (if (hasFace) 1 else 0) + (if (hasIris) 1 else 0)
        return when {
            count > 1 -> BiometricType.MULTIPLE
            hasFace -> BiometricType.FACE
            hasFingerprint -> BiometricType.FINGERPRINT
            hasIris -> BiometricType.IRIS
            checkAvailability(context) == BiometricAvailability.AVAILABLE -> BiometricType.GENERIC
            else -> BiometricType.NONE
        }
    }

    /**
     * User-facing label for the active biometric modality.
     */
    fun getBiometricTypeLabel(context: Context): String {
        return when (getAvailableBiometricType(context)) {
            BiometricType.FACE -> "Face Recognition"
            BiometricType.FINGERPRINT -> "Fingerprint"
            BiometricType.IRIS -> "Iris Recognition"
            BiometricType.MULTIPLE -> "Fingerprint & Face"
            BiometricType.GENERIC -> "Biometrics"
            BiometricType.NONE -> "Not Available"
        }
    }

    /**
     * Dynamic button label adapting to the device's biometric capability.
     */
    fun getBiometricButtonLabel(context: Context): String {
        return when (getAvailableBiometricType(context)) {
            BiometricType.FACE -> "Use Face Unlock"
            BiometricType.FINGERPRINT -> "Use Fingerprint"
            BiometricType.IRIS -> "Use Iris Unlock"
            BiometricType.MULTIPLE -> "Use Biometric Unlock"
            BiometricType.GENERIC -> "Use Biometric Unlock"
            BiometricType.NONE -> "Biometrics Unavailable"
        }
    }

    /**
     * Returns a user-friendly explanation of biometric error codes.
     */
    fun getErrorMessage(errorCode: Int, defaultMessage: CharSequence): String {
        return when (errorCode) {
            BiometricPrompt.ERROR_LOCKOUT -> "Too many failed attempts. Try again in 30 seconds."
            BiometricPrompt.ERROR_LOCKOUT_PERMANENT -> "Too many failed attempts. Biometrics disabled. Enter your PIN."
            BiometricPrompt.ERROR_NEGATIVE_BUTTON -> "Switched to PIN entry."
            BiometricPrompt.ERROR_USER_CANCELED -> "Biometric authentication canceled."
            BiometricPrompt.ERROR_CANCELED -> "Authentication was interrupted."
            BiometricPrompt.ERROR_NO_BIOMETRICS -> "No biometric records found. Please enroll in device Settings."
            BiometricPrompt.ERROR_HW_NOT_PRESENT -> "No biometric sensor detected on this device."
            BiometricPrompt.ERROR_HW_UNAVAILABLE -> "Biometric sensor is busy. Please try again."
            BiometricPrompt.ERROR_TIMEOUT -> "Biometric authentication timed out. Try again."
            else -> defaultMessage.toString()
        }
    }

    /**
     * Authenticates using BiometricPrompt on the given FragmentActivity.
     * Supports Fingerprint, Face Recognition, and Iris scanning.
     */
    fun authenticate(
        activity: FragmentActivity,
        title: String = "App Lock Authentication",
        subtitle: String = "Verify your identity to access protected application",
        description: String? = null,
        negativeButtonText: String = "Use PIN",
        confirmationRequired: Boolean = false,
        onSuccess: () -> Unit,
        onError: (errorCode: Int, errString: CharSequence) -> Unit = { _, _ -> },
        onFailed: () -> Unit = {},
        onNegativeButtonClicked: () -> Unit = {},
        onCanceled: () -> Unit = {}
    ): BiometricPrompt? {
        if (activity.isFinishing ||
            activity.isDestroyed ||
            activity.supportFragmentManager.isStateSaved ||
            !activity.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
        ) {
            return null
        }

        val status = checkAvailability(activity)
        if (status != BiometricAvailability.AVAILABLE) {
            onError(BiometricPrompt.ERROR_HW_UNAVAILABLE, status.message)
            return null
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val promptBuilder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText(negativeButtonText)
            .setAllowedAuthenticators(AUTHENTICATORS)
            .setConfirmationRequired(confirmationRequired)

        if (!description.isNullOrEmpty()) {
            promptBuilder.setDescription(description)
        }

        val promptInfo = promptBuilder.build()

        return try {
            val biometricPrompt = BiometricPrompt(
                activity,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        super.onAuthenticationSucceeded(result)
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            onSuccess()
                        }
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        super.onAuthenticationError(errorCode, errString)
                        if (activity.isFinishing || activity.isDestroyed) return
                        when (errorCode) {
                            BiometricPrompt.ERROR_NEGATIVE_BUTTON -> {
                                onNegativeButtonClicked()
                                onError(errorCode, errString)
                            }
                            BiometricPrompt.ERROR_USER_CANCELED -> {
                                onCanceled()
                                onError(errorCode, errString)
                            }
                            else -> {
                                onError(errorCode, errString)
                            }
                        }
                    }

                    override fun onAuthenticationFailed() {
                        super.onAuthenticationFailed()
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            onFailed()
                        }
                    }
                }
            )
            biometricPrompt.authenticate(promptInfo)
            biometricPrompt
        } catch (e: Exception) {
            if (!activity.isFinishing && !activity.isDestroyed) {
                onError(BiometricPrompt.ERROR_UNABLE_TO_PROCESS, e.localizedMessage ?: "Failed to start biometric prompt")
            }
            null
        }
    }

    /**
     * Checks whether Android Device Credential fallback (device PIN, Pattern, or Password)
     * is supported and configured on this device.
     */
    fun isDeviceCredentialAvailable(context: Context): Boolean {
        val biometricManager = BiometricManager.from(context)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            biometricManager.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            ) == BiometricManager.BIOMETRIC_SUCCESS
        } else {
            val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
            keyguard?.isDeviceSecure == true
        }
    }

    /**
     * Authenticates with Android BiometricPrompt allowing fallback to the device's system
     * credential (PIN / Pattern / Password) where supported by Android.
     */
    fun authenticateWithDeviceCredentialFallback(
        activity: FragmentActivity,
        title: String = "Verify Device Identity",
        subtitle: String = "Use biometrics or your device screen lock to continue",
        onSuccess: () -> Unit,
        onError: (errorCode: Int, errString: CharSequence) -> Unit = { _, _ -> },
        onFailed: () -> Unit = {}
    ): BiometricPrompt? {
        if (activity.isFinishing ||
            activity.isDestroyed ||
            activity.supportFragmentManager.isStateSaved ||
            !activity.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
        ) {
            return null
        }

        if (!isDeviceCredentialAvailable(activity)) {
            onError(BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL, "No screen lock or biometric enrolled on this device.")
            return null
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val promptBuilder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            promptBuilder.setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
        } else {
            @Suppress("DEPRECATION")
            promptBuilder.setDeviceCredentialAllowed(true)
        }

        val promptInfo = promptBuilder.build()

        return try {
            val prompt = BiometricPrompt(
                activity,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        super.onAuthenticationSucceeded(result)
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            onSuccess()
                        }
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        super.onAuthenticationError(errorCode, errString)
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            onError(errorCode, errString)
                        }
                    }

                    override fun onAuthenticationFailed() {
                        super.onAuthenticationFailed()
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            onFailed()
                        }
                    }
                }
            )
            prompt.authenticate(promptInfo)
            prompt
        } catch (e: Exception) {
            if (!activity.isFinishing && !activity.isDestroyed) {
                onError(BiometricPrompt.ERROR_UNABLE_TO_PROCESS, e.localizedMessage ?: "Failed to start device credential prompt")
            }
            null
        }
    }
}
