package com.myth.myapplication.model

data class StatusInfo(
    val session: String,
    val pending: String,
    val stats: String,
    val gpsStatus: String,
    val deviceId: String,
    val lastUpload: String,
    val groups: List<String>
)