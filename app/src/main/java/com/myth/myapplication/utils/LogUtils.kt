package com.myth.myapplication.utils

// utils/LogUtils.kt

import android.content.Context
import android.util.Log
import timber.log.Timber
import java.io.File
import java.io.FileWriter
import java.io.IOException
import java.io.PrintWriter
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Timer
import java.util.TimerTask

object LogUtils {
    private const val LOG_TAG = "LocationDemo"
    private const val MAX_LOG_FILES = 14
    private val logDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private val timeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault())

    // 添加日志文件路径管理
    private var currentLogFile: File? = null
    private var logWriter: PrintWriter? = null

    fun initialize(context: Context) {
        val logDir = File(context.getExternalFilesDir(null), "logs")
        if (!logDir.exists()) {
            logDir.mkdirs()
        }

        // 初始化当日志文件
        createNewLogFile(context)

        // 添加Timber日志树
        Timber.plant(CustomFileLoggingTree(context))
    }

    private fun createNewLogFile(context: Context) {
        val logDir = File(context.getExternalFilesDir(null), "logs")
        val dateStr = logDateFormat.format(Date())
        val fileName = "log_$dateStr.log"
        currentLogFile = File(logDir, fileName)

        try {
            logWriter = PrintWriter(FileWriter(currentLogFile, true))
            // 记录日志开始时间
            logWriter?.println("=== Log session started at ${timeFormat.format(Date())} ===")
            logWriter?.flush()
        } catch (e: IOException) {
            Log.e(LOG_TAG, "Failed to create log file", e)
        }
    }

    // 添加日志到文件的方法
    private fun writeLogToFile(priority: Int, message: String, throwable: Throwable? = null) {
        try {
            val timestamp = timeFormat.format(Date())
            val priorityStr = when (priority) {
                Log.DEBUG -> "D"
                Log.INFO -> "I"
                Log.WARN -> "W"
                Log.ERROR -> "E"
                else -> "V"
            }

            val logEntry = "[$timestamp $priorityStr/$LOG_TAG] $message"
            logWriter?.println(logEntry)

            if (throwable != null) {
                logWriter?.println(Log.getStackTraceString(throwable))
            }

            logWriter?.flush()
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed to write log to file", e)
        }
    }

    fun d(message: String) {
        Log.d(LOG_TAG, message)
        Timber.d(message)
        writeLogToFile(Log.DEBUG, message)
    }

    fun i(message: String) {
        Log.i(LOG_TAG, message)
        Timber.i(message)
        writeLogToFile(Log.INFO, message)
    }

    fun w(message: String) {
        Log.w(LOG_TAG, message)
        Timber.w(message)
        writeLogToFile(Log.WARN, message)
    }

    fun e(message: String, throwable: Throwable? = null) {
        if (throwable != null) {
            Log.e(LOG_TAG, message, throwable)
            Timber.e(throwable, message)
            writeLogToFile(Log.ERROR, message, throwable)
        } else {
            Log.e(LOG_TAG, message)
            Timber.e(message)
            writeLogToFile(Log.ERROR, message)
        }
    }

    // 定期清理旧日志的定时任务
    private fun scheduleLogCleanup(context: Context) {
        Timer().scheduleAtFixedRate(object : TimerTask() {
            override fun run() {
                cleanupOldLogs(context)
            }
        }, 0L, 24 * 60 * 60 * 1000) // 每24小时执行一次
    }

    private fun cleanupOldLogs(context: Context) {
        val logDir = File(context.getExternalFilesDir(null), "logs")
        if (!logDir.exists()) return

        val logFiles = logDir.listFiles { file -> file.extension == "log" }
        if (logFiles != null && logFiles.size > MAX_LOG_FILES) {
            // 按修改时间排序，删除最老的日志文件
            val filesToDelete = logFiles
                .sortedByDescending { it.lastModified() }
                .drop(MAX_LOG_FILES - 1) // 保留最新的MAX_LOG_FILES-1个文件

            filesToDelete.forEach { file ->
                file.delete()
            }
        }
    }

    // 重写getLogFiles和clearLogs方法
    fun getLogFiles(context: Context): List<File> {
        val logDir = File(context.getExternalFilesDir(null), "logs")
        if (!logDir.exists()) return emptyList()

        return logDir.listFiles { _, name -> name.endsWith(".log") }?.toList() ?: emptyList()
    }

    fun clearLogs(context: Context) {
        val logDir = File(context.getExternalFilesDir(null), "logs")
        if (!logDir.exists()) return

        logDir.listFiles { _, name -> name.endsWith(".log") }?.forEach { file ->
            file.delete()
        }

        // 重新创建当天的日志文件
        createNewLogFile(context)
    }

    // 新增：获取指定日期范围的日志
    fun getLogsForDateRange(context: Context, startDate: Date, endDate: Date): List<String> {
        val logs = mutableListOf<String>()
        val logFiles = getLogFiles(context)

        for (file in logFiles) {
            val fileName = file.name
            // 提取文件名中的日期部分
            val datePattern = Regex("""log_(\d{4}-\d{2}-\d{2})\.log""")
            val matchResult = datePattern.find(fileName)

            if (matchResult != null) {
                val dateString = matchResult.groupValues[1]
                try {
                    val fileDate = logDateFormat.parse(dateString)
                    if (fileDate != null && fileDate >= startDate && fileDate <= endDate) {
                        logs.addAll(file.readLines())
                    }
                } catch (e: ParseException) {
                    Log.e(LOG_TAG, "Error parsing date from log file name", e)
                }
            }
        }

        return logs
    }

    // 自定义Timber树，用于文件日志记录
    private class CustomFileLoggingTree(private val context: Context) : Timber.DebugTree() {
        override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
            writeLogToFile(priority, message, t)
        }
    }

     fun saveCrashLog(context:Context,errorLog: String) {
        try {
            val crashDir = java.io.File(context.getExternalFilesDir(null), "crashes")
            if (!crashDir.exists()) {
                crashDir.mkdirs()
            }

            val dateFormat = java.text.SimpleDateFormat("yyyy-MM-dd-HH-mm-ss", java.util.Locale.getDefault())
            val fileName = "crash_${dateFormat.format(java.util.Date())}.log"
            val crashFile = java.io.File(crashDir, fileName)

            crashFile.appendText(errorLog + "\n\n")
        } catch (e: Exception) {
            LogUtils.e("GlobalExceptionHandler Failed to save crash log", e)
        }
    }

    /**
     * 获取所有崩溃日志文件
     */
    fun getCrashLogFiles(context: Context): List<File> {
        val crashDir = java.io.File(context.getExternalFilesDir(null), "crashes")
        if (!crashDir.exists()) {
            return emptyList()
        }

        return crashDir.listFiles { file ->
            file.extension == "log" && file.name.startsWith("crash_")
        }?.toList() ?: emptyList()
    }
}
