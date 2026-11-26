package com.familysafety.tracker.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.Location
import android.os.BatteryManager
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import com.familysafety.tracker.FamilySafetyApp
import com.familysafety.tracker.MainActivity
import com.familysafety.tracker.R
import com.familysafety.tracker.data.model.MemberData
import com.familysafety.tracker.data.repository.FirebaseSafetyRepository
import com.google.android.gms.location.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class LocationTrackingService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var locationCallback: LocationCallback
    private var isTracking = false
    private var isSosMode = false

    private val batteryReceiver = BatteryStatusReceiver()

    override fun onCreate() {
        super.onCreate()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(locationResult: LocationResult) {
                for (location in locationResult.locations) {
                    onNewLocation(location)
                }
            }
        }

        // Register dynamic battery broadcast receiver
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED).apply {
            addAction(Intent.ACTION_BATTERY_LOW)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        registerReceiver(batteryReceiver, filter)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START

        when (action) {
            ACTION_START -> {
                if (!isTracking) {
                    startForeground(NOTIFICATION_ID, createNotification("Sharing location with family"))
                    startLocationUpdates(isHighAccuracy = false)
                    isTracking = true
                    getSharedPreferences("family_safe_prefs", Context.MODE_PRIVATE).edit()
                        .putBoolean("is_tracking_enabled", true)
                        .apply()
                }
            }
            ACTION_SOS_TRIGGER -> {
                isSosMode = true
                startForeground(NOTIFICATION_ID, createNotification("🚨 SOS ACTIVE: Sharing high-frequency location"))
                // Switch to ultra high accuracy
                startLocationUpdates(isHighAccuracy = true)
            }
            ACTION_STOP -> {
                stopTracking()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }

        return START_STICKY
    }

    private fun startLocationUpdates(isHighAccuracy: Boolean) {
        try {
            // Adaptive interval to preserve battery
            // Stationary/Walking: 5-10 min intervals (PRIORITY_BALANCED_POWER_ACCURACY)
            // Emergency/Moving: 10-30s intervals (PRIORITY_HIGH_ACCURACY)
            val interval = if (isHighAccuracy) 10000L else 300000L // 10s vs 5 minutes
            val fastestInterval = if (isHighAccuracy) 5000L else 120000L
            val priority = if (isHighAccuracy) {
                Priority.PRIORITY_HIGH_ACCURACY
            } else {
                Priority.PRIORITY_BALANCED_POWER_ACCURACY
            }

            val locationRequest = LocationRequest.Builder(priority, interval)
                .setMinUpdateIntervalMillis(fastestInterval)
                .setMinUpdateDistanceMeters(if (isHighAccuracy) 5f else 50f)
                .setWaitForAccurateLocation(isHighAccuracy)
                .build()

            fusedLocationClient.removeLocationUpdates(locationCallback)
            fusedLocationClient.requestLocationUpdates(
                locationRequest,
                locationCallback,
                Looper.getMainLooper()
            )
            Log.d(TAG, "Location updates requested. HighAccuracy: $isHighAccuracy")
        } catch (unlikely: SecurityException) {
            Log.e(TAG, "Lost location permission. Could not request updates. $unlikely")
        }
    }

    private fun onNewLocation(location: Location) {
        val batteryStatus = getBatteryInfo()
        val memberData = MemberData(
            id = FirebaseSafetyRepository.getDeviceMemberId(this),
            name = FirebaseSafetyRepository.getMemberName(this),
            role = "MEMBER",
            latitude = location.latitude,
            longitude = location.longitude,
            accuracyMeters = location.accuracy,
            speedKmh = (location.speed * 3.6f),
            batteryPercent = batteryStatus.first,
            isCharging = batteryStatus.second,
            isOnline = true,
            currentActivity = if (location.speed > 5f) "MOVING" else "STATIONARY",
            lastUpdatedTimestamp = System.currentTimeMillis(),
            sosActive = isSosMode
        )

        serviceScope.launch {
            try {
                FirebaseSafetyRepository.syncMemberLocation(this@LocationTrackingService, memberData)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to upload location", e)
            }
        }
    }

    private fun getBatteryInfo(): Pair<Int, Boolean> {
        val batteryIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1

        val pct = if (level >= 0 && scale > 0) (level * 100 / scale.toFloat()).toInt() else 100
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL

        return Pair(pct, isCharging)
    }

    private fun createNotification(contentText: String): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, FamilySafetyApp.CHANNEL_LOCATION_ID)
            .setContentTitle("Family Safe Protection")
            .setContentText(contentText)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun stopTracking() {
        try {
            fusedLocationClient.removeLocationUpdates(locationCallback)
            unregisterReceiver(batteryReceiver)
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping tracking", e)
        }
        isTracking = false
        getSharedPreferences("family_safe_prefs", Context.MODE_PRIVATE).edit()
            .putBoolean("is_tracking_enabled", false)
            .apply()
    }

    override fun onDestroy() {
        stopTracking()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "ACTION_START_TRACKING"
        const val ACTION_STOP = "ACTION_STOP_TRACKING"
        const val ACTION_SOS_TRIGGER = "ACTION_SOS_TRIGGER"
        private const val NOTIFICATION_ID = 1001
        private const val TAG = "LocationTrackingService"
    }
}
