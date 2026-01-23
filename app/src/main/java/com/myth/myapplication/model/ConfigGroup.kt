package com.myth.myapplication.model

import com.google.gson.annotations.SerializedName

data class ConfigGroup(
    val group: String, // config_id
    @SerializedName("min_time_seconds")
    val minTimeSeconds: Int,
    @SerializedName("min_distance_metre")
    val minDistanceMeter: Double,
    @SerializedName("provider")
    val provider: List<String> = emptyList(),
    @Transient
    var lastPosition: LocationPoint? = null,
    @Transient
    var uploadNum: Int = 0,
)