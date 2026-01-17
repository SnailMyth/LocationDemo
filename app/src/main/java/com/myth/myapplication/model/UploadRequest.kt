package com.myth.myapplication.model


data class UploadRequest(
    val batch_id: String,      // session_id
    val group: String,         // config_id
    val device_id: String,
    val os: String = "android",
    val osv: String,
    val model: String,
    val locations: String     // JSON数组的字符串形式
)