package com.myth.myapplication.location

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import com.myth.myapplication.database.AppDatabase
import com.myth.myapplication.utils.LogUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class SyncEngine(
    private val context: Context,
    private val database: AppDatabase,
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val syncMutex = Mutex() // 上传互斥锁

    // 注册网络变化广播接收器
    private val networkReceiver = NetworkStateReceiver { isOnline ->
        if (isOnline) {
            checkCurrentNetworkAndPendingUploads()
        }
    }

    init {
        registerNetworkReceiver()
    }

    private fun registerNetworkReceiver() {
        val filter = IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION)
        context.registerReceiver(networkReceiver, filter)
    }

    private fun checkCurrentNetworkAndPendingUploads() {
        scope.launch {
            val networkAvailable = isNetworkAvailable()

            if (networkAvailable) {
                triggerImmediateSync()
            }
        }
    }

    private fun isNetworkAvailable(): Boolean {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNetwork = connectivityManager.activeNetwork
        val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork)
        return capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }

    fun startSync() {
        startSyncService()
    }

    fun stopSync() {
        stopSyncService()
        unregisterNetworkReceiver()
    }

    private fun unregisterNetworkReceiver() {
        try {
            context.unregisterReceiver(networkReceiver)
        } catch (e: IllegalArgumentException) {
            // Receiver was not registered
        }
    }

    fun triggerImmediateSync() {
        scope.launch {
            startSyncService()
        }
    }

    // 新增 performSync 方法，用于队列管理器调用
    suspend fun performSync() {
        syncMutex.withLock { // 确保同时只有一个同步操作
            val pendingCount = database.locationPointDao().getPendingCount()
            if (pendingCount > 0) {
                LogUtils.d("Starting sync operation for $pendingCount pending locations")
                startSyncService()
            } else {
                LogUtils.d("No pending locations to sync")
            }
        }
    }

    private fun startSyncService() {
        val intent = Intent(context, SyncService::class.java).apply {
            action = SyncService.ACTION_START
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // API 26+ 使用 startForegroundService
            context.startForegroundService(intent)
        } else {
            // API < 26 使用普通 startService
            context.startService(intent)
        }
    }

    private fun stopSyncService() {
        val intent = Intent(context, SyncService::class.java).apply {
            action = SyncService.ACTION_STOP
        }
        context.stopService(intent)
    }

    suspend fun checkAndTriggerColdStartSync() {
        val pendingCount = database.locationPointDao().getPendingCount()
        if (pendingCount > 0) {
            LogUtils.d("Cold start: Found $pendingCount pending locations, triggering immediate sync")
            triggerImmediateSync()
        }
    }
}
