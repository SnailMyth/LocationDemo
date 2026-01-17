package com.myth.myapplication.ui.adapter

import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.myth.myapplication.R
import com.myth.myapplication.location.TrackerManager
import com.myth.myapplication.model.StatusInfo

class StatusViewHolder(
    itemView: View,
    private val onStartAll: () -> Unit,
    private val onStopAll: () -> Unit,
    private val onExportLogs: () -> Unit,
    private val onClearLogs: () -> Unit,
    private val onCopyDeviceId: () -> Unit,
    private val onExportError: () -> Unit,
) : RecyclerView.ViewHolder(itemView) {

    private val sessionText: TextView = itemView.findViewById(R.id.sessionText)
    private val pendingText: TextView = itemView.findViewById(R.id.pendingText)
    private val statsText: TextView = itemView.findViewById(R.id.statsText)
    private val startAllBtn: Button = itemView.findViewById(R.id.startAllBtn)
    private val stopAllBtn: Button = itemView.findViewById(R.id.stopAllBtn)
    private val exportLogsBtn: Button = itemView.findViewById(R.id.exportLogsBtn)
    private val clearLogsBtn: Button = itemView.findViewById(R.id.clearLogsBtn)
    private val exportErrorBtn: Button = itemView.findViewById(R.id.exportError)

    private val gpsStatus: TextView = itemView.findViewById(R.id.gpsStatus)
    private val deviceId: TextView = itemView.findViewById(R.id.device_id)
    private val deviceLl: LinearLayout = itemView.findViewById(R.id.ll_device)

    init {
        startAllBtn.setOnClickListener { onStartAll() }
        stopAllBtn.setOnClickListener { onStopAll() }
        exportLogsBtn.setOnClickListener { onExportLogs() }
        clearLogsBtn.setOnClickListener { onClearLogs() }
        deviceLl.setOnClickListener { onCopyDeviceId() }
        exportErrorBtn.setOnClickListener { onExportError() }
    }

    fun bind(status: StatusInfo) {
        sessionText.text = status.session
        pendingText.text = status.pending
        statsText.text = status.stats
        gpsStatus.text = status.gpsStatus
        deviceId.text = status.deviceId

        startAllBtn.isEnabled = status.session.isNotEmpty()
        var isAllStart = true
        var isAllStop = true
        status.groups.forEach {
            if (trackerManager?.isTracking(it) != true) {
                isAllStart   = false
            }

            if (trackerManager?.isTracking(it) == true) {
                isAllStop   = false
            }
        }

        startAllBtn.isEnabled = !isAllStart
        stopAllBtn.isEnabled = !isAllStop


    }

    private val trackerManager: TrackerManager? = TrackerManager.Companion.getInstance()
}