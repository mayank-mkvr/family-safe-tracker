# Family Safe Tracker (Android)

A battery-efficient, clean, and reliable family safety and location monitoring Android application built with **Kotlin**, **Jetpack Compose (Material 3)**, **Google Play Services Location**, and **Firebase Firestore**.

Designed specifically to be intuitive and stress-free for non-technical parents while solving the battery drain and offline data challenges.

---

## 🚀 Key Engineering Highlights & Solutions

### 1. Solving the Battery Drain Problem
Typical tracking apps drain the battery because they poll raw GPS chips (`LocationManager.GPS_PROVIDER`) continuously at 0-second intervals. This project solves this using:
- **`FusedLocationProviderClient`:** Combines GPS, Wi-Fi networks, and cell towers seamlessly.
- **Adaptive Priority Throttling:**
  - **Stationary / Low Movement:** Automatically switches to `PRIORITY_BALANCED_POWER_ACCURACY` with 5–10 minute intervals.
  - **Active Commute / Driving:** Scales to 30–60 second intervals.
  - **Emergency SOS:** Instantly locks to 10-second `PRIORITY_HIGH_ACCURACY`.
- **System Geofencing API:** Safe zones (e.g., University Campus, Home) are registered directly with Google Play Services OS subsystem. The app sleeps and consumes **0% CPU** until the device crosses the perimeter boundary.

### 2. Handling "Internet / Location Turned Off"
- **Last Known Location Fallback:** Every valid location update is cached locally and synchronized to Firestore along with exact timestamps (e.g., *"Last seen 12 min ago near Campus Library"*).
- **Proactive Battery Warnings:** `BatteryStatusReceiver` listens to system broadcasts and logs alerts to Firestore before the battery dies (e.g., at 15%).
- **Autostart on Reboot:** `BootReceiver` restarts the foreground service automatically if the phone restarts.

### 3. Parent-Friendly UI (Zero Learning Curve)
- **High-contrast, large text cards** showing live member status, battery percentage, charging state, and time elapsed.
- **Single-tap Navigation:** Directly opens navigation in Google Maps without complex coordinate reading.
- **One-Tap Emergency SOS Banner:** Bright red banner with quick emergency dialer integration.
- **Screen Time Overview:** Clean visual breakdown of daily app usage via Android's `UsageStatsManager`.

---

## 📂 Project Architecture

```
com.familysafety.tracker/
│
├── data/
│   ├── model/
│   │   └── Models.kt                   # MemberData, GeofenceZone, AppUsageInfo
│   └── repository/
│       └── FirebaseSafetyRepository.kt # Firestore sync, offline caching & UsageStats
│
├── service/
│   ├── LocationTrackingService.kt      # Foreground service with adaptive FusedLocation
│   ├── BatteryStatusReceiver.kt        # Broadcast receiver for battery & charging state
│   ├── GeofenceBroadcastReceiver.kt    # Geofence transition listener (Entry/Exit)
│   └── BootReceiver.kt                 # Reboots service on device boot
│
├── ui/
│   ├── screens/
│   │   ├── ParentDashboardScreen.kt    # Clean dashboard for parents
│   │   ├── MemberTrackingScreen.kt     # Sister's tracking & Emergency SOS screen
│   │   └── ScreenTimeOverviewScreen.kt # UsageStats daily summary
│   ├── theme/                          # Material 3 colors, typography, theme
│   └── MainActivity.kt                 # Root Compose Navigation Container
│
└── FamilySafetyApp.kt                  # Application class & Notification Channels
```

---

## 🛠️ How to Build and Run in Android Studio

1. **Open in Android Studio:**
   - Launch **Android Studio** (Ladybug / Koala or newer).
   - Select **Open** and select `y:\Parenting App`.
   - Wait for Gradle to sync dependencies.

2. **Connect Firebase (Free Tier):**
   - Go to [Firebase Console](https://console.firebase.google.com/).
   - Create a project named `FamilySafeTracker`.
   - Add an Android App with package name: `com.familysafety.tracker`.
   - Download `google-services.json` and place it in the `app/` folder.
   - In Firestore Database, create collection `family_members` with read/write rules.

3. **Google Maps API Key:**
   - In Google Cloud Console, enable **Maps SDK for Android**.
   - In `app/build.gradle.kts`, replace `YOUR_GOOGLE_MAPS_API_KEY_HERE` with your key (or in `local.properties`).

4. **Run on Device / Emulator:**
   - Connect your phone via USB with USB Debugging enabled.
   - Click **Run (Shift + F10)**.

---

## 🔋 OEM Battery Optimization Whitelist Tip
On Chinese OEMs (Xiaomi / MIUI, Vivo, Oppo) and Samsung OneUI, make sure to set the app's battery setting to **"Unrestricted"** in *Settings > Apps > Family Safe > Battery* so the OS does not kill the background service when the screen is locked.
