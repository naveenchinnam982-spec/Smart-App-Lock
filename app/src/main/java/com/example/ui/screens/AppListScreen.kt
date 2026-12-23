package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Deselect
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppItem
import com.example.data.repository.AppRepository
import com.example.ui.components.AppItemRow
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.example.service.AppMonitorService
import com.example.service.AppSessionManager
import com.example.utils.PermissionUtils
import android.content.Intent
import com.example.ui.PermissionActivity
import com.example.utils.PackageUtils

enum class AppsTabFilter(val label: String) {
    ALL("ALL"),
    LOCKED("LOCKED"),
    UNLOCKED("UNLOCKED")
}

enum class AppCategoryFilter(val label: String) {
    ALL("All"),
    RECOMMENDED("⭐ Recommended"),
    FINANCE("UPI & Banking"),
    SOCIAL("Social & Chat"),
    MEDIA("Media"),
    GAMES("Games"),
    SYSTEM("System")
}

@Composable
fun AppListScreen(
    repository: AppRepository,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedTab by remember { mutableStateOf(AppsTabFilter.ALL) }
    var selectedCategory by remember { mutableStateOf(AppCategoryFilter.ALL) }
    var isLoading by remember { mutableStateOf(true) }
    var criticalAppWarningShowing by remember { mutableStateOf(false) }
    var selectedAppForDetail by remember { mutableStateOf<AppItem?>(null) }
    var areCorePermissionsGranted by remember {
        mutableStateOf(PermissionUtils.areCorePermissionsGranted(context))
    }

    var appList by remember { mutableStateOf<List<AppItem>>(emptyList()) }
    val packageChangeVersion by AppSessionManager.packageChangeVersionFlow.collectAsState()
    val coroutineScope = rememberCoroutineScope()

    fun loadApps(showSpinner: Boolean = appList.isEmpty()) {
        coroutineScope.launch {
            if (showSpinner) isLoading = true
            val apps = repository.getInstalledApps()
            appList = apps
            isLoading = false
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                areCorePermissionsGranted = PermissionUtils.areCorePermissionsGranted(context)
                loadApps(showSpinner = false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        val localPackageReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                loadApps(showSpinner = false)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_FULLY_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        try {
            ContextCompat.registerReceiver(context, localPackageReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
        } catch (_: Exception) {}

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            try {
                context.unregisterReceiver(localPackageReceiver)
            } catch (_: Exception) {}
        }
    }

    LaunchedEffect(packageChangeVersion) {
        loadApps(showSpinner = appList.isEmpty())
    }

    // Real dynamic counts computed from the actual app list
    val allCount = appList.size
    val lockedCount = appList.count { it.isLocked }
    val unlockedCount = appList.count { !it.isLocked }

    fun toggleAppLock(app: AppItem, newLockedState: Boolean) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        // 1. Instantaneous optimistic in-place update for 0ms UI response
        appList = appList.map {
            if (it.packageName == app.packageName) it.copy(isLocked = newLockedState) else it
        }
        // Immediately synchronize in-memory protection state in 0ms
        if (newLockedState) {
            AppSessionManager.addProtectedPackage(app.packageName)
        } else {
            AppSessionManager.removeProtectedPackage(app.packageName)
        }
        // 2. Perform DB persistence and service startup asynchronously
        coroutineScope.launch {
            val success = repository.setAppLocked(app, newLockedState)
            if (!success) {
                // Rollback if critical system app
                appList = appList.map {
                    if (it.packageName == app.packageName) it.copy(isLocked = !newLockedState) else it
                }
                if (newLockedState) {
                    AppSessionManager.removeProtectedPackage(app.packageName)
                } else {
                    AppSessionManager.addProtectedPackage(app.packageName)
                }
                criticalAppWarningShowing = true
            } else if (newLockedState) {
                // Ensure service is monitoring immediately
                try {
                    AppMonitorService.start(context)
                } catch (_: Exception) {}
            }
        }
    }

    // Filtered lists according to current search, selected tab, and category
    val filteredApps = remember(appList, searchQuery, selectedTab, selectedCategory) {
        appList.filter { app ->
            val matchesSearch = searchQuery.isEmpty() ||
                    app.appName.contains(searchQuery, ignoreCase = true) ||
                    app.packageName.contains(searchQuery, ignoreCase = true)

            val matchesTab = when (selectedTab) {
                AppsTabFilter.ALL -> true
                AppsTabFilter.LOCKED -> app.isLocked
                AppsTabFilter.UNLOCKED -> !app.isLocked
            }

            val matchesCategory = when (selectedCategory) {
                AppCategoryFilter.ALL -> true
                AppCategoryFilter.RECOMMENDED -> PackageUtils.isRecommendedPrivacyApp(app.packageName)
                AppCategoryFilter.FINANCE -> app.category == "Finance"
                AppCategoryFilter.SOCIAL -> app.category == "Social" || app.category == "Messaging"
                AppCategoryFilter.MEDIA -> app.category == "Media"
                AppCategoryFilter.GAMES -> app.category == "Games"
                AppCategoryFilter.SYSTEM -> app.isSystemApp
            }

            matchesSearch && matchesTab && matchesCategory
        }
    }

    val lockedApps = remember(filteredApps, selectedTab) {
        if (selectedTab == AppsTabFilter.UNLOCKED) emptyList()
        else filteredApps.filter { it.isLocked }
    }

    val unlockedApps = remember(filteredApps, selectedTab) {
        if (selectedTab == AppsTabFilter.LOCKED) emptyList()
        else filteredApps.filter { !it.isLocked }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top App Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.testTag("app_list_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Apps",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 24.sp
                        ),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Manage your protected apps",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Check essential Android permissions needed for App Lock detection
            if (!areCorePermissionsGranted) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clickable {
                            val intent = Intent(context, PermissionActivity::class.java)
                            context.startActivity(intent)
                        },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.9f)
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.error.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Permission Required for Real App Lock",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = "Tap here to grant Usage Access & Draw Over Apps so App Lock can detect and lock apps.",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            // 1-Tap Quick Protect Banner for Recommended UPI & Privacy Apps
            val unlockedRecommendedApps = remember(appList) {
                appList.filter { PackageUtils.isRecommendedPrivacyApp(it.packageName) && !it.isLocked && !it.isCriticalSystemApp }
            }
            if (unlockedRecommendedApps.isNotEmpty()) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("quick_protect_recommended_card"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Protect UPI & Privacy Apps",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "${unlockedRecommendedApps.size} sensitive apps (UPI, WhatsApp, Gallery) are unlocked",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val pkgsToLock = unlockedRecommendedApps.map { it.packageName }
                                appList = appList.map {
                                    if (pkgsToLock.contains(it.packageName)) it.copy(isLocked = true) else it
                                }
                                pkgsToLock.forEach { AppSessionManager.addProtectedPackage(it) }
                                coroutineScope.launch {
                                    for (pkg in pkgsToLock) {
                                        val item = appList.find { it.packageName == pkg } ?: continue
                                        repository.setAppLocked(item, true)
                                    }
                                    loadApps()
                                    try {
                                        AppMonitorService.start(context)
                                    } catch (_: Exception) {}
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Text(
                                text = "Lock (${unlockedRecommendedApps.size})",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            // ========================================================
            // SUMMARY CARDS: ALL APPS | LOCKED | UNLOCKED
            // ========================================================
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Card 1: ALL APPS
                Card(
                    onClick = { selectedTab = AppsTabFilter.ALL },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("summary_card_all"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (selectedTab == AppsTabFilter.ALL)
                            MaterialTheme.colorScheme.surfaceVariant
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ),
                    border = BorderStroke(
                        if (selectedTab == AppsTabFilter.ALL) 1.5.dp else 1.dp,
                        if (selectedTab == AppsTabFilter.ALL) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "ALL APPS",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "$allCount",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Black,
                                fontSize = 26.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Card 2: 🔒 LOCKED
                Card(
                    onClick = { selectedTab = AppsTabFilter.LOCKED },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("summary_card_locked"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (selectedTab == AppsTabFilter.LOCKED)
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                    ),
                    border = BorderStroke(
                        if (selectedTab == AppsTabFilter.LOCKED) 1.5.dp else 1.dp,
                        if (selectedTab == AppsTabFilter.LOCKED) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "LOCKED",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.sp
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "$lockedCount",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Black,
                                fontSize = 26.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Card 3: 🔓 UNLOCKED
                Card(
                    onClick = { selectedTab = AppsTabFilter.UNLOCKED },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("summary_card_unlocked"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (selectedTab == AppsTabFilter.UNLOCKED)
                            MaterialTheme.colorScheme.surfaceVariant
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ),
                    border = BorderStroke(
                        if (selectedTab == AppsTabFilter.UNLOCKED) 1.5.dp else 1.dp,
                        if (selectedTab == AppsTabFilter.UNLOCKED) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.LockOpen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "UNLOCKED",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "$unlockedCount",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Black,
                                fontSize = 26.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // ========================================================
            // FILTER TABS: [ ALL ] [ LOCKED ] [ UNLOCKED ]
            // ========================================================
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppsTabFilter.entries.forEach { tab ->
                    val isSelected = selectedTab == tab
                    val tabText = when (tab) {
                        AppsTabFilter.ALL -> "ALL ($allCount)"
                        AppsTabFilter.LOCKED -> "LOCKED ($lockedCount)"
                        AppsTabFilter.UNLOCKED -> "UNLOCKED ($unlockedCount)"
                    }
                    Button(
                        onClick = { selectedTab = tab },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("filter_${tab.name.lowercase()}"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        Text(
                            text = tabText,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 12.sp
                            ),
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("search_apps_input"),
                placeholder = { Text("Search apps (e.g. YouTube, WhatsApp)...") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Clear search",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                )
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Action Row: Select All & Deselect All
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        // Immediate optimistic update
                        appList = appList.map { if (it.isCriticalSystemApp) it else it.copy(isLocked = true) }
                        val protectedPkgs = appList.filter { !it.isCriticalSystemApp }.map { it.packageName }
                        AppSessionManager.syncProtectedPackages(protectedPkgs)
                        coroutineScope.launch {
                            repository.lockAllInstalledApps()
                            loadApps()
                            try {
                                AppMonitorService.start(context)
                            } catch (_: Exception) {}
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("select_all_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Select All", style = MaterialTheme.typography.labelMedium)
                }

                OutlinedButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        // Immediate optimistic update
                        appList = appList.map { it.copy(isLocked = false) }
                        AppSessionManager.syncProtectedPackages(emptyList())
                        coroutineScope.launch {
                            repository.unlockAllInstalledApps()
                            loadApps()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("deselect_all_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Deselect, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Deselect All", style = MaterialTheme.typography.labelMedium)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Category Filter Chips
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(AppCategoryFilter.entries) { filter ->
                    FilterChip(
                        selected = selectedCategory == filter,
                        onClick = { selectedCategory = filter },
                        label = { Text(filter.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Content List with Distinct LOCKED APPS and UNLOCKED APPS Sections
            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Loading installed applications...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else if (filteredApps.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (searchQuery.isNotEmpty()) "No applications match \"$searchQuery\""
                        else when (selectedTab) {
                            AppsTabFilter.LOCKED -> "No locked applications"
                            AppsTabFilter.UNLOCKED -> "No unlocked applications"
                            AppsTabFilter.ALL -> "No applications found"
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (selectedTab) {
                        AppsTabFilter.ALL -> {
                            item(key = "header_all_apps") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "ALL APPLICATIONS",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.sp
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = "${filteredApps.size}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }

                            items(filteredApps, key = { it.packageName }) { app ->
                                AppItemRow(
                                    app = app,
                                    onToggleLock = { newLockedState ->
                                        toggleAppLock(app, newLockedState)
                                    },
                                    onCriticalAppClick = {
                                        criticalAppWarningShowing = true
                                    },
                                    onSettingsClick = {
                                        selectedAppForDetail = app
                                    }
                                )
                            }
                        }

                        AppsTabFilter.LOCKED -> {
                            item(key = "header_locked_apps") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "LOCKED APPLICATIONS",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.sp
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = "${lockedApps.size}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }

                            items(lockedApps, key = { it.packageName }) { app ->
                                AppItemRow(
                                    app = app,
                                    onToggleLock = { newLockedState ->
                                        toggleAppLock(app, newLockedState)
                                    },
                                    onCriticalAppClick = {
                                        criticalAppWarningShowing = true
                                    },
                                    onSettingsClick = {
                                        selectedAppForDetail = app
                                    }
                                )
                            }
                        }

                        AppsTabFilter.UNLOCKED -> {
                            item(key = "header_unlocked_apps") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LockOpen,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "UNLOCKED APPLICATIONS",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Text(
                                            text = "${unlockedApps.size}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }

                            items(unlockedApps, key = { it.packageName }) { app ->
                                AppItemRow(
                                    app = app,
                                    onToggleLock = { newLockedState ->
                                        toggleAppLock(app, newLockedState)
                                    },
                                    onCriticalAppClick = {
                                        criticalAppWarningShowing = true
                                    },
                                    onSettingsClick = {
                                        selectedAppForDetail = app
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Critical System App Alert Dialog
    if (criticalAppWarningShowing) {
        AlertDialog(
            onDismissRequest = { criticalAppWarningShowing = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text(
                    text = "System Protection Notice",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Text(
                    text = "This application cannot be locked because it is required for normal Android operation.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = { criticalAppWarningShowing = false }) {
                    Text("Understood")
                }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }

    // Granular Per-App Settings Dialog
    if (selectedAppForDetail != null) {
        AppDetailDialog(
            app = selectedAppForDetail!!,
            onDismiss = { selectedAppForDetail = null },
            onSaveSettings = { customTimeout, biometricEnabled, isGuestAllowed, isNotificationHidden ->
                coroutineScope.launch {
                    val target = selectedAppForDetail ?: return@launch
                    repository.updateAppCustomSettings(
                        packageName = target.packageName,
                        customTimeout = customTimeout,
                        biometricEnabled = biometricEnabled,
                        isGuestAllowed = isGuestAllowed,
                        isNotificationHidden = isNotificationHidden
                    )
                    loadApps()
                    selectedAppForDetail = null
                }
            }
        )
    }
}
