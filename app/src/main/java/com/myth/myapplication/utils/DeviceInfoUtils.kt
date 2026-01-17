package com.myth.myapplication.utils

// utils/DeviceInfoUtils.kt

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import java.util.*

object DeviceInfoUtils {

    data class DeviceInfo(
        val deviceId: String,
        val osVersion: String,
        val model: String
    )

    fun getDeviceInfo(context: Context): DeviceInfo {
        val deviceId = getDeviceId(context)
        val osVersion = Build.VERSION.RELEASE
        val model = "${Build.MANUFACTURER} ${Build.MODEL}"

        return DeviceInfo(deviceId, osVersion, model)
    }

    private fun getDeviceId(context: Context): String {
        // 这里使用Android ID作为设备ID，实际应用中可能需要其他标识符
        return Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
            ?: UUID.randomUUID().toString()
    }

    fun getBatteryLevel(context: Context): Float {
        val batteryIntent = context.registerReceiver(null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        )

        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1

        return if (level == -1 || scale == -1) {
            -1f
        } else {
            level.toFloat() / scale.toFloat()
        }
    }
}
