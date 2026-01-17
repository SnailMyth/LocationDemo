package com.myth.myapplication.location

// location/TrackerManager.kt

import android.content.Context
import com.myth.myapplication.database.AppDatabase
import com.myth.myapplication.model.ConfigGroup
import com.myth.myapplication.utils.PreferencesManager
import kotlinx.coroutines.CoroutineScope
import java.lang.ref.WeakReference

class TrackerManager private constructor(
    context: Context,
    private val coroutineScope: CoroutineScope,
    private val syncEngine: SyncEngine
){

    // 使用 WeakReference 包装 Context
    private val contextRef = WeakReference(context.applicationContext)


    private val trackers = mutableMapOf<String, LocationTracker>()

    // 提供安全的 Context 访问方法
     fun getContext(): Context? {
        return contextRef.get()
    }


    companion object {
        @Volatile
        private var INSTANCE: TrackerManager? = null

        fun getInstance(
            context: Context,
            database: AppDatabase,
            coroutineScope: CoroutineScope,
            syncEngine: SyncEngine
        ): TrackerManager {
            return INSTANCE ?: synchronized(this) {
                val instance = TrackerManager(
                    context.applicationContext,  // 使用 ApplicationContext
                    coroutineScope,
                    syncEngine
                )
                INSTANCE = instance
                instance
            }
        }

        // 获取实例的方法
        fun getInstance(): TrackerManager? {
            return INSTANCE
        }
    }

    init {
        // 初始化默认的3组配置
        initializeDefaultTrackers()
    }


    private fun initializeDefaultTrackers() {
        getContext()?.let { context ->
            val defaultConfigs = PreferencesManager(context).getDefaultConfigs()
            defaultConfigs.forEach { config ->
                addConfig(config)
            }
        }
    }

    fun addConfig(config: ConfigGroup) {
        getContext()?.let { context ->
            val tracker = LocationTracker(context, config, coroutineScope,syncEngine)
            trackers[config.group] = tracker
        }
    }

    fun removeConfig(configId: String) {
        trackers[configId]?.let { tracker ->
            tracker.stopTracking()
            trackers.remove(configId)
        }
    }

    fun removeAllConfigs() {
        trackers.values.forEach { tracker ->
            tracker.stopTracking()
        }
        trackers.clear()
    }

    fun startTracking(configId: String, sessionId: String) {
        trackers[configId]?.startTracking(sessionId)
    }

    fun stopTracking(configId: String) {
        trackers[configId]?.stopTracking()
    }

    fun isTracking(configId: String): Boolean {
        if (configId !in trackers.keys) return false
        return trackers[configId]?.isTracking() == true
    }

    fun getAllConfigs(): List<String> {
        return trackers.keys.toList()
    }

    fun getTrackerSessionId(configId: String): String? {
        return trackers[configId]?.getCurrentSessionId()
    }

    fun startAllTrackers(sessionIds: Map<String, String>) {
        sessionIds.forEach { (configId, sessionId) ->
            startTracking(configId, sessionId)
        }
    }

    fun stopAllTrackers() {
        trackers.values.forEach { it.stopTracking() }
    }

    fun cleanup() {
        stopAllTrackers()
        trackers.clear()
        INSTANCE = null
    }
}
