package com.myth.myapplication.location

import android.content.Context
import com.myth.myapplication.database.AppDatabase
import com.myth.myapplication.model.LocationPoint
import com.myth.myapplication.utils.LogUtils
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.lang.ref.WeakReference

class LocationQueueManager(
    context: Context,
    private val syncEngine: SyncEngine
) {
    // 使用 WeakReference 包装 Context
    private val contextRef = WeakReference(context.applicationContext)

    private val queueScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val locationQueue = Channel<LocationPoint>(Channel.UNLIMITED)
    private val globalMutex = Mutex() // 全局互斥锁，确保串行化处理

    init {
        startQueueProcessor()
    }

    fun enqueueLocation(locationPoint: LocationPoint) {
        queueScope.launch {
            locationQueue.send(locationPoint)
        }
    }

    private fun startQueueProcessor() {
        queueScope.launch {
            locationQueue.consumeAsFlow().collect { locationPoint ->
                globalMutex.withLock { // 串行化所有处理操作
                    processLocationPoint(locationPoint)
                }
            }
        }
    }

    private suspend fun processLocationPoint(locationPoint: LocationPoint) {
        val context = getContext() ?: run {
            LogUtils.e("Context is null in LocationQueueManager")
            return
        }

        val database = AppDatabase.getDatabase(context)

        // 1. 先保存到数据库
        database.locationPointDao().insert(locationPoint)
        LogUtils.d("Saved location point with index: ${locationPoint.index}, config: ${locationPoint.configId}")

        // 2. 立即触发上传（在锁内确保串行化）
        LogUtils.d("Starting sync for location point with index: ${locationPoint.index}")
        syncEngine.performSync()
    }

    private fun getContext(): Context? {
        return contextRef.get()
    }

    fun shutdown() {
        queueScope.cancel()
    }
}
