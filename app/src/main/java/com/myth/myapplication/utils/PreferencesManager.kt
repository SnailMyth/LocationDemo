package com.myth.myapplication.utils

// utils/PreferencesManager.kt


import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.myth.myapplication.model.ConfigGroup

class PreferencesManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("location_demo_prefs", Context.MODE_PRIVATE)
    private val gson = Gson()

    companion object {
        private const val KEY_CONFIGS = "configs"
        private const val KEY_IS_RUNNING = "is_running"
        private const val KEY_SESSIONS_BY_CONFIG = "sessions_by_config"
    }

    fun saveConfigs(configs: List<ConfigGroup>) {
        val json = gson.toJson(configs)
        prefs.edit().putString(KEY_CONFIGS, json).apply()
    }

    fun loadConfigs(): List<ConfigGroup> {
        val json = prefs.getString(KEY_CONFIGS, null) ?: return emptyList()
        val type = object : TypeToken<List<ConfigGroup>>() {}.type
        return try {
            gson.fromJson(json, type)
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    fun saveIsRunning(isRunning: Boolean) {
        prefs.edit().putBoolean(KEY_IS_RUNNING, isRunning).apply()
    }

    fun loadIsRunning(): Boolean {
        return prefs.getBoolean(KEY_IS_RUNNING, false)
    }

    fun saveSessionsByConfig(sessions: Map<String, String>) {
        val json = gson.toJson(sessions)
        prefs.edit().putString(KEY_SESSIONS_BY_CONFIG, json).apply()
    }

    fun loadSessionsByConfig(): Map<String, String> {
        val json = prefs.getString(KEY_SESSIONS_BY_CONFIG, null) ?: return emptyMap()
        val type = object : TypeToken<Map<String, String>>() {}.type
        return try {
            gson.fromJson(json, type)
        } catch (e: Exception) {
            e.printStackTrace()
            emptyMap()
        }
    }

    fun clearRunningState() {
        prefs.edit()
            .remove(KEY_IS_RUNNING)
            .remove(KEY_SESSIONS_BY_CONFIG)
            .apply()
    }

    fun getDefaultConfigs(): List<ConfigGroup> {
        return listOf(
            ConfigGroup(UploadConstants.GROUP_NAME_1, 0, 0.0), // GPS高精度
            ConfigGroup(UploadConstants.GROUP_NAME_2, 10, 10.0), // 网络定位，距离过滤10米
            ConfigGroup(UploadConstants.GROUP_NAME_3, 50, 50.0)  // 低功耗定位，距离过滤50米
        )
    }
}
