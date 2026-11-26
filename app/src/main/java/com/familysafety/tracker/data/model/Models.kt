package com.familysafety.tracker.data.model

data class MemberData(
    val id: String = "",
    val name: String = "",
    val role: String = "MEMBER", // "PARENT" or "MEMBER"
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Float = 0f,
    val speedKmh: Float = 0f,
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val isOnline: Boolean = true,
    val currentActivity: String = "STATIONARY", // "STATIONARY", "WALKING", "IN_VEHICLE"
    val currentPlace: String = "Unknown", // e.g. "Campus Library", "Home"
    val lastUpdatedTimestamp: Long = System.currentTimeMillis(),
    val sosActive: Boolean = false,
    val sosMessage: String = ""
)

data class GeofenceZone(
    val id: String = "",
    val name: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val radiusMeters: Float = 200f,
    val isSafeZone: Boolean = true
)

data class AppUsageInfo(
    val packageName: String = "",
    val appName: String = "",
    val usageTimeMillis: Long = 0L,
    val lastTimeUsed: Long = 0L
)
