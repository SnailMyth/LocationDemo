package com.myth.myapplication.location
// sync/SyncEngine.kt

import android.content.Context
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.google.common.util.concurrent.FutureCallback
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.myth.myapplication.database.AppDatabase
import com.myth.myapplication.utils.LogUtils
import com.myth.myapplication.utils.UploadConstants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

sealed class UploadResult {
    data class Success(val count: Int) : UploadResult()
    data class Failure(val code: Int, val message: String) : UploadResult()
}

class SyncEngine(
    private val context: Context,
    private val database: AppDatabase,
) {
    private var isSyncing = false
    private var hasPendingSync = false

    // 添加协程作用域
    private val scope = CoroutineScope(Dispatchers.IO)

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
        // 现在只是设置同步状态，不调度周期性任务
        isSyncing = true
    }

    fun stopSync() {
        isSyncing = false
        unregisterNetworkReceiver()
    }

    private fun unregisterNetworkReceiver() {
        try {
            context.unregisterReceiver(networkReceiver)
        } catch (e: IllegalArgumentException) {
            // Receiver was not registered
        }
    }

    suspend fun checkAndTriggerBatchSync() {
        val pendingCount = database.locationPointDao().getPendingCount()
        if (pendingCount >= UploadConstants.BATCH_SIZE) {
            triggerImmediateSync()
        }
    }

    fun triggerImmediateSync() {
        if (!isSyncing) {
            startSyncJob()
        } else {
            hasPendingSync = true
        }
    }

    private fun startSyncJob() {
        isSyncing = true

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
            .build()

        val syncRequest = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context)
            .enqueue(syncRequest)

        // 使用 ListenableFuture 来监听工作状态
        val future: ListenableFuture<WorkInfo> = WorkManager.getInstance(context)
            .getWorkInfoById(syncRequest.id)

        Futures.addCallback(future, object : FutureCallback<WorkInfo> {
            override fun onSuccess(result: WorkInfo?) {
                onSyncJobCompleted(true)
            }

            override fun onFailure(t: Throwable) {
                onSyncJobCompleted(false)
            }
        }, MoreExecutors.directExecutor())
    }

    fun onSyncJobCompleted(success: Boolean) {
        LogUtils.d("onSyncJobCompleted : $success")
        isSyncing = false

        if (hasPendingSync) {
            hasPendingSync = false
            triggerImmediateSync()
        }
    }

    suspend fun checkAndTriggerColdStartSync() {
        val pendingCount = database.locationPointDao().getPendingCount()
        if (pendingCount > 0) {
            LogUtils.d("Cold start: Found $pendingCount pending locations, triggering immediate sync")
            triggerImmediateSync()
        }
    }
}

fun <T> LiveData<T>.observeOnce(observer: (T) -> Unit) {
    val internalObserver = object : Observer<T> {
        override fun onChanged(value: T) {
            removeObserver(this)
            observer(value)
        }
    }
    observeForever(internalObserver)
}

