package com.myth.myapplication.utils

import android.content.Context
import android.os.Looper
import android.util.Log
import com.myth.myapplication.utils.LogUtils
import java.io.PrintWriter
import java.io.StringWriter

class GlobalExceptionHandler(
    private val context: Context,
    private val defaultHandler: Thread.UncaughtExceptionHandler?
) : Thread.UncaughtExceptionHandler {

    override fun uncaughtException(t: Thread, e: Throwable) {
        try {
            // 记录异常信息到日志
            handleException(e, t)
        } catch (ex: Exception) {
            // 如果处理异常时又出现异常，使用默认处理器
            defaultHandler?.uncaughtException(t, ex)
        }

        // 最终仍需调用默认处理器
        defaultHandler?.uncaughtException(t, e)
    }

    private fun handleException(throwable: Throwable, thread: Thread) {
        val sw = StringWriter()
        val pw = PrintWriter(sw)
        throwable.printStackTrace(pw)
        val errorLog = """
            |Thread: ${thread.name} (${thread.id})
            |Exception: ${throwable.javaClass.simpleName}
            |Message: ${throwable.message}
            |Stack Trace:
            |${sw.toString()}
            """.trimMargin()

        // 写入日志
        LogUtils.e("Global Exception Caught", Exception(errorLog))

        // 也可以保存到专门的错误日志文件
        LogUtils.saveCrashLog(context,errorLog)
    }

    companion object {
        fun register(context: Context) {
            val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
            val globalExceptionHandler = GlobalExceptionHandler(context, defaultHandler)
            Thread.setDefaultUncaughtExceptionHandler(globalExceptionHandler)
        }
    }
}
