package com.myth.myapplication

import android.app.Application
import com.myth.myapplication.network.NetManager
import com.myth.myapplication.utils.GlobalExceptionHandler
import com.myth.myapplication.utils.LogUtils
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class LocationDemoApplication : Application() {

    private lateinit var applicationScope: CoroutineScope

    override fun onCreate() {
        super.onCreate()

        NetManager.init()
        // 初始化日志系统
        LogUtils.initialize(this)

        // 注册全局异常处理器
        GlobalExceptionHandler.register(this)

        // 设置协程异常处理器
        applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate +
                CoroutineExceptionHandler { _, exception ->
                    LogUtils.e("Coroutine Exception", exception)
                })
    }

    fun getApplicationScope(): CoroutineScope = applicationScope

}