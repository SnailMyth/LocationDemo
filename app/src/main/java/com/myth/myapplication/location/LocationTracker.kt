package com.myth.myapplication.location



import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.app.ActivityCompat
import com.google.gson.Gson
import com.myth.myapplication.database.AppDatabase
import com.myth.myapplication.event.LocationPointEvent
import com.myth.myapplication.model.ConfigGroup
import com.myth.myapplication.model.LocationPoint
import com.myth.myapplication.utils.DeviceInfoUtils
import com.myth.myapplication.utils.LogUtils
import com.myth.myapplication.utils.UploadConstants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.greenrobot.eventbus.EventBus
import java.lang.ref.WeakReference


class LocationTracker(
    context: Context,
    private val config: ConfigGroup,
    private val coroutineScope: CoroutineScope,
    private val locationQueueManager: LocationQueueManager  // 使用队列管理器
) {
    // 使用 WeakReference 包装 Context
    private val contextRef = WeakReference(context.applicationContext)

    // 提供安全的 Context 访问方法
    fun getContext(): Context? {
        return contextRef.get()
    }

    private val locationManager by lazy {
        val context = getContext() ?: throw IllegalStateException("Context is null")
        context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    }

    private var locationListener: LocationListener? = null
    private var currentSessionId: String? = null

    fun startTracking(sessionId: String) {
        currentSessionId = sessionId
        getContext()?.let { context ->
            if (ActivityCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) != PackageManager.PERMISSION_GRANTED &&
                ActivityCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }

            locationListener = createLocationListener()

            if(config.provider.isNotEmpty()){
                config.provider.forEach {
                    locationManager.requestLocationUpdates(
                        getProvider(it),
                        config.minTimeSeconds * 1000L,
                        config.minDistanceMeter.toFloat(),
                        locationListener!!
                    )
                }
            }else{
                //默认使用gps
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    0L,
                    1f,
                    locationListener!!
                )
            }

            LogUtils.d("${config.group} start tracking");
        }
    }

    fun getProvider(str: String): String {
        return when (str.lowercase()) {
            "gps" -> LocationManager.GPS_PROVIDER
            "network" -> LocationManager.NETWORK_PROVIDER
            "passive" -> LocationManager.PASSIVE_PROVIDER
            else -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    LocationManager.FUSED_PROVIDER
                } else {
                    LocationManager.GPS_PROVIDER
                }
            }
        }
    }

    fun stopTracking() {
        locationListener?.let {
            locationManager.removeUpdates(it)
            locationListener = null
        }
        currentSessionId = null
    }

    private fun createLocationListener(): LocationListener {
        return object : LocationListener {
            override fun onLocationChanged(location: Location) {
                LogUtils.d("LocationTracker:onLocationChanged: $location");
                if (currentSessionId != null) {
                    saveLocationPoint(location, currentSessionId!!)
                }
            }

            @Deprecated("Deprecated in API 29")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
                // 不需要处理状态变化
            }

            override fun onProviderEnabled(provider: String) {
                // 提供商启用
            }

            override fun onProviderDisabled(provider: String) {
                // 提供商禁用
            }
        }
    }

    private fun saveLocationPoint(location: Location, sessionId: String) {
        coroutineScope.launch(Dispatchers.IO) {
            try {
                getContext()?.let { context ->
                    val currentIndex = synchronized(UploadConstants) {
                        UploadConstants.locationIndex++
                    }

                    LogUtils.i("Successfully save config${config.group},sessionId:$sessionId,time:${location.time},p:${location.provider},index:$currentIndex")

                    val locationPoint = LocationPoint(
                        sessionId = sessionId,
                        configId = config.group,
                        latitude = location.latitude,
                        longitude = location.longitude,
                        altitude = location.altitude,
                        bearingDegrees = location.bearing.toDouble(),
                        speedMetersPerSecond = location.speed.toDouble(),
                        horizontalAccuracyMeters = location.accuracy.toDouble(),
                        verticalAccuracyMeters = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                            location.verticalAccuracyMeters.toDouble()
                        } else null,
                        speedAccuracyMetersPerSecond = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                            location.speedAccuracyMetersPerSecond.toDouble()
                        } else null,
                        bearingAccuracyDegrees = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                            location.bearingAccuracyDegrees.toDouble()
                        } else null,
                        timestamp = location.time,
                        provider = location.provider,
                        elapsedRealtimeNs = location.elapsedRealtimeNanos,
                        extras = Gson().toJson(mapOf("satellites" to (location.extras?.getInt("satellites", 0) ?: 0))),
                        uploadStatus = 0,
                        index = currentIndex
                    )

                    // 入队列，由队列管理器处理存储和上传
                    locationQueueManager.enqueueLocation(locationPoint)

                    // 发送位置点事件
                    EventBus.getDefault().post(LocationPointEvent(locationPoint))
                }
            } catch (e: Exception) {
                LogUtils.e("Error saving location point", e)
            }
        }
    }

    fun isTracking(): Boolean {
        return locationListener != null && currentSessionId != null
    }

    fun getCurrentSessionId(): String? {
        return currentSessionId
    }
}

