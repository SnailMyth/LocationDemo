package com.myth.myapplication.model
// model/LocationPoint.kt

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.google.gson.annotations.SerializedName
import java.util.*

@Entity(tableName = "location_points")
data class LocationPoint(
    @PrimaryKey
    val uuid: String = UUID.randomUUID().toString(),
    @SerializedName("session_id")
    val sessionId: String,
    @SerializedName("config_id")
    val configId: String,

    // 位置信息
    val latitude: Double,      // 精度
    val longitude: Double,     // 纬度
    val altitude: Double,      // 海拔

    // 移动信息
    val bearingDegrees: Double,       // 导向（方位）
    val speedMetersPerSecond: Double, // 速度（米/秒）

    // 精确度信息（可选）
    val horizontalAccuracyMeters: Double?,    // 水平精确值
    val verticalAccuracyMeters: Double?,      // 垂直精确值
    val speedAccuracyMetersPerSecond: Double?, // 速度精确值
    val bearingAccuracyDegrees: Double?,      // 导向精确值

    // 时间信息
    val timestamp: Long,                           // 时间戳
    val elapsedRealtimeNs: Long,              // 相对于当前经过的实时时间（纳秒）

    // 扩展信息（可选）
    val extras: String?,           // 扩展信息，如 satellites 等
    val provider: String?,           // 扩展信息，如 satellites 等

    @SerializedName("is_uploaded")
    val isUploaded: Int = 0 // 0:未上传, 1:已上传
)
