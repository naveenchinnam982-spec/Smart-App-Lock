package com.example.data.model

enum class AuthMethod(val displayName: String, val description: String) {
    PIN("PIN Only", "Unlock using 4-digit security PIN"),
    PATTERN("Pattern Only", "Unlock by drawing a 3x3 security pattern"),
    BIOMETRIC_PIN("Biometric + PIN", "Quick fingerprint/face with PIN backup"),
    BIOMETRIC_PATTERN("Biometric + Pattern", "Quick fingerprint/face with Pattern backup");

    companion object {
        fun fromName(name: String?): AuthMethod {
            return entries.firstOrNull { it.name == name } ?: BIOMETRIC_PIN
        }
    }
}
