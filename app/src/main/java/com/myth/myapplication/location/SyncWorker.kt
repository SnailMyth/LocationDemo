package com.myth.myapplication.location

// sync/SyncWorker.kt

import android.content.Context
import android.os.PowerManager
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.gson.Gson
import com.myth.myapplication.database.AppDatabase
import com.myth.myapplication.event.UploadSuccessEvent
import com.myth.myapplication.model.LocationPoint
import com.myth.myapplication.model.UploadRequest
import com.myth.myapplication.network.NetManager
import com.myth.myapplication.utils.DeviceInfoUtils
import com.myth.myapplication.utils.LogUtils
import com.myth.myapplication.utils.UploadConstants
import kotlinx.coroutines.delay
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.greenrobot.eventbus.EventBus

class SyncWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    private val gson = Gson()
    private val wakeLockTag = "LocationDemo:SyncWorker"

    override suspend fun doWork(): Result {
        try {
            val powerManager = applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager
            val wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, wakeLockTag)
            wakeLock.acquire(60*1000L)

            try {
                // 一次性上传所有待上传的点
                syncAllPendingLocations()
                return Result.success()
            } finally {
                if (wakeLock.isHeld) {
                    wakeLock.release()
                }
            }
        } catch (e: Exception) {
            LogUtils.e("Error in SyncWorker",e)
            return Result.failure()  // 失败时不自动重试，由外部控制
        }
    }

    private suspend fun syncAllPendingLocations() {
        var retryCount = 0
        var success = false

        while (!success && retryCount < UploadConstants.MAX_RETRY_COUNT) {
            // 在每次重试前进行内存清理
            if (retryCount > 0) {
                Runtime.getRuntime().gc()
                delay(200)
            }

            val pendingCount = AppDatabase.getDatabase(applicationContext).locationPointDao().getPendingCount()

            if (pendingCount == 0) {
                LogUtils.d("No pending locations to sync")
                return
            }

            LogUtils.d("Found $pendingCount pending locations to sync")

            // 按组处理，每组内部也分批处理
            val pendingGroups = AppDatabase.getDatabase(applicationContext).locationPointDao().getPendingGroups()
            var allGroupsSuccess = true

            for (group in pendingGroups) {
                // 对每个组进行流式处理
                var offset = 0
                val batchSize = 10 // 进一步减少批次大小

                while (true) {
                    val pendingPoints = AppDatabase.getDatabase(applicationContext).locationPointDao()
                        .getPendingPointsByConfigWithOffset(
                            group.configId,
                            batchSize,
                            offset
                        )

                    if (pendingPoints.isEmpty()) break

                    val groupSuccess = uploadSingleBatch(pendingPoints, group.sessionId, group.configId)
                    if (!groupSuccess) {
                        allGroupsSuccess = false
                    }

                    offset += batchSize


                    delay(50) // 短暂延迟让GC生效
                }
            }

            if (allGroupsSuccess) {
                val remainingPendingCount = AppDatabase.getDatabase(applicationContext).locationPointDao().getPendingCount()
                if (remainingPendingCount == 0) {
                    success = true
                    LogUtils.d("All pending locations synced successfully")
                } else {
                    LogUtils.d("Remaining $remainingPendingCount points to sync in next round")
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
    }

    private suspend fun uploadSingleBatch(points: List<LocationPoint>, sessionId: String, configId: String): Boolean {
        try {
            // 添加批次大小检查
            if (points.size > 20) {
                LogUtils.w("Batch size too large: ${points.size}, consider reducing further")
            }

            val deviceInfo = DeviceInfoUtils.getDeviceInfo(applicationContext)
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
                val uuids = points.map { it.uuid }
                AppDatabase.getDatabase(applicationContext).locationPointDao().markUploaded(uuids)

                LogUtils.d("Successfully uploaded ${uuids.size} points for session $sessionId and config $configId in batch")

                EventBus.getDefault().post(UploadSuccessEvent(uuids.size, configId))

                // 上传成功后立即清理内存
                Runtime.getRuntime().gc()

                return true
            } else {
                LogUtils.w("Upload failed with code: ${response.code()}, message: ${response.message()}")
                return false
            }
        } catch (e: OutOfMemoryError) {
            LogUtils.e("OutOfMemoryError during upload", e)
            Runtime.getRuntime().gc()
            return false
        } catch (e: Exception) {
            LogUtils.e("Exception during upload", e)
            return false
        }
    }
}
