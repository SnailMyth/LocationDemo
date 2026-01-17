package com.myth.myapplication.ui.adapter

import android.annotation.SuppressLint
import android.view.View
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.recyclerview.widget.RecyclerView
import com.myth.myapplication.R
import com.myth.myapplication.database.AppDatabase
import com.myth.myapplication.location.TrackerManager
import com.myth.myapplication.model.ConfigGroup
import com.myth.myapplication.model.LocationPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ConfigViewHolder(
    itemView: View,
    private val onToggle: (String, Boolean) -> Unit,
) : RecyclerView.ViewHolder(itemView) {

    private val configIdText: TextView = itemView.findViewById(R.id.configIdText)
    private val configSummaryText: TextView = itemView.findViewById(R.id.configSummaryText)
    private val positionTxt: TextView = itemView.findViewById(R.id.lastPosition)
    private val sessionText: TextView = itemView.findViewById(R.id.sessionText)
    private val statsText: TextView = itemView.findViewById(R.id.statsText)
    private val switch: SwitchCompat = itemView.findViewById(R.id.configSwitch)

    var mConfig: ConfigGroup? = null

    fun bind(config: ConfigGroup) {
        mConfig = config
        configIdText.text = config.group

        positionTxt.text = "定位点:"

        configSummaryText.text = "配置: 时间: ${config.minTimeSeconds}, 距离: ${config.minDistanceMeter}"

        // 更新会话信息
        updateSessionInfo(config.group)

        // 更新统计数据
        updateStatsInfo(config.group)

        switch.setOnCheckedChangeListener(null)
        switch.isChecked = trackerManager?.isTracking(config.group)?:false  // 从TrackerManager获取实际状态
        switch.setOnCheckedChangeListener { _, isChecked ->
            onToggle(config.group, isChecked)
        }
    }

    fun updateSession(){
       mConfig?.let {
           updateSessionInfo(it.group)
       }
    }

    fun update(){
        switch.isChecked = trackerManager?.isTracking(mConfig?.group?:"")?:false  // 从TrackerManager获取实际状态
    }

    private fun updateSessionInfo(configId: String) {
        val sessionId = trackerManager?.getTrackerSessionId(configId)
        sessionText.text = "session ID: "+sessionId?.take(8) ?: "-"  // 显示前8位
        val tmp = trackerManager?.isTracking(configId)?:false
        if(switch.isChecked != tmp){
            switch.isChecked = tmp
        }
    }

    @SuppressLint("SetTextI18n")
    private fun updateStatsInfo(configId: String) {
        // 在协程中更新统计数据
        GlobalScope.launch(Dispatchers.IO) {
            val currentSessionId = trackerManager?.getTrackerSessionId(configId)

            if (currentSessionId != null) {
                val totalCollected = database.locationPointDao().getTotalCountBySessionAndConfig(currentSessionId, configId)
                val pendingCount = database.locationPointDao().getPendingCountBySessionAndConfig(currentSessionId, configId)
                val uploadedCount = totalCollected - pendingCount
                val isRunning = trackerManager.isTracking(configId)?:false
                withContext(Dispatchers.Main) {
                    statsText.text = "状态: ${if(isRunning) {
                        "运行中"
                    } else {
                        "已停止"
                    }}t:$totalCollected /p: $pendingCount /u: $uploadedCount"
                }
            } else {
                withContext(Dispatchers.Main) {
                    statsText.text = "状态:未开始 t:0 / p: 0 /u: 0"
                }
            }
        }
    }

    // 添加更新方法供外部调用
    @SuppressLint("SetTextI18n")
    fun updateSessionAndStats(configId: String, locationPoint: LocationPoint?) {
        positionTxt.text ="定位点:${locationPoint?.latitude?.toString() + "," + locationPoint?.longitude?.toString()}"
        updateSessionInfo(configId)
        updateStatsInfo(configId)
    }

    private val database: AppDatabase = AppDatabase.getDatabase(itemView.context)

    private val trackerManager: TrackerManager? = TrackerManager.Companion.getInstance()
}
