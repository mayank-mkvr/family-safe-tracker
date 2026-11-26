package com.familysafety.tracker.service

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import com.familysafety.tracker.FamilySafetyApp
import com.familysafety.tracker.R
import com.familysafety.tracker.data.repository.FirebaseSafetyRepository
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofenceStatusCodes
import com.google.android.gms.location.GeofencingEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class GeofenceBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val geofencingEvent = GeofencingEvent.fromIntent(intent) ?: return

        if (geofencingEvent.hasError()) {
            val errorMessage = GeofenceStatusCodes.getStatusCodeString(geofencingEvent.errorCode)
            Log.e(TAG, "Geofencing error: $errorMessage")
            return
        }

        val transitionType = geofencingEvent.geofenceTransition
        val triggeringGeofences = geofencingEvent.triggeringGeofences ?: return

        for (geofence in triggeringGeofences) {
            val zoneId = geofence.requestId
            val transitionText = when (transitionType) {
                Geofence.GEOFENCE_TRANSITION_ENTER -> "arrived at"
                Geofence.GEOFENCE_TRANSITION_EXIT -> "departed from"
                else -> "transitioned"
            }

            Log.i(TAG, "Geofence event: $transitionText $zoneId")

            // Show Local Notification & sync with backend
            showNotification(context, "Safety Zone Update", "Family member has $transitionText $zoneId")

            CoroutineScope(Dispatchers.IO).launch {
                try {
                    FirebaseSafetyRepository.logGeofenceEvent(context, zoneId, transitionType)
                } catch (e: Exception) {
                    Log.e(TAG, "Error logging geofence", e)
                }
            }
        }
    }

    private fun showNotification(context: Context, title: String, message: String) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(context, FamilySafetyApp.CHANNEL_ALERT_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(System.currentTimeMillis().toInt(), notification)
    }

    companion object {
        private const val TAG = "GeofenceReceiver"
    }
}
