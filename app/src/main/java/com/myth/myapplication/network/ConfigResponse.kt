package com.myth.myapplication.network

import com.myth.myapplication.model.ConfigGroup

data class ConfigResponse(
    val configs: List<ConfigGroup>
)