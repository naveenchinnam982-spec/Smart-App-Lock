package com.example.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import com.example.MainActivity
import com.example.service.AppMonitorService
import com.example.ui.screens.PermissionScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.utils.PermissionUtils

class PermissionActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val preferences = com.example.data.local.AppLockPreferences.getInstance(this)
        setContent {
            MyApplicationTheme(themeMode = preferences.getThemeMode()) {
                PermissionScreen(
                    onContinueToDashboard = {
                        if (PermissionUtils.areCorePermissionsGranted(this)) {
                            AppMonitorService.start(this)
                        }
                        setResult(Activity.RESULT_OK)
                        // If opened directly as standalone, open MainActivity
                        if (isTaskRoot) {
                            val intent = Intent(this, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            }
                            startActivity(intent)
                        }
                        finish()
                    }
                )
            }
        }
    }
}
