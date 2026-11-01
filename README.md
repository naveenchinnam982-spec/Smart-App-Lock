# App Lock Pro for Android

A native Android App Lock privacy and security suite built with Kotlin, Jetpack Compose, Material Design 3, AndroidX Biometrics, CameraX, and Room Database. Protects applications with PBKDF2-encrypted PIN, Pattern, and Biometric fingerprint/face authentication.

---

## Key Features

### 1. Dual Authentication: PIN & 3x3 Pattern Lock
- **PBKDF2 Cryptographic Encryption**: Master PIN and Pattern strings are hashed with `PBKDF2WithHmacSHA256` (10,000 iterations) using a 16-byte cryptographically secure random salt (`SecureRandom`) and verified via constant-time equality checks.
- **Interactive Pattern Canvas**: Fluid 3x3 pattern lock widget with dot connection paths, glow auras, and tactile haptic feedback.
- **Configurable Modes**: Choose PIN Only, Pattern Only, Biometric + PIN, or Biometric + Pattern.

### 2. Dedicated 'Permissions & Protection' Activity
- Standalone activity (`PermissionActivity`) verifying `PACKAGE_USAGE_STATS` (Usage Access) and `SYSTEM_ALERT_WINDOW` (Display Over Other Apps).
- Real-time lifecycle observer automatically detecting permission grants when returning from Android System Settings.

### 3. Emergency Lock ("Lock All Now") & Quick Lock
- Prominent one-tap **Lock All Now** button with confirmation dialog.
- Immediately terminates all temporary session tokens, forcing every protected application to prompt for authentication.
- Quick Lock action directly on the persistent Android status notification.

### 4. Intruder Detection & Front-Camera Selfie
- Configurable failure threshold: 3, 5, or 10 incorrect attempts.
- Automatically captures a front-camera snapshot of the unauthorized user using CameraX.
- Photos and attempt metadata stored strictly in private app sandbox storage (`filesDir/intruders/`). Zero external transmission.

### 5. Security History & Evidence Viewer
- Searchable log of failed unlock attempts with timestamp, protected application name, and failed attempt counts.
- High-resolution modal photo evidence viewer.
- One-tap "Clear History" action with confirmation.

### 6. Scheduled App Lock
- Automate app locking during specific times of day (e.g., YouTube locked from 11:00 PM to 6:00 AM).
- Granular day-of-week selection (Monday through Sunday) with overnight window support.

### 7. Guest Mode
- Whitelist specific applications (e.g., Phone, Google Maps, Calculator) to open freely when handing the phone to friends or children.
- Sensitive applications (WhatsApp, Gallery, Banking) remain strictly locked.

### 8. App Profiles & Maximum Security Mode
- Switchable security profiles:
  - **Personal**: Protects finance, gallery, and social media.
  - **Work**: Keeps work tools open while locking personal chat and entertainment.
  - **Night**: Locks social media, video, and communication apps.
  - **Maximum Security**: Locks all applications immediately, enforces zero-delay re-lock, disables temporary sessions, and deactivates Guest Mode.

### 9. Granular App-Specific Settings
- Tap any locked application to configure:
  - Custom re-lock timeout (Default, Immediately, 30s, 1m, 5m).
  - Biometric authentication enable/disable for this specific app.
  - Guest Mode allowance.
  - Notification preview redaction.

### 10. Privacy Center & Uninstall Policy Transparency
- Audits all system permissions with direct setting links.
- Explains Android operating system sandboxing and enterprise Device Owner policies to prevent misleading claims about uninstall protection.

---

## Architecture & Code Structure

```
app/src/main/java/com/example/
├── MainActivity.kt                      # Main Compose navigation host
├── data/
│   ├── local/
│   │   ├── AppLockDatabase.kt          # Room SQLite Database (Version 2)
│   │   ├── AppLockPreferences.kt       # Encrypted credentials & preferences
│   │   ├── LockedAppDao.kt             # Room Data Access Object
│   │   ├── LockedAppEntity.kt          # Locked app entity with custom settings
│   │   ├── LockScheduleEntity.kt       # Scheduled lock rules
│   │   └── SecurityEventEntity.kt      # Failed attempts & intruder photo records
│   ├── model/
│   │   ├── AppItem.kt                  # Installed application model
│   │   ├── AuthMethod.kt               # PIN, Pattern, Biometric options
│   │   ├── LockTimeout.kt              # Re-lock timeout intervals
│   │   ├── SecurityProfile.kt          # Personal, Work, Night, Max Security
│   │   └── ThemeMode.kt                # Light / Dark / System theme
│   └── repository/
│       └── AppRepository.kt            # PackageManager queries, schedules, profiles
├── security/
│   ├── BiometricHelper.kt              # AndroidX BiometricPrompt helper
│   ├── IntruderCaptureHelper.kt        # CameraX front-camera capture
│   └── SecurityManager.kt              # PBKDF2 hashing, rate-limiter, pattern verification
├── service/
│   ├── AppMonitorService.kt            # Persistent foreground detection service
│   ├── AppSessionManager.kt            # In-memory unlocked sessions manager
│   ├── BootReceiver.kt                 # Boot completed restart receiver
│   └── QuickLockReceiver.kt            # Emergency lock broadcast receiver
├── ui/
│   ├── LockActivity.kt                 # Standalone lock overlay Activity
│   ├── PermissionActivity.kt           # Dedicated Permissions & Protection Activity
│   ├── components/
│   │   ├── AppItemRow.kt               # App item with lock toggle & badges
│   │   ├── PatternPad.kt               # Interactive 3x3 pattern lock
│   │   ├── PinPad.kt                   # Animated PIN dots & keypad
│   │   └── StatusCard.kt               # Metric and status cards
│   ├── screens/
│   │   ├── AppDetailDialog.kt          # Granular per-app settings modal
│   │   ├── AppListScreen.kt            # "Choose Apps to Lock" with Select All & search
│   │   ├── CreatePatternScreen.kt      # 3x3 pattern creation & confirmation
│   │   ├── CreatePinScreen.kt          # 2-step PIN creation & confirmation
│   │   ├── DashboardScreen.kt          # Main security & protection dashboard
│   │   ├── GuestModeScreen.kt          # Guest mode whitelist configuration
│   │   ├── NotificationPrivacyScreen.kt# Notification preview redaction
│   │   ├── PermissionScreen.kt         # Permissions setup with live status
│   │   ├── PrivacyCenterScreen.kt      # System permission audit & policy info
│   │   ├── SchedulesScreen.kt          # Time-based lock rules manager
│   │   ├── SecurityHistoryScreen.kt    # Intruder photos and failed attempts log
│   │   ├── SettingsScreen.kt           # Master security settings & timeouts
│   │   └── WelcomeScreen.kt            # First-launch onboarding
│   └── theme/
│       ├── Color.kt                    # Modern cyber-security slate/cyan palette
│       ├── Theme.kt                    # Material 3 dynamic & custom theme
│       └── Type.kt                     # Typography definitions
└── utils/
    ├── PackageUtils.kt                 # Launcher & critical system app check
    └── PermissionUtils.kt              # Usage Access, Overlay & Notifications
```

---

## Required Android Permissions

| Permission | Purpose |
|---|---|
| `android.permission.PACKAGE_USAGE_STATS` | Detects when a protected application comes to the foreground. |
| `android.permission.SYSTEM_ALERT_WINDOW` | Displays the secure lock screen over protected applications. |
| `android.permission.FOREGROUND_SERVICE` | Keeps monitoring active in the background. |
| `android.permission.FOREGROUND_SERVICE_SPECIAL_USE` | Complies with Android 14+ foreground service classification. |
| `android.permission.POST_NOTIFICATIONS` | Displays the persistent status notification required on Android 13+. |
| `android.permission.RECEIVE_BOOT_COMPLETED` | Restores protection service automatically upon device reboot. |
| `android.permission.USE_BIOMETRIC` | Prompts for fingerprint or face authentication on supported devices. |
| `android.permission.CAMERA` | Captures front-camera selfie when unauthorized unlock attempts occur. |
| `android.permission.VIBRATE` | Provides haptic feedback on invalid authentication attempts. |
| `android.permission.QUERY_ALL_PACKAGES` | Allows querying installed launchable applications on Android 11+. |

---

## Testing & Verification Steps

1. **Setup Authentication**:
   - Launch app; tap **Get Started**.
   - Create and confirm your 4-digit PIN (e.g. `1234`).
   - Go to Settings > **Lock Type** to configure Pattern or Biometrics.
2. **Grant Required Permissions**:
   - In the **Permissions & Protection** screen, enable **Usage Access** and **Display Over Other Apps**.
3. **Lock Apps & Multiple Selection**:
   - Open **Choose Apps to Lock**.
   - Use **Select All** or toggle individual applications.
   - Tap any locked app to customize its re-lock timeout or allow in Guest Mode.
4. **Verify Protection & Anti-Bypass**:
   - Exit to Home screen and launch a locked app.
   - The **App Lock** overlay appears.
   - Press the Android **Back** button: App Lock redirects to Android Home, preventing access to the app beneath.
   - Enter wrong credentials to test vibration and error feedback.
   - Exceed failed attempts threshold to test intruder selfie capture and rate limit cooldown timer.
5. **Verify Emergency Lock**:
   - Tap **Lock All Now** on the Dashboard: all active sessions invalidate immediately.
6. **Verify Reboot Survival**:
   - Restart device: `BootReceiver` restores `AppMonitorService` automatically.
