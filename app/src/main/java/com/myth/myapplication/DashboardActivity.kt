package com.myth.myapplication

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.annotation.RequiresPermission
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.gson.Gson
import com.gyf.immersionbar.ImmersionBar
import com.myth.myapplication.database.AppDatabase
import com.myth.myapplication.event.LocationPointEvent
import com.myth.myapplication.event.UploadFailureEvent
import com.myth.myapplication.event.UploadSuccessEvent
import com.myth.myapplication.location.GpsStatusMonitor
import com.myth.myapplication.location.LocationService
import com.myth.myapplication.location.SyncEngine
import com.myth.myapplication.location.TrackerManager
import com.myth.myapplication.model.ConfigGroup
import com.myth.myapplication.model.GpsStatusData
import com.myth.myapplication.model.LocationPoint
import com.myth.myapplication.model.StatusInfo
import com.myth.myapplication.network.NetManager
import com.myth.myapplication.network.NetworkManager
import com.myth.myapplication.ui.adapter.ConfigAdapter
import com.myth.myapplication.utils.DeviceInfoUtils
import com.myth.myapplication.utils.LogUtils
import com.myth.myapplication.utils.PreferencesManager
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import java.io.File
import java.util.UUID
import androidx.core.graphics.drawable.toDrawable
import androidx.core.graphics.toColorInt

class DashboardActivity : AppCompatActivity(), GpsStatusMonitor.GpsStatusCallback {

    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: ConfigAdapter
    private lateinit var trackerManager: TrackerManager
    private lateinit var syncEngine: SyncEngine
    private lateinit var preferencesManager: PreferencesManager

    private lateinit var networkManager: NetworkManager

    private lateinit var gpsMonitor: GpsStatusMonitor
    var uploadedCount = 0;
    private val coroutineScope = MainScope()
    private val database by lazy { AppDatabase.Companion.getDatabase(this) }

    private val locationPermissionCode = 1001

    var isGpsOn = false

    private lateinit var gpsUploadSessionId:String;

    private var allConfigs: List<ConfigGroup> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_dashboard)
        initImmersion()
        gpsUploadSessionId = generateSessionId();
        initializeComponents()
        clearData()
        setupViews()

        // 注册 EventBus
        EventBus.getDefault().register(this)
        loadConfigs()
        checkPermission()
    }

    fun clearData(){
        coroutineScope.launch {
            database.locationPointDao().deleteAll()
        }
    }

    fun checkPermission() {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            // 权限未授予，请求权限
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
                locationPermissionCode
            )
        } else {
            // 权限已授予，执行操作
            // 例如启动定位服务
            initGspListener()

        }
    }

    @RequiresPermission(Manifest.permission.ACCESS_FINE_LOCATION)
    fun initGspListener() {
        gpsMonitor = GpsStatusMonitor(this)
        gpsMonitor.startMonitoring(this)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String?>,
        grantResults: IntArray,
        deviceId: Int
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults, deviceId)
        if (requestCode == locationPermissionCode) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                // 权限已授予，执行操作
                // 例如启动定位服务
                gpsMonitor = GpsStatusMonitor(this)
            } else {
                Toast.makeText(this, "请授予定位权限", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun updateUIForNewLocation(locationPoint: LocationPoint) {
        // 更新状态信息
        updateStatus()

        // 更新对应配置组的UI显示
        updateConfigStats(locationPoint)
    }

    private fun updateConfigStats(locationPoint: LocationPoint) {
        // 在主线程中更新UI
        runOnUiThread {
            // 这里可以根据需要更新对应配置组的统计信息
            // 比如更新该组的收集点数、最后更新时间等
            adapter.updateConfigStats(locationPoint)
        }
    }

    private fun setupViews() {
        recyclerView = findViewById(R.id.recyclerView)
        recyclerView.layoutManager = LinearLayoutManager(this)
        // 创建1dp高的黑色分隔线
        val divider = "#000000".toColorInt().toDrawable() // 黑色
        val dividerHeight = (1 * resources.displayMetrics.density).toInt() // 1dp转像素
        divider.setBounds(0, 0, recyclerView.width, dividerHeight)

        val itemDecoration = object : RecyclerView.ItemDecoration() {
            override fun onDrawOver(c: Canvas, parent: RecyclerView, state: RecyclerView.State) {
                val left = parent.paddingLeft
                val right = parent.width - parent.paddingRight

                for (i in 0 until parent.childCount) {
                    val child = parent.getChildAt(i)
                    val params = child.layoutParams as RecyclerView.LayoutParams

                    val top = child.bottom + params.bottomMargin
                    val bottom = top + dividerHeight

                    divider.setBounds(left, top, right, bottom)
                    divider.draw(c)
                }
            }
        }

        recyclerView.addItemDecoration(itemDecoration)

        adapter = ConfigAdapter(
            onToggle = { configId, isChecked ->
                toggleConfig(configId, isChecked)
            },
            onStartAll = {
                // 触发上传未上传的点
                syncEngine.triggerImmediateSync()
                startAllTrackers()
            },
            onStopAll = {
                // 触发上传未上传的点
                syncEngine.triggerImmediateSync()
                stopAllTrackers()
            },
            onExportLogs = {
                exportLogs(       LogUtils.getLogFiles(this))
            },
            onClearLogs = {
                clearLogs()
            },
            onCopyDeviceId = {
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val data = DeviceInfoUtils.getDeviceInfo(this).deviceId
                val clip = ClipData.newPlainText("Device ID", data)
                clipboard.setPrimaryClip(clip)
                Toast.makeText(this, "已复制设备ID", Toast.LENGTH_SHORT).show()
            },
            onExportError = {
                exportLogs(       LogUtils.getCrashLogFiles(this))
            }
        )
        recyclerView.adapter = adapter
    }

    private fun initializeComponents() {

        networkManager = NetworkManager(this)
        preferencesManager = PreferencesManager(this)

        syncEngine = SyncEngine(this, database)
        trackerManager = TrackerManager.getInstance(this, database, coroutineScope, syncEngine)
    }

    fun initImmersion() {
        ImmersionBar.with(this)
            .autoDarkModeEnable(true)
            .statusBarDarkFont(true)
            .titleBar(findViewById<View>(R.id.top))
            .transparentNavigationBar()
            .init();
    }

    // ui/DashboardActivity.kt
    private fun loadConfigs() {
        coroutineScope.launch {
            showLoading("加载配置中…")

            try {
                // 尝试从网络获取配置
                val deviceInfo = DeviceInfoUtils.getDeviceInfo(this@DashboardActivity)
                val response = NetManager.getApiService().getConfig(
                    deviceInfo.deviceId.replace("-", ""),
                    deviceInfo.osVersion,
                    deviceInfo.model,
                )

                val configs =
                    if (response.isSuccessful && response.body()?.configs?.isNotEmpty() == true) {
                        val fetchedConfigs = response.body()!!.configs
                        preferencesManager.saveConfigs(fetchedConfigs)
                        Toast.makeText(
                            this@DashboardActivity,
                            "已从网络获取配置",
                            Toast.LENGTH_SHORT
                        ).show()
                        fetchedConfigs
                    } else {
                        // 尝试从本地缓存获取
                        val cachedConfigs = preferencesManager.loadConfigs()
                        if (cachedConfigs.isNotEmpty()) {
                            Toast.makeText(
                                this@DashboardActivity,
                                "已从本地缓存获取上一次配置",
                                Toast.LENGTH_SHORT
                            ).show()
                            cachedConfigs
                        } else {
                            // 使用默认配置
                            val defaultConfigs = preferencesManager.getDefaultConfigs()
                            Toast.makeText(
                                this@DashboardActivity,
                                "使用默认配置",
                                Toast.LENGTH_SHORT
                            ).show()
                            defaultConfigs
                        }
                    }

                // 清除现有配置并重新添加
                trackerManager.removeAllConfigs()
                configs.forEach { config ->
                    trackerManager.addConfig(config)
                }

                // 更新UI
                updateConfigList(configs)

                // 检查是否需要恢复之前的运行状态
//                restorePreviousState()

                // 检查是否有待上传的数据，如果有则触发冷启动同步
                syncEngine.checkAndTriggerColdStartSync()

            } catch (e: Exception) {
                LogUtils.e("Error loading configs", e)
                Toast.makeText(
                    this@DashboardActivity,
                    "加载配置失败: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()

                // 尝试从本地缓存获取
                val cachedConfigs = preferencesManager.loadConfigs()
                val configs = if (cachedConfigs.isNotEmpty()) {
                    Toast.makeText(
                        this@DashboardActivity,
                        "已从本地缓存获取上一次配置",
                        Toast.LENGTH_SHORT
                    ).show()
                    cachedConfigs
                } else {
                    // 使用默认配置
                    val defaultConfigs = preferencesManager.getDefaultConfigs()
                    Toast.makeText(this@DashboardActivity, "使用默认配置", Toast.LENGTH_SHORT)
                        .show()
                    defaultConfigs
                }

                // 清除现有配置并重新添加
                trackerManager.removeAllConfigs()
                configs.forEach { config ->
                    trackerManager.addConfig(config)
                }

                updateConfigList(configs)
                restorePreviousState()
            } finally {
                hideLoading()
            }
        }
    }

    private fun updateConfigList(configs: List<ConfigGroup>) {
        allConfigs = configs
        adapter.updateConfigs(configs)
        updateStatus()
    }



    private fun restorePreviousState() {
        if (preferencesManager.loadIsRunning()) {
            val sessions = preferencesManager.loadSessionsByConfig()
            if (sessions.isNotEmpty()) {
                sessions.forEach { (configId, sessionId) ->
                    if (trackerManager.getAllConfigs().contains(configId)) {
                        trackerManager.startTracking(configId, sessionId)
                    }
                }
                updateStatus()
            }
        }
    }

    private fun startAllTrackers() {
        if (!checkLocationPermissions()) {
            return
        }

        val configIds = trackerManager.getAllConfigs()
        val newSessions = mutableMapOf<String, String>()

        configIds.forEach { configId ->
            val sessionId = generateSessionId()
            newSessions[configId] = sessionId
        }

        trackerManager.startAllTrackers(newSessions)
        preferencesManager.saveIsRunning(true)
        preferencesManager.saveSessionsByConfig(newSessions)

        updateStatus()
        adapter.updateSessionId(newSessions)
        adapter.updateTrackStatus()

        // 启动前台服务以确保后台定位
        startLocationService()
    }

    private fun stopAllTrackers() {
        trackerManager.stopAllTrackers()
        preferencesManager.clearRunningState()

        updateStatus()
        // 停止前台服务
        stopLocationService()
        adapter.updateTrackStatus()
    }


    private fun toggleConfig(configId: String, enable: Boolean) {
        if (enable) {
            if (!checkLocationPermissions()) {
                return
            }

            val sessionId = generateSessionId()
            trackerManager.startTracking(configId, sessionId)

            // 更新运行状态
            val currentSessions = preferencesManager.loadSessionsByConfig().toMutableMap()
            currentSessions[configId] = sessionId
            preferencesManager.saveSessionsByConfig(currentSessions)
            preferencesManager.saveIsRunning(true)

            startLocationService()
        } else {
            trackerManager.stopTracking(configId)

            // 更新运行状态
            val currentSessions = preferencesManager.loadSessionsByConfig().toMutableMap()
            currentSessions.remove(configId)

            if (currentSessions.isEmpty()) {
                preferencesManager.clearRunningState()
                stopLocationService()
            } else {
                preferencesManager.saveSessionsByConfig(currentSessions)
            }
        }

        updateStatus()
    }

    private fun updateStatus(int: Int? = null) {
        coroutineScope.launch {
            val status = getStatusInfo()
            adapter.updateStatus(status)
        }
    }

    /**
     *  type 0.pending,1.uploaded
     */
    private fun updateGroupNum(group:String,num:Int){
        adapter.updateConfigNum(group,num)
    }


    private suspend fun getStatusInfo(): StatusInfo {
        val runningTrackers = trackerManager.getAllConfigs()
            .filter { trackerManager.isTracking(it) }
            .mapNotNull { configId -> trackerManager.getTrackerSessionId(configId) }

        val sessionDisplay = when {
            runningTrackers.isEmpty() -> "-"
            runningTrackers.size == 1 -> runningTrackers.first().take(8)
            else -> "多个(${runningTrackers.size})"
        }

        val pendingCount = database.locationPointDao().getPendingCount()

        // 获取总收集点数（可根据需要调整统计范围）
        val totalCollected = database.locationPointDao().getPendingCount() // 或者从数据库获取总数

       val info =  DeviceInfoUtils.getDeviceInfo( this)
        return StatusInfo(
            session = sessionDisplay,
            pending = pendingCount.toString(),
            stats = "$totalCollected / $uploadedCount", // 显示收集/上传数量
            gpsStatus = if (isGpsOn) "打开" else "关闭",
            deviceId = info.deviceId,
            lastUpload = "-", // 根据实际情况更新,
            groups = allConfigs.map { it.group },
        )
    }

    private fun generateSessionId(): String {
        return UUID.randomUUID().toString()
    }

    private fun checkLocationPermissions(): Boolean {
        val permissions = mutableListOf<String>()

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            permissions.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            permissions.add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }

        if (permissions.isNotEmpty()) {
            ActivityCompat.requestPermissions(
                this,
                permissions.toTypedArray(),
                locationPermissionCode
            )
            return false
        }

        return true
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == locationPermissionCode) {
            val allGranted = grantResults.all { it == PackageManager.PERMISSION_GRANTED }
            if (allGranted) {
                Toast.makeText(this, "权限已授予", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "缺少必要权限，功能可能受限", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun startLocationService() {
        val intent = Intent(this, LocationService::class.java)
        ContextCompat.startForegroundService(this, intent)
    }

    private fun stopLocationService() {
        val intent = Intent(this, LocationService::class.java)
        stopService(intent)
    }

    private fun exportLogs(logFiles:List<File>) {

        if (logFiles.isEmpty()) {
            Toast.makeText(this, "没有日志文件", Toast.LENGTH_SHORT).show()
            return
        }

        // 使用 FileProvider 创建安全的 URI
        val uris = logFiles.map { file ->
            androidx.core.content.FileProvider.getUriForFile(
                this,
                "${packageName}.fileprovider",
                file
            )
        }

        val sendIntent = Intent().apply {
            action = Intent.ACTION_SEND_MULTIPLE
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            type = "text/plain"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val shareIntent = Intent.createChooser(sendIntent, "分享日志文件")
        startActivity(shareIntent)
    }


    private fun clearLogs() {
        AlertDialog.Builder(this)
            .setTitle("清空日志")
            .setMessage("确定要清空所有日志文件吗？此操作不可撤销。")
            .setPositiveButton("确定") { _, _ ->
                LogUtils.clearLogs(this)
                Toast.makeText(this, "日志已清空", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showLoading(message: String) {
        // 这里可以添加全屏loading遮罩
        // 例如使用ProgressBar或其他UI组件
    }

    private fun hideLoading() {
        // 隐藏loading遮罩
    }


    // 订阅上传成功事件
    @Subscribe(threadMode = ThreadMode.MAIN)
    fun onUploadSuccess(event: UploadSuccessEvent) {
        uploadedCount += event.count
        updateStatus()
        updateGroupNum(event.configId,event.count,)
    }

    // 订阅上传失败事件
    @Subscribe(threadMode = ThreadMode.MAIN)
    fun onUploadFailure(event: UploadFailureEvent) {
        updateStatus()
    }

    // 订阅位置点事件
    @Subscribe(threadMode = ThreadMode.MAIN)
    fun onLocationPointReceived(event: LocationPointEvent) {
        updateUIForNewLocation(event.locationPoint)
    }

    override fun onDestroy() {
        super.onDestroy()
        coroutineScope.cancel()
        syncEngine.stopSync()
        if (this::gpsMonitor.isInitialized) {
            gpsMonitor.stopMonitoring()
        }
        // 注销 EventBus
        EventBus.getDefault().unregister(this)
    }

    override fun onGpsStatusChanged(enabled: Boolean) {
        isGpsOn = enabled
        uploadGPSData(emptyList())
    }

    override fun onSatelliteStatusChanged(
        count: Int,
        satellites: List<GpsStatusMonitor.SatelliteInfo>
    ) {
        uploadGPSData(satellites)
    }


    private fun uploadGPSData(satellites: List<GpsStatusMonitor.SatelliteInfo>) {
        coroutineScope.launch {
            try {
                // 获取当前激活的配置ID
                val deviceInfo = DeviceInfoUtils.getDeviceInfo(applicationContext)
                val gson = Gson()
                val satellitesJsonString = gson.toJson(satellites)
                val data = hashMapOf<String, Any>("open" to isGpsOn,"data" to satellitesJsonString)

                val gpsStatusData = GpsStatusData(
                    batchId = gpsUploadSessionId,
                    deviceId = deviceInfo.deviceId,
                    osv = deviceInfo.osVersion,
                    model = deviceInfo.model,
                    gps = gson.toJson(data)
                )

                // 将对象转换为 JSON 字符串并创建 RequestBody
                val json = gson.toJson(gpsStatusData)
                val requestBody = json.toRequestBody("application/json".toMediaType())

                // 调用API上传GPS状态
                val response = NetManager.getApiService().uploadGpsStatus(requestBody)

                if (response.isSuccessful) {
                    LogUtils.d("GPS状态数据上传成功:")
                } else {
                    LogUtils.e("GPS状态数据上传失败: ${response.code()} - ${response.message()}")
                }

            } catch (e: Exception) {
                e.printStackTrace()
                LogUtils.e("上传GPS数据时发生错误", e)
            }
        }
    }
}