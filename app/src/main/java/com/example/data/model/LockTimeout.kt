package com.example.data.model

enum class LockTimeout(val millis: Long, val displayName: String, val description: String) {
    IMMEDIATELY(0L, "Lock immediately", "Apps lock as soon as you exit them"),
    SECONDS_30(30_000L, "After 30 seconds", "Keeps unlocked for 30 seconds after switching apps"),
    MINUTE_1(60_000L, "After 1 minute", "Keeps unlocked for 1 minute after switching apps"),
    MINUTES_5(300_000L, "After 5 minutes", "Keeps unlocked for 5 minutes after switching apps"),
    SCREEN_OFF(-1L, "After screen is turned off", "Stays unlocked until device screen turns off");

    companion object {
        fun fromName(name: String?): LockTimeout {
            return entries.firstOrNull { it.name == name } ?: IMMEDIATELY
        }
    }
}
