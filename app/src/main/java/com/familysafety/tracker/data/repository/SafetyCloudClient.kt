package com.familysafety.tracker.data.repository

import android.content.Context
import android.util.Log
import com.familysafety.tracker.data.model.MemberData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object SafetyCloudClient {

    private const val TAG = "SafetyCloudClient"
    private const val API_BASE = "https://api.restful-api.dev/objects"

    fun getSavedCloudId(context: Context): String? {
        val prefs = context.getSharedPreferences("family_safe_prefs", Context.MODE_PRIVATE)
        return prefs.getString("cloud_room_id", null)
    }

    fun saveCloudId(context: Context, cloudId: String) {
        val prefs = context.getSharedPreferences("family_safe_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString("cloud_room_id", cloudId).apply()
    }

    suspend fun createOrGetRoom(context: Context, memberData: MemberData): String? = withContext(Dispatchers.IO) {
        val existingId = getSavedCloudId(context)
        if (!existingId.isNullOrBlank()) {
            return@withContext existingId
        }

        try {
            val url = URL(API_BASE)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
                doOutput = true
                connectTimeout = 8000
                readTimeout = 8000
            }

            val payload = JSONObject().apply {
                put("name", "FamilySafe-${memberData.name}")
                put("data", serializeMemberData(memberData))
            }

            OutputStreamWriter(conn.outputStream).use { it.write(payload.toString()) }

            if (conn.responseCode in 200..299) {
                val responseText = conn.inputStream.bufferedReader().use(BufferedReader::readText)
                val json = JSONObject(responseText)
                val newId = json.getString("id")
                saveCloudId(context, newId)
                Log.i(TAG, "Created new cloud room with ID: $newId")
                return@withContext newId
            } else {
                Log.e(TAG, "Failed to create room. HTTP ${conn.responseCode}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Network error creating cloud room", e)
        }
        return@withContext null
    }

    suspend fun pushUpdate(cloudId: String, memberData: MemberData): Boolean = withContext(Dispatchers.IO) {
        try {
            val url = URL("$API_BASE/$cloudId")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "PUT"
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
                doOutput = true
                connectTimeout = 8000
                readTimeout = 8000
            }

            val payload = JSONObject().apply {
                put("name", "FamilySafe-${memberData.name}")
                put("data", serializeMemberData(memberData))
            }

            OutputStreamWriter(conn.outputStream).use { it.write(payload.toString()) }

            val success = conn.responseCode in 200..299
            if (success) {
                Log.d(TAG, "Successfully synced coordinates to cloud room: $cloudId")
            } else {
                Log.w(TAG, "Failed to push update. HTTP ${conn.responseCode}")
            }
            return@withContext success
        } catch (e: Exception) {
            Log.e(TAG, "Error pushing update to cloud", e)
            return@withContext false
        }
    }

    suspend fun fetchMember(cloudId: String): MemberData? = withContext(Dispatchers.IO) {
        try {
            val url = URL("$API_BASE/$cloudId")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
                connectTimeout = 8000
                readTimeout = 8000
            }

            if (conn.responseCode in 200..299) {
                val responseText = conn.inputStream.bufferedReader().use(BufferedReader::readText)
                val json = JSONObject(responseText)
                if (json.has("data")) {
                    val data = json.getJSONObject("data")
                    return@withContext deserializeMemberData(cloudId, data)
                }
            } else {
                Log.w(TAG, "Failed to fetch room. HTTP ${conn.responseCode}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching from cloud room", e)
        }
        return@withContext null
    }

    private fun serializeMemberData(member: MemberData): JSONObject {
        return JSONObject().apply {
            put("id", member.id)
            put("name", member.name)
            put("role", member.role)
            put("lat", member.latitude)
            put("lng", member.longitude)
            put("accuracy", member.accuracyMeters.toDouble())
            put("speed", member.speedKmh.toDouble())
            put("battery", member.batteryPercent)
            put("charging", member.isCharging)
            put("online", member.isOnline)
            put("activity", member.currentActivity)
            put("place", member.currentPlace)
            put("timestamp", member.lastUpdatedTimestamp)
            put("sos", member.sosActive)
            put("sosMsg", member.sosMessage)
        }
    }

    private fun deserializeMemberData(id: String, obj: JSONObject): MemberData {
        return MemberData(
            id = id,
            name = obj.optString("name", "Sister"),
            role = obj.optString("role", "MEMBER"),
            latitude = obj.optDouble("lat", 0.0),
            longitude = obj.optDouble("lng", 0.0),
            accuracyMeters = obj.optDouble("accuracy", 0.0).toFloat(),
            speedKmh = obj.optDouble("speed", 0.0).toFloat(),
            batteryPercent = obj.optInt("battery", 100),
            isCharging = obj.optBoolean("charging", false),
            isOnline = (System.currentTimeMillis() - obj.optLong("timestamp", 0L)) < (15 * 60 * 1000), // online if within 15 min
            currentActivity = obj.optString("activity", "STATIONARY"),
            currentPlace = obj.optString("place", "University Campus"),
            lastUpdatedTimestamp = obj.optLong("timestamp", System.currentTimeMillis()),
            sosActive = obj.optBoolean("sos", false),
            sosMessage = obj.optString("sosMsg", "")
        )
    }
}
