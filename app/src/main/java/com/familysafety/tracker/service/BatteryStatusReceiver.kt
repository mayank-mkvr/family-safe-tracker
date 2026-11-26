package com.familysafety.tracker.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.util.Log
import com.familysafety.tracker.data.repository.FirebaseSafetyRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BatteryStatusReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BATTERY_CHANGED || intent.action == Intent.ACTION_BATTERY_LOW) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)

            val batteryPct = if (level >= 0 && scale > 0) {
                (level * 100 / scale.toFloat()).toInt()
            } else 100

            val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL

            Log.d(TAG, "Battery updated: $batteryPct%, isCharging: $isCharging")

            // Send to Repository asynchronously
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    FirebaseSafetyRepository.updateBatteryStatus(context, batteryPct, isCharging)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to update battery status", e)
                }
            }
        }
    }

    companion object {
        private const val TAG = "BatteryStatusReceiver"
    }
}
