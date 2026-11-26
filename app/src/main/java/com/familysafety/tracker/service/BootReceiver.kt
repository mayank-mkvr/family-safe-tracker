package com.familysafety.tracker.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == "android.intent.action.QUICKBOOT_POWERON") {
            Log.d(TAG, "Device rebooted, verifying location tracking status...")

            val prefs = context.getSharedPreferences("family_safe_prefs", Context.MODE_PRIVATE)
            val isTrackingEnabled = prefs.getBoolean("is_tracking_enabled", false)

            if (isTrackingEnabled) {
                Log.d(TAG, "Restarting LocationTrackingService after boot...")
                val serviceIntent = Intent(context, LocationTrackingService::class.java).apply {
                    action = LocationTrackingService.ACTION_START
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(serviceIntent)
                } else {
                    context.startService(serviceIntent)
                }
            }
        }
    }

    companion object {
        private const val TAG = "BootReceiver"
    }
}
