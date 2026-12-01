package com.example.data.model

/**
 * Remote update configuration manifest representation.
 * Allows administrators and developers to publish updates, define changelog,
 * mark updates as optional or mandatory, and provide direct APK download / Play Store URLs.
 */
data class UpdateManifest(
    val versionCode: Int,
    val versionName: String,
    val minSupportedVersionCode: Int = 1,
    val releaseDate: String = "November 2026",
    val title: String = "New Update Available!",
    val description: String = "A new version of App Lock is ready with improved security and new features.",
    val releaseNotes: List<String> = emptyList(),
    val isMandatory: Boolean = false,
    val downloadUrl: String = "",
    val playStoreUrl: String = "market://details?id=com.aistudio.applock.xqvz",
    val apkSizeBytes: Long = 14_850_000L,
    val apkSha256: String? = null,
    val isPublished: Boolean = true
) {
    val formattedSize: String
        get() {
            val mb = apkSizeBytes / (1024.0 * 1024.0)
            return String.format("%.1f MB", mb)
        }
}

/**
 * Three distinct update scenarios defined in requirements:
 * - NONE: Installed version is up to date (Scenario C)
 * - OPTIONAL: Normal update with 'Update Now' and 'Remind Me Later' (Scenario A)
 * - MANDATORY: Critical update requiring installation before continuing (Scenario B)
 */
enum class UpdateScenario {
    NONE,
    OPTIONAL,
    MANDATORY
}

/**
 * Result of checking remote version service.
 */
data class UpdateCheckResult(
    val scenario: UpdateScenario,
    val manifest: UpdateManifest?,
    val currentVersionCode: Int,
    val currentVersionName: String,
    val isSnoozed: Boolean = false,
    val errorMessage: String? = null
)
