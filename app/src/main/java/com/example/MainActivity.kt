package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.data.local.AppLockPreferences
import com.example.data.model.AuthMethod
import com.example.data.repository.AppRepository
import com.example.security.SecurityManager
import com.example.service.AppMonitorService
import com.example.ui.screens.AppListScreen
import com.example.ui.screens.CreatePatternScreen
import com.example.ui.screens.CreatePinScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.GuestModeScreen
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        preferences = AppLockPreferences.getInstance(this)
        repository = AppRepository(this)
        securityManager = SecurityManager(preferences)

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
                    val navController = rememberNavController()

                    val isSetupCompleted = remember { preferences.isSetupCompleted() }
                    val startDestination = if (isSetupCompleted) {
                        "dashboard"
                    } else {
                        "welcome"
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
                                    securityManager.createAndSavePin(pin)
                                    preferences.setSetupCompleted(true)
                                    navController.navigate("permission_setup") {
                                        popUpTo("welcome") { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable("create_pattern") {
                            CreatePatternScreen(
                                onPatternCreated = { pattern ->
                                    securityManager.createAndSavePattern(pattern)
                                    preferences.setAuthMethod(AuthMethod.PATTERN)
                                    navController.popBackStack()
                                },
                                onCancel = {
                                    navController.popBackStack()
                                }
                            )
                        }

                        composable("permission_setup") {
                            PermissionScreen(
                                onContinueToDashboard = {
                                    if (preferences.isServiceEnabled()) {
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
                                onNavigateToNotificationPrivacy = { navController.navigate("notification_privacy") }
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
                                onResetCompleted = {
                                    AppMonitorService.stop(this@MainActivity)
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
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (preferences.isSetupCompleted() &&
            preferences.isServiceEnabled() &&
            (PermissionUtils.hasUsageAccessPermission(this) || PermissionUtils.isAccessibilityServiceEnabled(this))
        ) {
            AppMonitorService.start(this)
        }
    }
}
