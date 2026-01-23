package com.myth.myapplication.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.myth.myapplication.R
import com.myth.myapplication.database.AppDatabase
import com.myth.myapplication.location.TrackerManager
import com.myth.myapplication.model.ConfigGroup
import com.myth.myapplication.model.LocationPoint
import com.myth.myapplication.model.StatusInfo


class ConfigAdapter(
    // 添加数据库参数
    private val onToggle: (String, Boolean) -> Unit,
    private val onStartAll: () -> Unit,
    private val onStopAll: () -> Unit,
    private val onExportLogs: () -> Unit,
    private val onClearLogs: () -> Unit,
    private val onCopyDeviceId: () -> Unit,
    private val onExportError: () -> Unit,
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val VIEW_TYPE_STATUS = 0
        private const val VIEW_TYPE_CONFIG = 1


        const val PAYLOAD_LOCATION = 1
        const val PAYLOAD_STATUS = 2
        const val PAYLOAD_GROUP_STATUS = 3
        const val PAYLOAD_GROUP_INFO = 4
        const val PAYLOAD_UPLOADED_NUM = 5
    }

    private var configs = listOf<ConfigGroup>()
    private var statusInfo: StatusInfo? = null

    fun updateConfigs(newConfigs: List<ConfigGroup>) {
        configs = newConfigs
        notifyDataSetChanged()
    }


    fun updateConfigStats(locationPoint: LocationPoint) {
        val position = configs.indexOfFirst { it.group == locationPoint.configId }
        if (position != -1) {
            configs[position].lastPosition = locationPoint
            notifyItemChanged(position + 1, PAYLOAD_LOCATION) // +1 因为状态项占了第一个位置
        }
    }

    fun updateStatus(status: StatusInfo) {
        statusInfo = status
        notifyItemChanged(0, PAYLOAD_STATUS) // 更新状态部分
    }

    fun updateConfigNum(configId: String, num: Int,) {
        val position = configs.indexOfFirst { it.group == configId }
        if (position != -1) {
            configs[position].uploadNum += num;

            notifyItemChanged(position + 1, PAYLOAD_UPLOADED_NUM) // +1 因为状态项占了第一个位置
        }
    }

    fun updateTrackStatus() {
        for (i in 1..itemCount) {
            notifyItemChanged(i, PAYLOAD_GROUP_STATUS) // 更新状态部分
        }
    }

    fun updateSessionId(sessionIds: Map<String, String>) {
        for (i in 0..sessionIds.size) {
            notifyItemChanged(i + 1, PAYLOAD_GROUP_INFO) // 刷新状态部分
        }
    }


    override fun getItemViewType(position: Int): Int {
        return if (position == 0) VIEW_TYPE_STATUS else VIEW_TYPE_CONFIG
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return when (viewType) {
            VIEW_TYPE_STATUS -> {
                val view = LayoutInflater.from(parent.context)
                    .inflate(R.layout.view_status_header, parent, false)
                StatusViewHolder(
                    view,
                    onStartAll,
                    onStopAll,
                    onExportLogs,
                    onClearLogs,
                    onCopyDeviceId,
                    onExportError
                )
            }

            else -> {
                val view = LayoutInflater.from(parent.context)
                    .inflate(R.layout.item_config, parent, false)
                ConfigViewHolder(view, onToggle)  // 传递参数
            }
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (holder) {
            is StatusViewHolder -> {
                statusInfo?.let { holder.bind(it) }
            }

            is ConfigViewHolder -> {
                val config = configs[position - 1] // 减1因为status占了一个位置
                holder.bind(config)
            }
        }
    }

    override fun onBindViewHolder(
        holder: RecyclerView.ViewHolder,
        position: Int,
        payloads: List<Any?>
    ) {
        if (payloads.isNotEmpty()) {

            payloads.forEach {
                when (it) {
                    PAYLOAD_LOCATION -> {
                        val config = configs[position - 1] // 减1因为status占了一个位置
                        (holder as ConfigViewHolder).updateSessionAndStats(
                            config.group,
                            config.lastPosition
                        )
                    }

                    PAYLOAD_STATUS -> {
                        (holder as StatusViewHolder).bind(statusInfo!!)
                    }

                    PAYLOAD_GROUP_STATUS -> {
                        (holder as ConfigViewHolder).update()
                    }

                    PAYLOAD_GROUP_INFO -> {
                        (holder as ConfigViewHolder).updateSession()
                    }
                    PAYLOAD_UPLOADED_NUM -> {
                        val config = configs[position - 1] // 减1因为status占了一个位置
                        (holder as ConfigViewHolder).updateNumbers(config.uploadNum)
                    }
                }
            }
        } else {
            super.onBindViewHolder(holder, position, payloads)
        }

    }

    override fun getItemCount(): Int {
        return 1 + configs.size // 1个状态header + config items
    }
}