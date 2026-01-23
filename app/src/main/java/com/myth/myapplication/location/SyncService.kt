package com.myth.myapplication.location

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.google.gson.Gson
import com.myth.myapplication.R
import com.myth.myapplication.database.AppDatabase
import com.myth.myapplication.event.UploadSuccessEvent
import com.myth.myapplication.model.LocationPoint
import com.myth.myapplication.model.UploadRequest
import com.myth.myapplication.network.NetManager
import com.myth.myapplication.utils.DeviceInfoUtils
import com.myth.myapplication.utils.LogUtils
import com.myth.myapplication.utils.UploadConstants
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.greenrobot.eventbus.EventBus

class SyncService : Service() {

    private val wakeLockTag = "LocationDemo:SyncService"
    private var wakeLock: PowerManager.WakeLock? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())


    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            createNotificationChannel()
        }
        acquireWakeLock()
        startSyncLoop()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundIfNeeded()
        return START_STICKY // 服务被杀死后会重启
    }

    private fun startForegroundIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notification = createNotification()
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun acquireWakeLock() {
        val powerManager = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, wakeLockTag)
        wakeLock?.acquire(60 * 1000L) // 持续一小时
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Location Sync Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Location data sync service"
            }

            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Location Sync Service")
            .setContentText("Syncing location data...")
            .setSmallIcon(R.drawable.ic_logo) // 需要一个通知图标
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun startSyncLoop() {
        scope.launch {
            while (isActive) {
                try {
                    syncAllPendingLocations()

                    // 等待10秒后再次检查
                    delay(10000L)
                } catch (e: Exception) {
                    LogUtils.e("Error in sync loop", e)
                    delay(5000L) // 出错时稍短的等待时间
                }
            }
        }
    }

    // 在 SyncService 和 SyncWorker 中使用相同的逻辑
    private suspend fun syncAllPendingLocations() {
        val pendingCount = AppDatabase.getDatabase(this).locationPointDao().getPendingCount()

        if (pendingCount > 0) {
            LogUtils.d("Found $pendingCount pending locations to sync")

            var retryCount = 0
            var success = false

            while (!success && retryCount < UploadConstants.MAX_RETRY_COUNT) {
                if (retryCount > 0) {
                    Runtime.getRuntime().gc()
                    delay(200)
                }

                // 按顺序获取配置-会话对
                val pendingConfigSessions = AppDatabase.getDatabase(this).locationPointDao()
                    .getPendingConfigSessionsOrdered()

                var allSessionsSuccess = true

                for (configSession in pendingConfigSessions) {
                    var hasMore = true
                    var lastProcessedIndex = -1 // 使用索引跟踪，避免分页问题

                    while (hasMore) {
                        // 按索引顺序获取待上传点
                        val pendingPoints = AppDatabase.getDatabase(this).locationPointDao()
                            .getPendingPointsInOrder(
                                configSession.configId,
                                configSession.sessionId,
                                20 // 批次大小
                            )

                        if (pendingPoints.isEmpty()) {
                            hasMore = false
                            break
                        }

                        // 标记为正在上传
                        val uuids = pendingPoints.map { it.uuid }
                        AppDatabase.getDatabase(this).locationPointDao().markUploading(uuids)

                        val sessionSuccess = uploadSingleBatch(pendingPoints, configSession.sessionId, configSession.configId)
                        if (!sessionSuccess) {
                            allSessionsSuccess = false
                            hasMore = false
                            // 恢复为待上传状态
                            AppDatabase.getDatabase(this).locationPointDao().markPending(uuids)
                        } else {
                            // 成功上传后删除记录
                            AppDatabase.getDatabase(this).locationPointDao().deleteUploaded(uuids)
                            // 更新最后处理的索引
                            lastProcessedIndex = pendingPoints.maxOfOrNull { it.index } ?: lastProcessedIndex
                        }

                        delay(50)
                    }
                }

                if (allSessionsSuccess) {
                    val remainingCount = AppDatabase.getDatabase(this).locationPointDao().getPendingCount()
                    if (remainingCount == 0) {
                        success = true
                        LogUtils.d("All locations synced successfully")
                    } else {
                        LogUtils.d("Remaining $remainingCount points to sync in next round")
                    }
                } else {
                    retryCount++
                    if (retryCount < UploadConstants.MAX_RETRY_COUNT) {
                        LogUtils.w("Upload failed, retrying after ${UploadConstants.RETRY_DELAY_MS}ms, attempt $retryCount/${UploadConstants.MAX_RETRY_COUNT}")
                        delay(UploadConstants.RETRY_DELAY_MS)
                    } else {
                        LogUtils.e("Upload failed after ${UploadConstants.MAX_RETRY_COUNT} attempts")
                    }
                }
            }
        } else {
            LogUtils.d("No pending locations to sync")
        }
    }


    private suspend fun uploadSingleBatch(points: List<LocationPoint>, sessionId: String, configId: String): Boolean {
        // 复用原SyncWorker中的uploadSingleBatch方法逻辑
        return try {
            // 添加批次大小检查
            if (points.size > 20) {
                LogUtils.w("Batch size too large: ${points.size}, consider reducing further")
            }


            val gson = Gson()
            val deviceInfo = DeviceInfoUtils.getDeviceInfo(this)
            val locationsJson = gson.toJson(points)

            // 检查 JSON 大小
            if (locationsJson.toByteArray().size > 50 * 1024) { // 50KB
                LogUtils.w("JSON payload too large: ${locationsJson.toByteArray().size} bytes")
                return false
            }

            val request = UploadRequest(
                batch_id = sessionId,
                group = configId,
                device_id = deviceInfo.deviceId,
                osv = deviceInfo.osVersion,
                model = deviceInfo.model,
                locations = locationsJson
            )

            val json = gson.toJson(request)
            val requestBody = json.toRequestBody("application/json".toMediaType())

            val response = NetManager.getApiService().uploadLocations(requestBody)

            if (response.isSuccessful) {
                LogUtils.d("Successfully uploaded ${points.size} points for session $sessionId and config$configId in batch [${points.map { it.index  }.joinToString(",")}]")
                EventBus.getDefault().post(UploadSuccessEvent(points.size, configId))

                // 上传成功后立即清理内存
                Runtime.getRuntime().gc()

                true
            } else {
                LogUtils.d("Upload failed with code: ${response.code()}, message: ${response.message()}")
                false
            }
        } catch (e: OutOfMemoryError) {
            LogUtils.e("OutOfMemoryError during upload", e)
            Runtime.getRuntime().gc()
            false
        } catch (e: Exception) {
            LogUtils.e("Exception during upload", e)
            false
        }
    }

    private fun releaseWakeLock() {
        if (wakeLock?.isHeld == true) {
            wakeLock?.release()
        }
        wakeLock = null
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
        releaseWakeLock()
    }

    companion object {
        const val ACTION_START = "com.myth.myapplication.location.SyncService.START"
        const val ACTION_STOP = "com.myth.myapplication.location.SyncService.STOP"

        private const val CHANNEL_ID = "LocationSyncChannel"
        private const val NOTIFICATION_ID = 1001
    }
}
