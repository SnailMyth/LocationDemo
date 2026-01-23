package com.myth.myapplication.database

// database/LocationPointDao.kt


import androidx.room.*
import com.myth.myapplication.model.LocationPoint

@Dao
interface LocationPointDao {


    @Query("SELECT COUNT(*) FROM location_points WHERE  configId = :configId")
    suspend fun getPendingGroupCount(configId: String): Int


    @Query("SELECT DISTINCT sessionId, configId, COUNT(*) as count FROM location_points  GROUP BY sessionId, configId")
    suspend fun getPendingGroups(): List<PendingGroupResult>


    @Query("DELETE  FROM location_points WHERE uuid IN (:uuids)")
    suspend fun markUploaded(uuids: List<String>)


    @Query("DELETE FROM location_points")
    suspend fun deleteAll()

    @Query("SELECT * FROM location_points WHERE  configId = :configId  ORDER BY timestamp LIMIT :limit")
    suspend fun getPendingPointsByConfigWithOffset(
        configId: String,
        limit: Int,
    ): List<LocationPoint>


    // 获取总记录数（替代原来的待上传计数）
    @Query("SELECT COUNT(*) FROM location_points")
    suspend fun getTotalCount(): Int

    // 按配置ID获取记录数
    @Query("SELECT COUNT(*) FROM location_points WHERE configId = :configId")
    suspend fun getConfigCount(configId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(locationPoint: LocationPoint)

    @Query("SELECT COUNT(*) FROM location_points WHERE uploadStatus = 0")
    suspend fun getPendingCount(): Int

    @Query("SELECT * FROM location_points WHERE configId = :configId AND uploadStatus = 0 ORDER BY `index` ASC LIMIT :limit OFFSET :offset")
    suspend fun getPendingPointsByConfigWithOffsetOrdered(
        configId: String,
        limit: Int,
        offset: Int = 0
    ): List<LocationPoint>

    @Query("SELECT DISTINCT sessionId, configId FROM location_points WHERE uploadStatus = 0 ORDER BY configId, sessionId")
    suspend fun getPendingConfigSessions(): List<ConfigSession>

    @Query("UPDATE location_points SET uploadStatus = 1 WHERE uuid IN (:uuids)")
    suspend fun markUploading(uuids: List<String>)

    @Query("DELETE FROM location_points WHERE uuid IN (:uuids)")
    suspend fun deleteUploaded(uuids: List<String>)

    @Query("SELECT COUNT(*) FROM location_points WHERE configId = :configId AND uploadStatus = 0")
    suspend fun getConfigPendingCount(configId: String): Int

    // 在 LocationPointDao 中添加
    @Query("UPDATE location_points SET uploadStatus = 0 WHERE uuid IN (:uuids)")
    suspend fun markPending(uuids: List<String>)

    @Query(
        """
    SELECT DISTINCT sessionId, configId 
    FROM location_points 
    WHERE uploadStatus = 0 
    ORDER BY configId, sessionId
"""
    )
    suspend fun getPendingConfigSessionsOrdered(): List<ConfigSession>


    @Query(
        """
    SELECT * FROM location_points 
    WHERE configId = :configId 
    AND sessionId = :sessionId 
    AND uploadStatus = 0 
    ORDER BY `index` ASC 
    LIMIT :limit
"""
    )
    suspend fun getPendingPointsInOrder(
        configId: String,
        sessionId: String,
        limit: Int
    ): List<LocationPoint>
}

data class PendingGroupResult(
    val sessionId: String,
    val configId: String,
    val count: Int
)

// 如果没有这个数据类，需要创建
data class ConfigSession(
    val sessionId: String,
    val configId: String
)