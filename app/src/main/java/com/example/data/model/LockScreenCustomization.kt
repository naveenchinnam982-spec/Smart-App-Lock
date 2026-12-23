package com.example.data.model

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.example.R
import org.json.JSONObject
import java.io.File
import kotlin.math.max
import kotlin.math.min

enum class WallpaperMode(val displayName: String, val description: String) {
    GLOBAL("Global Wallpaper", "Use the same background for every protected app"),
    INDIVIDUAL("Individual App Wallpapers", "Assign unique personal photos to specific apps")
}

enum class DefaultWallpaperOption(
    val displayName: String,
    @DrawableRes val drawableRes: Int?
) {
    OBSIDIAN_GOLD("Obsidian Gold", R.drawable.img_wallpaper_obsidian_gold_1797081525745),
    MIDNIGHT_AURORA("Midnight Aurora", R.drawable.img_wallpaper_midnight_aurora_1797081526241),
    EMERALD_VELVET("Emerald Velvet", R.drawable.img_wallpaper_emerald_velvet_1797081546669),
    ROYAL_PRISM("Royal Prism", R.drawable.img_wallpaper_royal_prism_1797081526734),
    THEME_GRADIENT("Pure Theme Gradient", null)
}

enum class ClockStyle(val displayName: String, val subtitle: String) {
    MODERN_LARGE("Modern Flagship", "Bold geometric 12h clock"),
    MINIMAL_COMPACT("Minimal Slim", "Refined compact lock header"),
    EDITORIAL_STACKED("Editorial Stacked", "Two-line luxury hour & minute"),
    MONO_DIGITAL("Precision Mono", "Crisp monospaced chronograph")
}

enum class KeypadStyle(val displayName: String) {
    GLASS_CIRCLE("Glass Circle"),
    FROSTED_ROUNDED("Frosted Squircle"),
    OUTLINED_MINIMAL("Outlined Halo"),
    SOLID_ELEVATED("Solid Pill")
}

enum class FingerprintStyle(val displayName: String) {
    PULSING_HALO("Pulsing Halo"),
    NEON_RING("Glowing Ring"),
    GLASS_BADGE("Glass Pill"),
    MINIMAL_ICON("Minimal Sensor")
}

enum class DpFrameStyle(val displayName: String) {
    GLOW_RING("Glowing Halo"),
    DOUBLE_BORDER("Double Ring"),
    MINIMAL_RING("Minimal Thin"),
    SOFT_SHADOW("Frosted Glass"),
    NONE("Borderless")
}

enum class AnimationIntensity(val displayName: String, val multiplier: Float) {
    OFF("Off", 0f),
    SUBTLE("Subtle", 0.65f),
    EXPRESSIVE("Smooth", 1.0f)
}

enum class LockColorTarget(val displayName: String, val description: String) {
    BACKGROUND("Background Overlay", "Base backdrop tint behind wallpaper or gradients"),
    ACCENT("Accent Colour", "Highlights, active focus rings & shield glow"),
    PIN_INDICATOR("PIN Dots", "Active PIN indicator dots & fill glow"),
    KEYPAD_BACKGROUND("Keypad Glass Surface", "Translucent fill behind numeric keys"),
    KEYPAD_BORDER("Keypad Borders", "Hairline rim & focus glow around keys"),
    TEXT("Keypad & Prompt Text", "Numbers, app name & instruction text"),
    FINGERPRINT("Fingerprint Button", "Biometric sensor icon & halo ring"),
    CLOCK("Clock & Date", "Digital clock numerals and calendar date"),
    BUTTON("Unlock Button", "Confirm/Unlock button & primary actions"),
    DP_BORDER("Profile Picture Border", "Circular DP frame ring & soft glow")
}

/**
 * Curated luxury colour themes for the App Lock screen.
 */
enum class LockThemePreset(
    val displayName: String,
    val backgroundColor: Long,
    val accentColor: Long,
    val pinIndicatorColor: Long,
    val keypadBackgroundColor: Long,
    val keypadBorderColor: Long,
    val fingerprintColor: Long,
    val clockColor: Long,
    val buttonColor: Long,
    val textColor: Long,
    val dpBorderColor: Long,
    val recommendedWallpaper: DefaultWallpaperOption
) {
    AMOLED_GOLD(
        displayName = "Aurora Twilight",
        backgroundColor = 0xFF14183D,
        accentColor = 0xFF38BDF8,
        pinIndicatorColor = 0xFFFFFFFF,
        keypadBackgroundColor = 0x26FFFFFF,
        keypadBorderColor = 0x45FFFFFF,
        fingerprintColor = 0xFF7DD3FC,
        clockColor = 0xFFFFFFFF,
        buttonColor = 0xFF6366F1,
        textColor = 0xFFFFFFFF,
        dpBorderColor = 0xCCFFFFFF,
        recommendedWallpaper = DefaultWallpaperOption.THEME_GRADIENT
    ),
    LUXURY_GOLD(
        displayName = "Luxury Gold",
        backgroundColor = 0xFF0E0B07,
        accentColor = 0xFFF5C85B,
        pinIndicatorColor = 0xFFFFDC85,
        keypadBackgroundColor = 0x332B2112,
        keypadBorderColor = 0x70F5C85B,
        fingerprintColor = 0xFFF5C85B,
        clockColor = 0xFFFFF8E6,
        buttonColor = 0xFFD9A22B,
        textColor = 0xFFFFF7E5,
        dpBorderColor = 0xFFF5C85B,
        recommendedWallpaper = DefaultWallpaperOption.OBSIDIAN_GOLD
    ),
    MIDNIGHT_BLUE(
        displayName = "Midnight Blue",
        backgroundColor = 0xFF071124,
        accentColor = 0xFF56CCF2,
        pinIndicatorColor = 0xFF72D8FF,
        keypadBackgroundColor = 0x33102446,
        keypadBorderColor = 0x5556CCF2,
        fingerprintColor = 0xFF56CCF2,
        clockColor = 0xFFF0F7FF,
        buttonColor = 0xFF3B82F6,
        textColor = 0xFFEAF3FF,
        dpBorderColor = 0xFF56CCF2,
        recommendedWallpaper = DefaultWallpaperOption.MIDNIGHT_AURORA
    ),
    BLUE_SILVER(
        displayName = "Blue and Silver",
        backgroundColor = 0xFF0A1426,
        accentColor = 0xFF93C5FD,
        pinIndicatorColor = 0xFFE2E8F0,
        keypadBackgroundColor = 0x331B2A44,
        keypadBorderColor = 0x66CBD5E1,
        fingerprintColor = 0xFF93C5FD,
        clockColor = 0xFFF8FAFC,
        buttonColor = 0xFF60A5FA,
        textColor = 0xFFF1F5F9,
        dpBorderColor = 0xFFCBD5E1,
        recommendedWallpaper = DefaultWallpaperOption.MIDNIGHT_AURORA
    ),
    ROYAL_PURPLE(
        displayName = "Royal Purple",
        backgroundColor = 0xFF140926,
        accentColor = 0xFFC084FC,
        pinIndicatorColor = 0xFFD8B4FE,
        keypadBackgroundColor = 0x332B144D,
        keypadBorderColor = 0x5CC084FC,
        fingerprintColor = 0xFFC084FC,
        clockColor = 0xFFF8F2FF,
        buttonColor = 0xFF9333EA,
        textColor = 0xFFF5EEFF,
        dpBorderColor = 0xFFC084FC,
        recommendedWallpaper = DefaultWallpaperOption.ROYAL_PRISM
    ),
    OCEAN_BLUE(
        displayName = "Ocean Blue",
        backgroundColor = 0xFF041C2C,
        accentColor = 0xFF22D3EE,
        pinIndicatorColor = 0xFF67E8F9,
        keypadBackgroundColor = 0x330B354E,
        keypadBorderColor = 0x5522D3EE,
        fingerprintColor = 0xFF22D3EE,
        clockColor = 0xFFECFEFF,
        buttonColor = 0xFF0891B2,
        textColor = 0xFFE6FAFD,
        dpBorderColor = 0xFF22D3EE,
        recommendedWallpaper = DefaultWallpaperOption.MIDNIGHT_AURORA
    ),
    EMERALD_GREEN(
        displayName = "Emerald Green",
        backgroundColor = 0xFF041B15,
        accentColor = 0xFF34D399,
        pinIndicatorColor = 0xFF6EE7B7,
        keypadBackgroundColor = 0x330B3328,
        keypadBorderColor = 0x5534D399,
        fingerprintColor = 0xFF34D399,
        clockColor = 0xFFECFDF5,
        buttonColor = 0xFF10B981,
        textColor = 0xFFE8FCF3,
        dpBorderColor = 0xFF34D399,
        recommendedWallpaper = DefaultWallpaperOption.EMERALD_VELVET
    ),
    ROSE_GOLD(
        displayName = "Rose Gold",
        backgroundColor = 0xFF1B0E14,
        accentColor = 0xFFF2A7B5,
        pinIndicatorColor = 0xFFFBC4CE,
        keypadBackgroundColor = 0x333A1D29,
        keypadBorderColor = 0x5CF2A7B5,
        fingerprintColor = 0xFFF2A7B5,
        clockColor = 0xFFFFF1F4,
        buttonColor = 0xFFE17B93,
        textColor = 0xFFFFEEF2,
        dpBorderColor = 0xFFF2A7B5,
        recommendedWallpaper = DefaultWallpaperOption.ROYAL_PRISM
    ),
    LUXURY_SILVER(
        displayName = "Luxury Silver",
        backgroundColor = 0xFF111318,
        accentColor = 0xFFD4DBE6,
        pinIndicatorColor = 0xFFE8EDF5,
        keypadBackgroundColor = 0x33272C36,
        keypadBorderColor = 0x5CD4DBE6,
        fingerprintColor = 0xFFD4DBE6,
        clockColor = 0xFFF8FAFC,
        buttonColor = 0xFF94A3B8,
        textColor = 0xFFF1F5F9,
        dpBorderColor = 0xFFD4DBE6,
        recommendedWallpaper = DefaultWallpaperOption.THEME_GRADIENT
    ),
    DARK_GRAPHITE(
        displayName = "Graphite Black",
        backgroundColor = 0xFF141619,
        accentColor = 0xFF8AB4F8,
        pinIndicatorColor = 0xFFAECBFF,
        keypadBackgroundColor = 0x3D262A30,
        keypadBorderColor = 0x4DFFFFFF,
        fingerprintColor = 0xFF8AB4F8,
        clockColor = 0xFFF3F4F6,
        buttonColor = 0xFF4F8CF5,
        textColor = 0xFFECEFF4,
        dpBorderColor = 0xFF8AB4F8,
        recommendedWallpaper = DefaultWallpaperOption.THEME_GRADIENT
    ),
    SUNSET_ORANGE(
        displayName = "Sunset Orange",
        backgroundColor = 0xFF1F0E0A,
        accentColor = 0xFFFF8C42,
        pinIndicatorColor = 0xFFFFB27A,
        keypadBackgroundColor = 0x33401D14,
        keypadBorderColor = 0x5CFF8C42,
        fingerprintColor = 0xFFFF8C42,
        clockColor = 0xFFFFF5EE,
        buttonColor = 0xFFF97316,
        textColor = 0xFFFFF2E8,
        dpBorderColor = 0xFFFF8C42,
        recommendedWallpaper = DefaultWallpaperOption.OBSIDIAN_GOLD
    ),
    CYBER_NEON(
        displayName = "Cyber Neon",
        backgroundColor = 0xFF070614,
        accentColor = 0xFF00F5D4,
        pinIndicatorColor = 0xFFFF2E93,
        keypadBackgroundColor = 0x33161436,
        keypadBorderColor = 0x6600F5D4,
        fingerprintColor = 0xFF00F5D4,
        clockColor = 0xFFF0FFFD,
        buttonColor = 0xFF00D4B8,
        textColor = 0xFFEBFFFC,
        dpBorderColor = 0xFF00F5D4,
        recommendedWallpaper = DefaultWallpaperOption.MIDNIGHT_AURORA
    ),
    PURE_WHITE(
        displayName = "Pure White",
        backgroundColor = 0xFFF8FAFC,
        accentColor = 0xFF2563EB,
        pinIndicatorColor = 0xFF1D4ED8,
        keypadBackgroundColor = 0xCCFFFFFF,
        keypadBorderColor = 0x330F172A,
        fingerprintColor = 0xFF2563EB,
        clockColor = 0xFF0F172A,
        buttonColor = 0xFF2563EB,
        textColor = 0xFF0F172A,
        dpBorderColor = 0xFF2563EB,
        recommendedWallpaper = DefaultWallpaperOption.THEME_GRADIENT
    ),
    CUSTOM(
        displayName = "Custom Colour",
        backgroundColor = 0xFF0A0E17,
        accentColor = 0xFFE6C068,
        pinIndicatorColor = 0xFFE6C068,
        keypadBackgroundColor = 0x331E293B,
        keypadBorderColor = 0x55E6C068,
        fingerprintColor = 0xFFE6C068,
        clockColor = 0xFFF8FAFC,
        buttonColor = 0xFFE6C068,
        textColor = 0xFFF8FAFC,
        dpBorderColor = 0xFFE6C068,
        recommendedWallpaper = DefaultWallpaperOption.OBSIDIAN_GOLD
    )
}

data class LockScreenConfig(
    val wallpaperMode: WallpaperMode = WallpaperMode.GLOBAL,
    val globalWallpaperPath: String? = null,
    val defaultWallpaper: DefaultWallpaperOption = DefaultWallpaperOption.THEME_GRADIENT,
    val perAppWallpapers: Map<String, String> = emptyMap(),
    // Strictly separate Profile Picture / DP stored independently from wallpaper
    val profilePhotoPath: String? = null,
    val showProfilePhoto: Boolean = true,
    val dpFrameStyle: DpFrameStyle = DpFrameStyle.GLOW_RING,
    val dpBorderColor: Long = LockThemePreset.AMOLED_GOLD.dpBorderColor,
    val preset: LockThemePreset = LockThemePreset.AMOLED_GOLD,
    val backgroundColor: Long = LockThemePreset.AMOLED_GOLD.backgroundColor,
    val accentColor: Long = LockThemePreset.AMOLED_GOLD.accentColor,
    val pinIndicatorColor: Long = LockThemePreset.AMOLED_GOLD.pinIndicatorColor,
    val keypadBackgroundColor: Long = LockThemePreset.AMOLED_GOLD.keypadBackgroundColor,
    val keypadBorderColor: Long = LockThemePreset.AMOLED_GOLD.keypadBorderColor,
    val fingerprintColor: Long = LockThemePreset.AMOLED_GOLD.fingerprintColor,
    val clockColor: Long = LockThemePreset.AMOLED_GOLD.clockColor,
    val buttonColor: Long = LockThemePreset.AMOLED_GOLD.buttonColor,
    val textColor: Long = LockThemePreset.AMOLED_GOLD.textColor,
    val clockStyle: ClockStyle = ClockStyle.MODERN_LARGE,
    val showClock: Boolean = true,
    val showDate: Boolean = true,
    val keypadStyle: KeypadStyle = KeypadStyle.GLASS_CIRCLE,
    val fingerprintStyle: FingerprintStyle = FingerprintStyle.PULSING_HALO,
    val blurRadiusDp: Float = 0f,
    val backgroundBrightness: Float = 1.0f,
    val overlayDimAlpha: Float = 0.14f,
    val glassTransparency: Float = 0.16f,
    val gradientOverlayEnabled: Boolean = true,
    val animationsEnabled: Boolean = true,
    val animationIntensity: AnimationIntensity = AnimationIntensity.EXPRESSIVE
) {
    /**
     * Resolves the active background wallpaper File for [targetPackage], gracefully falling back
     * from individual app wallpaper -> global wallpaper -> null (default/gradient).
     * Never touches [profilePhotoPath].
     */
    fun resolveActiveWallpaperFile(targetPackage: String?): File? {
        if (wallpaperMode == WallpaperMode.INDIVIDUAL && !targetPackage.isNullOrBlank()) {
            val appPath = perAppWallpapers[targetPackage]
            if (!appPath.isNullOrBlank()) {
                val appFile = File(appPath)
                if (appFile.exists() && appFile.length() > 0L) {
                    return appFile
                }
            }
        }
        val globalPath = globalWallpaperPath
        if (!globalPath.isNullOrBlank()) {
            val globalFile = File(globalPath)
            if (globalFile.exists() && globalFile.length() > 0L) {
                return globalFile
            }
        }
        return null
    }

    /**
     * Resolves the separate circular Profile Picture (DP) file, returning null gracefully if missing.
     * Completely independent of background wallpaper.
     */
    fun resolveProfilePhotoFile(): File? {
        val dpPath = profilePhotoPath ?: return null
        if (dpPath.isBlank()) return null
        val file = File(dpPath)
        return if (file.exists() && file.length() > 0L) file else null
    }

    fun isLightBackdrop(targetPackage: String?): Boolean {
        val hasImage = resolveActiveWallpaperFile(targetPackage) != null || defaultWallpaper.drawableRes != null
        return !hasImage && Color(backgroundColor).luminance() > 0.55f
    }

    fun getColorForTarget(target: LockColorTarget): Long = when (target) {
        LockColorTarget.BACKGROUND -> backgroundColor
        LockColorTarget.ACCENT -> accentColor
        LockColorTarget.PIN_INDICATOR -> pinIndicatorColor
        LockColorTarget.KEYPAD_BACKGROUND -> keypadBackgroundColor
        LockColorTarget.KEYPAD_BORDER -> keypadBorderColor
        LockColorTarget.FINGERPRINT -> fingerprintColor
        LockColorTarget.CLOCK -> clockColor
        LockColorTarget.BUTTON -> buttonColor
        LockColorTarget.TEXT -> textColor
        LockColorTarget.DP_BORDER -> dpBorderColor
    }

    fun withColorForTarget(target: LockColorTarget, argb: Long): LockScreenConfig {
        val updated = when (target) {
            LockColorTarget.BACKGROUND -> copy(backgroundColor = argb)
            LockColorTarget.ACCENT -> copy(accentColor = argb)
            LockColorTarget.PIN_INDICATOR -> copy(pinIndicatorColor = argb)
            LockColorTarget.KEYPAD_BACKGROUND -> copy(keypadBackgroundColor = argb)
            LockColorTarget.KEYPAD_BORDER -> copy(keypadBorderColor = argb)
            LockColorTarget.FINGERPRINT -> copy(fingerprintColor = argb)
            LockColorTarget.CLOCK -> copy(clockColor = argb)
            LockColorTarget.BUTTON -> copy(buttonColor = argb)
            LockColorTarget.TEXT -> copy(textColor = argb)
            LockColorTarget.DP_BORDER -> copy(dpBorderColor = argb)
        }
        return updated.copy(preset = LockThemePreset.CUSTOM)
    }

    fun withPreset(newPreset: LockThemePreset, applyRecommendedWallpaper: Boolean = false): LockScreenConfig {
        return copy(
            preset = newPreset,
            backgroundColor = newPreset.backgroundColor,
            accentColor = newPreset.accentColor,
            pinIndicatorColor = newPreset.pinIndicatorColor,
            keypadBackgroundColor = newPreset.keypadBackgroundColor,
            keypadBorderColor = newPreset.keypadBorderColor,
            fingerprintColor = newPreset.fingerprintColor,
            clockColor = newPreset.clockColor,
            buttonColor = newPreset.buttonColor,
            textColor = newPreset.textColor,
            dpBorderColor = newPreset.dpBorderColor,
            defaultWallpaper = if (applyRecommendedWallpaper && globalWallpaperPath == null) {
                newPreset.recommendedWallpaper
            } else {
                defaultWallpaper
            },
            overlayDimAlpha = if (newPreset == LockThemePreset.PURE_WHITE && globalWallpaperPath == null && defaultWallpaper.drawableRes == null) {
                0.08f
            } else {
                overlayDimAlpha.coerceAtLeast(0.24f)
            }
        )
    }

    fun effectiveAnimationsEnabled(): Boolean =
        animationsEnabled && animationIntensity != AnimationIntensity.OFF

    fun toJsonString(): String {
        val obj = JSONObject()
        obj.put("wallpaperMode", wallpaperMode.name)
        if (globalWallpaperPath != null) obj.put("globalWallpaperPath", globalWallpaperPath)
        obj.put("defaultWallpaper", defaultWallpaper.name)
        val perAppObj = JSONObject()
        perAppWallpapers.forEach { (pkg, path) -> perAppObj.put(pkg, path) }
        obj.put("perAppWallpapers", perAppObj)
        if (profilePhotoPath != null) obj.put("profilePhotoPath", profilePhotoPath)
        obj.put("showProfilePhoto", showProfilePhoto)
        obj.put("dpFrameStyle", dpFrameStyle.name)
        obj.put("dpBorderColor", dpBorderColor)
        obj.put("preset", preset.name)
        obj.put("backgroundColor", backgroundColor)
        obj.put("accentColor", accentColor)
        obj.put("pinIndicatorColor", pinIndicatorColor)
        obj.put("keypadBackgroundColor", keypadBackgroundColor)
        obj.put("keypadBorderColor", keypadBorderColor)
        obj.put("fingerprintColor", fingerprintColor)
        obj.put("clockColor", clockColor)
        obj.put("buttonColor", buttonColor)
        obj.put("textColor", textColor)
        obj.put("clockStyle", clockStyle.name)
        obj.put("showClock", showClock)
        obj.put("showDate", showDate)
        obj.put("keypadStyle", keypadStyle.name)
        obj.put("fingerprintStyle", fingerprintStyle.name)
        obj.put("blurRadiusDp", blurRadiusDp.toDouble())
        obj.put("backgroundBrightness", backgroundBrightness.toDouble())
        obj.put("overlayDimAlpha", overlayDimAlpha.toDouble())
        obj.put("glassTransparency", glassTransparency.toDouble())
        obj.put("gradientOverlayEnabled", gradientOverlayEnabled)
        obj.put("animationsEnabled", animationsEnabled)
        obj.put("animationIntensity", animationIntensity.name)
        return obj.toString()
    }

    companion object {
        val DEFAULT = LockScreenConfig()

        fun fromJsonString(raw: String?): LockScreenConfig {
            if (raw.isNullOrBlank()) return DEFAULT
            return try {
                val obj = JSONObject(raw)
                val perAppMap = mutableMapOf<String, String>()
                val perAppObj = obj.optJSONObject("perAppWallpapers")
                if (perAppObj != null) {
                    val keys = perAppObj.keys()
                    while (keys.hasNext()) {
                        val pkg = keys.next()
                        val path = perAppObj.optString(pkg, "")
                        if (pkg.isNotBlank() && path.isNotBlank()) {
                            perAppMap[pkg] = path
                        }
                    }
                }
                val presetVal = enumOrDefault(obj.optString("preset"), LockThemePreset.AMOLED_GOLD)
                val animEnabled = obj.optBoolean("animationsEnabled", true)
                val animIntensity = enumOrDefault(
                    obj.optString("animationIntensity"),
                    if (animEnabled) AnimationIntensity.EXPRESSIVE else AnimationIntensity.OFF
                )
                LockScreenConfig(
                    wallpaperMode = enumOrDefault(obj.optString("wallpaperMode"), WallpaperMode.GLOBAL),
                    globalWallpaperPath = obj.optString("globalWallpaperPath", "").takeIf { it.isNotBlank() },
                    defaultWallpaper = enumOrDefault(obj.optString("defaultWallpaper"), DefaultWallpaperOption.OBSIDIAN_GOLD),
                    perAppWallpapers = perAppMap,
                    profilePhotoPath = obj.optString("profilePhotoPath", "").takeIf { it.isNotBlank() },
                    showProfilePhoto = obj.optBoolean("showProfilePhoto", true),
                    dpFrameStyle = enumOrDefault(obj.optString("dpFrameStyle"), DpFrameStyle.GLOW_RING),
                    dpBorderColor = obj.optLong("dpBorderColor", presetVal.dpBorderColor),
                    preset = presetVal,
                    backgroundColor = obj.optLong("backgroundColor", presetVal.backgroundColor),
                    accentColor = obj.optLong("accentColor", presetVal.accentColor),
                    pinIndicatorColor = obj.optLong("pinIndicatorColor", presetVal.pinIndicatorColor),
                    keypadBackgroundColor = obj.optLong("keypadBackgroundColor", presetVal.keypadBackgroundColor),
                    keypadBorderColor = obj.optLong("keypadBorderColor", presetVal.keypadBorderColor),
                    fingerprintColor = obj.optLong("fingerprintColor", presetVal.fingerprintColor),
                    clockColor = obj.optLong("clockColor", presetVal.clockColor),
                    buttonColor = obj.optLong("buttonColor", presetVal.buttonColor),
                    textColor = obj.optLong("textColor", presetVal.textColor),
                    clockStyle = enumOrDefault(obj.optString("clockStyle"), ClockStyle.MODERN_LARGE),
                    showClock = obj.optBoolean("showClock", true),
                    showDate = obj.optBoolean("showDate", true),
                    keypadStyle = enumOrDefault(obj.optString("keypadStyle"), KeypadStyle.GLASS_CIRCLE),
                    fingerprintStyle = enumOrDefault(obj.optString("fingerprintStyle"), FingerprintStyle.PULSING_HALO),
                    blurRadiusDp = obj.optDouble("blurRadiusDp", 0.0).toFloat().coerceIn(0f, 24f),
                    backgroundBrightness = obj.optDouble("backgroundBrightness", 1.0).toFloat().coerceIn(0.45f, 1.45f),
                    overlayDimAlpha = obj.optDouble("overlayDimAlpha", 0.34).toFloat().coerceIn(0f, 0.75f),
                    glassTransparency = obj.optDouble("glassTransparency", 0.18).toFloat().coerceIn(0.05f, 0.55f),
                    gradientOverlayEnabled = obj.optBoolean("gradientOverlayEnabled", true),
                    animationsEnabled = animEnabled,
                    animationIntensity = animIntensity
                )
            } catch (_: Exception) {
                DEFAULT
            }
        }

        private inline fun <reified T : Enum<T>> enumOrDefault(name: String?, fallback: T): T {
            if (name.isNullOrBlank()) return fallback
            return try {
                enumValueOf<T>(name)
            } catch (_: Exception) {
                fallback
            }
        }

        fun contrastRatio(foreground: Color, background: Color): Float {
            val l1 = foreground.luminance()
            val l2 = background.luminance()
            val lighter = max(l1, l2)
            val darker = min(l1, l2)
            return ((lighter + 0.05f) / (darker + 0.05f))
        }

        fun ensureReadableOn(preferred: Color, backdrop: Color, minRatio: Float = 3.2f): Color {
            if (contrastRatio(preferred, backdrop) >= minRatio) return preferred
            return if (backdrop.luminance() > 0.5f) Color(0xFF0F172A) else Color(0xFFF8FAFC)
        }
    }
}
