package com.familysafety.tracker.data.repository

import android.app.usage.UsageStatsManager
import android.content.Context
import android.util.Log
import com.familysafety.tracker.data.model.AppUsageInfo
import com.familysafety.tracker.data.model.GeofenceZone
import com.familysafety.tracker.data.model.MemberData
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.util.Calendar
import java.util.UUID

object FirebaseSafetyRepository {

    private const val TAG = "SafetyRepository"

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

    fun getConnectedCloudId(context: Context): String? {
        val prefs = context.getSharedPreferences("family_safe_prefs", Context.MODE_PRIVATE)
        return prefs.getString("parent_connected_code", null)
    }

    fun setConnectedCloudId(context: Context, code: String) {
        val prefs = context.getSharedPreferences("family_safe_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString("parent_connected_code", code.trim()).apply()
    }

    suspend fun syncMemberLocation(context: Context, memberData: MemberData) {
        // Save local backup
        saveLocalLocation(context, memberData)

        // Sync to cloud relay
        val roomId = SafetyCloudClient.createOrGetRoom(context, memberData)
        if (roomId != null) {
            SafetyCloudClient.pushUpdate(roomId, memberData)
            Log.d(TAG, "Location synced to cloud room: $roomId")
        }
    }

    suspend fun updateBatteryStatus(context: Context, batteryPct: Int, isCharging: Boolean) {
        val lastData = getLocalLastKnownLocation(context)
        val updated = lastData.copy(
            batteryPercent = batteryPct,
            isCharging = isCharging,
            lastUpdatedTimestamp = System.currentTimeMillis()
        )
        syncMemberLocation(context, updated)
    }

    suspend fun triggerSOS(context: Context, message: String) {
        val lastData = getLocalLastKnownLocation(context)
        val updated = lastData.copy(
            sosActive = true,
            sosMessage = message,
            lastUpdatedTimestamp = System.currentTimeMillis()
        )
        syncMemberLocation(context, updated)
    }

    suspend fun clearSOS(context: Context) {
        val lastData = getLocalLastKnownLocation(context)
        val updated = lastData.copy(
            sosActive = false,
            sosMessage = "",
            lastUpdatedTimestamp = System.currentTimeMillis()
        )
        syncMemberLocation(context, updated)
    }

    suspend fun logGeofenceEvent(context: Context, zoneId: String, transitionType: Int) {
        Log.i(TAG, "Geofence transition: zone=$zoneId, type=$transitionType")
    }

    // Realtime stream of member data for Parent UI via live cloud polling
    fun observeFamilyMembers(context: Context): Flow<List<MemberData>> = flow {
        while (true) {
            val connectedCode = getConnectedCloudId(context)
            if (!connectedCode.isNullOrBlank()) {
                val member = SafetyCloudClient.fetchMember(connectedCode)
                if (member != null) {
                    emit(listOf(member))
                } else {
                    emit(emptyList())
                }
            } else {
                emit(emptyList())
            }
            delay(6000L) // Polls every 6 seconds for live updates
        }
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
        val lat = prefs.getString("last_lat", "28.5457")?.toDoubleOrNull() ?: 28.5457
        val lng = prefs.getString("last_lng", "77.1928")?.toDoubleOrNull() ?: 77.1928
        val time = prefs.getLong("last_time", System.currentTimeMillis())
        val battery = prefs.getInt("last_battery", 90)

        return MemberData(
            id = getDeviceMemberId(context),
            name = getMemberName(context),
            latitude = lat,
            longitude = lng,
            batteryPercent = battery,
            lastUpdatedTimestamp = time
        )
    }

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
            .filter { it.totalTimeInForeground > 60000L }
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

    fun getPresetGeofences(): List<GeofenceZone> {
        return listOf(
            GeofenceZone("geo-1", "University Campus", 28.5457, 77.1928, 400f, true),
            GeofenceZone("geo-2", "Home", 28.6139, 77.2090, 200f, true),
            GeofenceZone("geo-3", "Metro Station", 28.5520, 77.1980, 250f, true)
        )
    }
}
