package com.myth.myapplication.model
// model/LocationPoint.kt

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.google.gson.annotations.SerializedName
import java.util.*

// 修改 LocationPoint 实体
@Entity(tableName = "location_points")
data class LocationPoint(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = UUID.randomUUID().toString(),
    val sessionId: String,
    val configId: String,
    val latitude: Double,
    val longitude: Double,
    val altitude: Double?,
    val bearingDegrees: Double?,
    val speedMetersPerSecond: Double?,
    val horizontalAccuracyMeters: Double?,
    val verticalAccuracyMeters: Double?,
    val speedAccuracyMetersPerSecond: Double?,
    val bearingAccuracyDegrees: Double?,
    val timestamp: Long,
    val provider: String?,
    val elapsedRealtimeNs: Long?,
    val extras: String?,
    val index: Int,
    val uploadStatus: Int = 0, // 新增状态字段: 0-待上传, 1-正在上传, 2-已上传
    val createdAt: Long = System.currentTimeMillis()
)

