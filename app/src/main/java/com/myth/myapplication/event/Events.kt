package com.myth.myapplication.event

import com.myth.myapplication.model.LocationPoint

// 上传成功事件
data class UploadSuccessEvent(
    val count: Int,
    val configId: String
)

// 上传失败事件
data class UploadFailureEvent(
    val code: Int,
    val message: String,
    val configId: String
)

// 位置点事件
data class LocationPointEvent(
    val locationPoint: LocationPoint
)