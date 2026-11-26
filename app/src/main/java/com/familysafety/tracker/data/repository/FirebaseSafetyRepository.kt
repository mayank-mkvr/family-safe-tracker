package com.familysafety.tracker.data.repository

import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import com.familysafety.tracker.data.model.AppUsageInfo
import com.familysafety.tracker.data.model.GeofenceZone
import com.familysafety.tracker.data.model.MemberData
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.Calendar
import java.util.UUID

object FirebaseSafetyRepository {

    private const val TAG = "SafetyRepository"
    private const val COLLECTION_MEMBERS = "family_members"
    private const val COLLECTION_GEOFENCES = "geofence_zones"
    private const val COLLECTION_ALERTS = "safety_alerts"

    private val firestore by lazy {
        try {
            FirebaseFirestore.getInstance()
        } catch (e: Exception) {
            null
        }
    }

    fun getDeviceMemberId(context: Context): String {
        val prefs = context.getSharedPreferences("family_safe_prefs", Context.MODE_PRIVATE)
        var id = prefs.getString("device_member_id", null)
        if (id == null) {
            id = UUID.randomUUID().toString().substring(0, 8)
            prefs.edit().putString("device_member_id", id).apply()
        }
        return id
    }

    fun getMemberName(context: Context): String {
        val prefs = context.getSharedPreferences("family_safe_prefs", Context.MODE_PRIVATE)
        return prefs.getString("member_name", "Sister") ?: "Sister"
    }

    fun setMemberName(context: Context, name: String) {
        val prefs = context.getSharedPreferences("family_safe_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString("member_name", name).apply()
    }

    suspend fun syncMemberLocation(context: Context, memberData: MemberData) {
        val db = firestore
        if (db != null) {
            try {
                db.collection(COLLECTION_MEMBERS)
                    .document(memberData.id)
                    .set(memberData, SetOptions.merge())
                    .await()
                Log.d(TAG, "Uploaded location for member ${memberData.id}")
            } catch (e: Exception) {
                Log.w(TAG, "Offline or Firestore error: ${e.message}")
            }
        }
        // Save local copy in SharedPreferences as fallback
        saveLocalLocation(context, memberData)
    }

    suspend fun updateBatteryStatus(context: Context, batteryPct: Int, isCharging: Boolean) {
        val memberId = getDeviceMemberId(context)
        val db = firestore
        if (db != null) {
            try {
                db.collection(COLLECTION_MEMBERS).document(memberId).update(
                    mapOf(
                        "batteryPercent" to batteryPct,
                        "isCharging" to isCharging,
                        "lastUpdatedTimestamp" to System.currentTimeMillis()
                    )
                ).await()
            } catch (e: Exception) {
                Log.w(TAG, "Could not update battery to Firestore: ${e.message}")
            }
        }
    }

    suspend fun logGeofenceEvent(context: Context, zoneId: String, transitionType: Int) {
        val memberId = getDeviceMemberId(context)
        val memberName = getMemberName(context)
        val db = firestore
        if (db != null) {
            try {
                val alert = hashMapOf(
                    "memberId" to memberId,
                    "memberName" to memberName,
                    "zoneId" to zoneId,
                    "transitionType" to transitionType,
                    "timestamp" to System.currentTimeMillis()
                )
                db.collection(COLLECTION_ALERTS).add(alert).await()
            } catch (e: Exception) {
                Log.w(TAG, "Could not log geofence alert: ${e.message}")
            }
        }
    }

    suspend fun triggerSOS(context: Context, message: String) {
        val memberId = getDeviceMemberId(context)
        val db = firestore
        if (db != null) {
            try {
                db.collection(COLLECTION_MEMBERS).document(memberId).update(
                    mapOf(
                        "sosActive" to true,
                        "sosMessage" to message,
                        "lastUpdatedTimestamp" to System.currentTimeMillis()
                    )
                ).await()
            } catch (e: Exception) {
                Log.w(TAG, "Failed to trigger SOS on Firestore: ${e.message}")
            }
        }
    }

    suspend fun clearSOS(context: Context) {
        val memberId = getDeviceMemberId(context)
        val db = firestore
        if (db != null) {
            try {
                db.collection(COLLECTION_MEMBERS).document(memberId).update(
                    mapOf(
                        "sosActive" to false,
                        "sosMessage" to ""
                    )
                ).await()
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear SOS: ${e.message}")
            }
        }
    }

    // Realtime stream of members for the Parent Dashboard UI
    fun observeFamilyMembers(): Flow<List<MemberData>> = callbackFlow {
        val db = firestore
        if (db == null) {
            // Emits fallback demo data if Firebase is not yet linked
            trySend(getDemoMembers())
            awaitClose { }
            return@callbackFlow
        }

        val registration: ListenerRegistration = db.collection(COLLECTION_MEMBERS)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "Listen failed", error)
                    trySend(getDemoMembers())
                    return@addSnapshotListener
                }

                if (snapshot != null) {
                    val members = snapshot.documents.mapNotNull { it.toObject(MemberData::class.java) }
                    trySend(if (members.isEmpty()) getDemoMembers() else members)
                }
            }

        awaitClose { registration.remove() }
    }

    private fun saveLocalLocation(context: Context, memberData: MemberData) {
        val prefs = context.getSharedPreferences("family_safe_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("last_lat", memberData.latitude.toString())
            .putString("last_lng", memberData.longitude.toString())
            .putLong("last_time", memberData.lastUpdatedTimestamp)
            .putInt("last_battery", memberData.batteryPercent)
            .apply()
    }

    fun getLocalLastKnownLocation(context: Context): MemberData {
        val prefs = context.getSharedPreferences("family_safe_prefs", Context.MODE_PRIVATE)
        val lat = prefs.getString("last_lat", "28.6139")?.toDoubleOrNull() ?: 28.6139
        val lng = prefs.getString("last_lng", "77.2090")?.toDoubleOrNull() ?: 77.2090
        val time = prefs.getLong("last_time", System.currentTimeMillis())
        val battery = prefs.getInt("last_battery", 85)

        return MemberData(
            id = getDeviceMemberId(context),
            name = getMemberName(context),
            latitude = lat,
            longitude = lng,
            batteryPercent = battery,
            lastUpdatedTimestamp = time
        )
    }

    // Screen Time & App Usage stats (Consensual local aggregation via UsageStatsManager)
    fun getDailyAppUsage(context: Context): List<AppUsageInfo> {
        val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return emptyList()

        val calendar = Calendar.getInstance()
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        val startTime = calendar.timeInMillis
        val endTime = System.currentTimeMillis()

        val usageStatsList = usageStatsManager.queryUsageStats(
            UsageStatsManager.INTERVAL_DAILY,
            startTime,
            endTime
        ) ?: return emptyList()

        val pm = context.packageManager
        return usageStatsList
            .filter { it.totalTimeInForeground > 60000L } // More than 1 min
            .sortedByDescending { it.totalTimeInForeground }
            .take(10)
            .map {
                val appName = try {
                    pm.getApplicationLabel(pm.getApplicationInfo(it.packageName, 0)).toString()
                } catch (e: Exception) {
                    it.packageName.substringAfterLast(".")
                }
                AppUsageInfo(
                    packageName = it.packageName,
                    appName = appName,
                    usageTimeMillis = it.totalTimeInForeground,
                    lastTimeUsed = it.lastTimeUsed
                )
            }
    }

    fun getDemoMembers(): List<MemberData> {
        return listOf(
            MemberData(
                id = "sister-1",
                name = "Sister (College)",
                role = "MEMBER",
                latitude = 28.5457,
                longitude = 77.1928,
                accuracyMeters = 12f,
                speedKmh = 0f,
                batteryPercent = 78,
                isCharging = false,
                isOnline = true,
                currentActivity = "STATIONARY",
                currentPlace = "University Campus",
                lastUpdatedTimestamp = System.currentTimeMillis() - (5 * 60 * 1000) // 5 mins ago
            )
        )
    }

    fun getPresetGeofences(): List<GeofenceZone> {
        return listOf(
            GeofenceZone("geo-1", "University Campus", 28.5457, 77.1928, 400f, true),
            GeofenceZone("geo-2", "Home", 28.6139, 77.2090, 200f, true),
            GeofenceZone("geo-3", "Metro Station", 28.5520, 77.1980, 250f, true)
        )
    }
}
