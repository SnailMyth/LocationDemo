package com.myth.myapplication.model

import com.google.gson.annotations.SerializedName
import kotlinx.serialization.SerialName

data class GpsStatusData (
    @SerializedName("batch_id")
    val batchId: String,
    @SerializedName("device_id")
    val deviceId: String,
    val os: String = "android",
    val osv: String,
    val model: String,
    val gps: String     // JSON数组的字符串形式
)