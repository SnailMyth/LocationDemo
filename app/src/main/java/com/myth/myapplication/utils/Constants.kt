package com.myth.myapplication.utils

import java.util.concurrent.atomic.AtomicLong

object UploadConstants {

        const val BATCH_SIZE = 3
        const val RETRY_DELAY_MS = 3000L  // 重试延迟3秒
        const val MAX_RETRY_COUNT = 3    // 最大重试次数

        const val GROUP_NAME_1 = "group_1"
        const val GROUP_NAME_2 = "group_2"
        const val GROUP_NAME_3 = "group_3"

        // 用于记录当前上传的索引
        var locationIndex: Int = 0
}