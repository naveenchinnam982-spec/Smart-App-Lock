package com.example.utils

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager

object PackageUtils {

    // Critical system packages that must NEVER be locked to prevent bricking or locking out the user
    private val CRITICAL_SYSTEM_PACKAGES = setOf(
        "com.android.settings",
        "com.android.systemui",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.google.android.permissioncontroller",
        "com.android.permissioncontroller",
        "com.android.phone",
        "com.android.server.telecom"
    )

    fun isCriticalSystemPackage(context: Context, packageName: String): Boolean {
        // Protect own package
        if (packageName == context.packageName) return true

        // Known critical system components
        if (CRITICAL_SYSTEM_PACKAGES.contains(packageName)) return true

        // Check if package is the default Home / Launcher app
        val launcherPackage = getDefaultLauncherPackage(context)
        if (launcherPackage != null && launcherPackage == packageName) {
            return true
        }

        return false
    }

    fun getDefaultLauncherPackage(context: Context): String? {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
        }
        val resolveInfo = context.packageManager.resolveActivity(
            intent,
            PackageManager.MATCH_DEFAULT_ONLY
        )
        return resolveInfo?.activityInfo?.packageName
    }

    fun categorizeApp(packageName: String, appInfo: ApplicationInfo): String {
        val pkg = packageName.lowercase()
        return when {
            // UPI & Banking (PhonePe, GPay, Paytm, BHIM, CRED, YONO, HDFC, ICICI, Axis, Kotak, Groww, Zerodha, etc.)
            pkg.contains("phonepe") || pkg.contains("paisa") || pkg.contains("paytm") ||
                    pkg.contains("upiapp") || pkg.contains("dreamplug") || pkg.contains("sbi") ||
                    pkg.contains("hdfc") || pkg.contains("icici") || pkg.contains("axis") ||
                    pkg.contains("kotak") || pkg.contains("groww") || pkg.contains("zerodha") ||
                    pkg.contains("bank") || pkg.contains("pay") || pkg.contains("wallet") ||
                    pkg.contains("crypto") || pkg.contains("finance") || pkg.contains("bhim") ||
                    pkg.contains("navi") || pkg.contains("angel") -> "Finance"

            // Messaging & Social
            pkg.contains("whatsapp") || pkg.contains("telegram") || pkg.contains("messenger") ||
                    pkg.contains("signal") || pkg.contains("viber") || pkg.contains("chat") -> "Messaging"

            pkg.contains("instagram") || pkg.contains("facebook") || pkg.contains("twitter") ||
                    pkg.contains("tiktok") || pkg.contains("snapchat") || pkg.contains("reddit") ||
                    pkg.contains("linkedin") || pkg.contains("threads") || pkg.contains("sharechat") ||
                    pkg.contains("discord") -> "Social"

            // Popular Games (Free Fire, BGMI, Call of Duty, etc.)
            pkg.contains("freefire") || pkg.contains("pubg") || pkg.contains("imobile") && pkg.contains("pubg") ||
                    pkg.contains("callofduty") || pkg.contains("ludo") || pkg.contains("subwaysurf") ||
                    pkg.contains("candycrush") || pkg.contains("clash") || pkg.contains("game") -> "Games"

            // Photos & Media
            pkg.contains("gallery") || pkg.contains("photos") || pkg.contains("camera") ||
                    pkg.contains("video") || pkg.contains("youtube") || pkg.contains("netflix") ||
                    pkg.contains("spotify") || pkg.contains("hotstar") || pkg.contains("jiocinema") ||
                    pkg.contains("primevideo") || pkg.contains("music") -> "Media"

            // Browsers
            pkg.contains("chrome") || pkg.contains("browser") || pkg.contains("firefox") ||
                    pkg.contains("opera") || pkg.contains("edge") -> "Browser"

            (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 -> "System"

            else -> "Apps"
        }
    }

    /**
     * Determines if an application handles sensitive personal data (UPI, chats, gallery, social).
     */
    fun isRecommendedPrivacyApp(packageName: String): Boolean {
        val pkg = packageName.lowercase()
        return pkg.contains("whatsapp") || pkg.contains("instagram") || pkg.contains("phonepe") ||
                pkg.contains("paisa") || pkg.contains("paytm") || pkg.contains("gallery") ||
                pkg.contains("photos") || pkg.contains("snapchat") || pkg.contains("telegram") ||
                pkg.contains("bhim") || pkg.contains("sbi") || pkg.contains("hdfc") ||
                pkg.contains("icici") || pkg.contains("cred") || pkg.contains("groww") ||
                pkg.contains("freefire") || pkg.contains("messages") || pkg.contains("facebook")
    }
}
