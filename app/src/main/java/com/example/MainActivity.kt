package com.example

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.data.local.AppLockPreferences
import com.example.data.model.AuthMethod
import com.example.data.repository.AppRepository
import com.example.security.BiometricHelper
import com.example.security.SecurityManager
import com.example.service.AppMonitorService
import com.example.ui.LockActivity
import com.example.ui.screens.AppAuthGateScreen
import com.example.ui.screens.AppListScreen
import com.example.ui.screens.CreatePatternScreen
import com.example.ui.screens.CreatePinScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.GuestModeScreen
import com.example.ui.screens.LockScreenCustomizationScreen
import com.example.ui.screens.NotificationPrivacyScreen
import com.example.ui.screens.PermissionScreen
import com.example.ui.screens.PrivacyCenterScreen
import com.example.ui.screens.SchedulesScreen
import com.example.ui.screens.SecurityHistoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WelcomeScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.utils.PermissionUtils

class MainActivity : FragmentActivity() {

    private lateinit var preferences: AppLockPreferences
    private lateinit var repository: AppRepository
    private lateinit var securityManager: SecurityManager

    private var isSelfUnlocked by mutableStateOf(false)
    private var openStudioPending by mutableStateOf(false)
    private var lastBackgroundTimestamp: Long = 0L

    companion object {
        private const val SELF_RELOCK_GRACE_MS = 15_000L

        /**
         * Temporarily suppresses the 15-second background re-lock gate while the user is
         * choosing a personal photo in the Android system Photo Picker.
         */
        @Volatile
        var suppressNextSelfRelock: Boolean = false
    }

    private fun consumeVerifiedStudioHandoff() {
        if (LockActivity.verifiedOpenStudioAfterUnlock && preferences.isSetupCompleted()) {
            LockActivity.verifiedOpenStudioAfterUnlock = false
            isSelfUnlocked = true
            openStudioPending = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        preferences = AppLockPreferences.getInstance(this)
        repository = AppRepository(this)
        securityManager = SecurityManager(preferences)

        // Fresh install needs onboarding; configured install requires authentication first
        isSelfUnlocked = savedInstanceState?.getBoolean("is_self_unlocked", false)
            ?: !preferences.isSetupCompleted()
        consumeVerifiedStudioHandoff()

        if (preferences.isSetupCompleted() &&
            preferences.isServiceEnabled() &&
            (PermissionUtils.hasUsageAccessPermission(this) || PermissionUtils.isAccessibilityServiceEnabled(this))
        ) {
            AppMonitorService.start(this)
        }

        setContent {
            val themeMode by preferences.themeModeFlow.collectAsState()

            MyApplicationTheme(themeMode = themeMode) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val isSetupCompletedNow = preferences.isSetupCompleted()
                    val requiresGate = isSetupCompletedNow && !isSelfUnlocked

                    if (requiresGate) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        AppAuthGateScreen(
                            activity = this@MainActivity,
                            preferences = preferences,
                            securityManager = securityManager,
                            onAuthenticated = {
                                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                                isSelfUnlocked = true
                            }
                        )
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        val navController = rememberNavController()
                        val startDestination = remember(isSetupCompletedNow) {
                            if (isSetupCompletedNow) "dashboard" else "welcome"
                        }

                        LaunchedEffect(openStudioPending) {
                            if (openStudioPending && isSetupCompletedNow) {
                                openStudioPending = false
                                navController.navigate("lock_customization") {
                                    launchSingleTop = true
                                }
                            }
                        }

                        NavHost(
                            navController = navController,
                            startDestination = startDestination
                        ) {
                            composable("welcome") {
                                WelcomeScreen(
                                    onGetStartedClick = {
                                        navController.navigate("create_pin")
                                    }
                                )
                            }

                            composable("create_pin") {
                                CreatePinScreen(
                                    onPinCreated = { pin ->
                                        if (securityManager.createAndSavePin(pin)) {
                                            val bioReady = BiometricHelper.isBiometricAvailable(this@MainActivity)
                                            preferences.setBiometricEnabled(bioReady)
                                            preferences.setAuthMethod(
                                                if (bioReady) AuthMethod.BIOMETRIC_PIN else AuthMethod.PIN
                                            )
                                            preferences.setSetupCompleted(true)
                                            isSelfUnlocked = true
                                            navController.navigate("permission_setup") {
                                                popUpTo("welcome") { inclusive = true }
                                            }
                                        }
                                    }
                                )
                            }

                            composable("create_pattern") {
                                CreatePatternScreen(
                                    onPatternCreated = { pattern ->
                                        if (securityManager.createAndSavePattern(pattern)) {
                                            val useBio = preferences.isBiometricEnabled() &&
                                                BiometricHelper.isBiometricAvailable(this@MainActivity)
                                            preferences.setAuthMethod(
                                                if (useBio) AuthMethod.BIOMETRIC_PATTERN else AuthMethod.PATTERN
                                            )
                                            navController.popBackStack()
                                        }
                                    },
                                    onCancel = {
                                        navController.popBackStack()
                                    }
                                )
                            }

                            composable("permission_setup") {
                                PermissionScreen(
                                    onContinueToDashboard = {
                                        if (preferences.isServiceEnabled() &&
                                            (PermissionUtils.hasUsageAccessPermission(this@MainActivity) ||
                                                PermissionUtils.isAccessibilityServiceEnabled(this@MainActivity))
                                        ) {
                                            AppMonitorService.start(this@MainActivity)
                                        }
                                        navController.navigate("dashboard") {
                                            popUpTo("permission_setup") { inclusive = true }
                                        }
                                    }
                                )
                            }

                            composable("dashboard") {
                                DashboardScreen(
                                    repository = repository,
                                    onNavigateToAddApps = { navController.navigate("app_list") },
                                    onNavigateToSettings = { navController.navigate("settings") },
                                    onNavigateToPermissions = { navController.navigate("permission_setup") },
                                    onNavigateToHistory = { navController.navigate("history") },
                                    onNavigateToSchedules = { navController.navigate("schedules") },
                                    onNavigateToGuestMode = { navController.navigate("guest_mode") },
                                    onNavigateToPrivacyCenter = { navController.navigate("privacy_center") },
                                    onNavigateToNotificationPrivacy = { navController.navigate("notification_privacy") },
                                    onNavigateToLockCustomization = { navController.navigate("lock_customization") }
                                )
                            }

                            composable("app_list") {
                                AppListScreen(
                                    repository = repository,
                                    onNavigateBack = { navController.popBackStack() }
                                )
                            }

                            composable("settings") {
                                SettingsScreen(
                                    repository = repository,
                                    securityManager = securityManager,
                                    onNavigateBack = { navController.popBackStack() },
                                    onNavigateToAppList = { navController.navigate("app_list") },
                                    onNavigateToCreatePattern = { navController.navigate("create_pattern") },
                                    onNavigateToLockCustomization = { navController.navigate("lock_customization") },
                                    onResetCompleted = {
                                        AppMonitorService.stop(this@MainActivity)
                                        isSelfUnlocked = true
                                        navController.navigate("welcome") {
                                            popUpTo(0) { inclusive = true }
                                        }
                                    }
                                )
                            }

                            composable("history") {
                                SecurityHistoryScreen(
                                    repository = repository,
                                    onNavigateBack = { navController.popBackStack() }
                                )
                            }

                            composable("schedules") {
                                SchedulesScreen(
                                    repository = repository,
                                    onNavigateBack = { navController.popBackStack() }
                                )
                            }

                            composable("guest_mode") {
                                GuestModeScreen(
                                    repository = repository,
                                    onNavigateBack = { navController.popBackStack() }
                                )
                            }

                            composable("privacy_center") {
                                PrivacyCenterScreen(
                                    onNavigateBack = { navController.popBackStack() }
                                )
                            }

                            composable("notification_privacy") {
                                NotificationPrivacyScreen(
                                    repository = repository,
                                    onNavigateBack = { navController.popBackStack() }
                                )
                            }

                            composable("lock_customization") {
                                LockScreenCustomizationScreen(
                                    repository = repository,
                                    securityManager = securityManager,
                                    onNavigateBack = { navController.popBackStack() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("is_self_unlocked", isSelfUnlocked)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && preferences.isSetupCompleted()) {
            lastBackgroundTimestamp = android.os.SystemClock.elapsedRealtime()
        }
    }

    override fun onStart() {
        super.onStart()
        if (suppressNextSelfRelock) {
            suppressNextSelfRelock = false
            lastBackgroundTimestamp = 0L
            return
        }
        if (preferences.isSetupCompleted() && lastBackgroundTimestamp > 0L) {
            val awayMs = android.os.SystemClock.elapsedRealtime() - lastBackgroundTimestamp
            if (awayMs >= SELF_RELOCK_GRACE_MS) {
                isSelfUnlocked = false
            }
            lastBackgroundTimestamp = 0L
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeVerifiedStudioHandoff()
    }

    override fun onResume() {
        super.onResume()
        consumeVerifiedStudioHandoff()
        if (preferences.isSetupCompleted() &&
            preferences.isServiceEnabled() &&
            (PermissionUtils.hasUsageAccessPermission(this) || PermissionUtils.isAccessibilityServiceEnabled(this))
        ) {
            AppMonitorService.start(this)
        }
    }
}
