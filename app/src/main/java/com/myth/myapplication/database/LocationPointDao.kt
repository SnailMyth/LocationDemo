package com.myth.myapplication.database

// database/LocationPointDao.kt


import androidx.room.*
import com.myth.myapplication.model.LocationPoint

@Dao
interface LocationPointDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(locationPoint: LocationPoint)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(locationPoints: List<LocationPoint>)

    @Query("SELECT COUNT(*) FROM location_points WHERE isUploaded = 0")
    suspend fun getPendingCount(): Int

    @Query("SELECT * FROM location_points WHERE isUploaded = 0 ORDER BY timestamp ASC LIMIT :limit")
    suspend fun getPendingPoints(limit: Int): List<LocationPoint>

    @Query("SELECT DISTINCT sessionId, configId, COUNT(*) as count FROM location_points WHERE isUploaded = 0 GROUP BY sessionId, configId")
    suspend fun getPendingGroups(): List<PendingGroupResult>

    @Query("SELECT * FROM location_points WHERE sessionId = :sessionId AND configId = :configId AND isUploaded = 0 ORDER BY timestamp ASC LIMIT :limit")
    suspend fun getPendingPointsBySessionAndConfig(sessionId: String, configId: String, limit: Int): List<LocationPoint>

    @Query("DELETE  FROM location_points WHERE uuid IN (:uuids)")
    suspend fun markUploaded(uuids: List<String>)

    @Query("SELECT * FROM location_points WHERE sessionId = :sessionId AND configId = :configId")
    suspend fun getPointsBySessionAndConfig(sessionId: String, configId: String): List<LocationPoint>

    @Query("SELECT COUNT(*) FROM location_points WHERE sessionId = :sessionId AND configId = :configId AND isUploaded = 0")
    suspend fun getPendingCountBySessionAndConfig(sessionId: String, configId: String): Int

    @Query("SELECT COUNT(*) FROM location_points WHERE sessionId = :sessionId AND configId = :configId")
    suspend fun getTotalCountBySessionAndConfig(sessionId: String, configId: String): Int

    @Query("SELECT COUNT(*) FROM location_points WHERE sessionId = :sessionId AND configId = :configId AND isUploaded = 1")
    suspend fun getUploadedCountBySessionAndConfig(sessionId: String, configId: String): Int

    @Query("SELECT COUNT(*) FROM location_points WHERE isUploaded = 1")
    suspend fun getUploadedCount(): Int

    @Delete
    suspend fun delete(locationPoints: List<LocationPoint>)

    @Query("DELETE FROM location_points")
    suspend fun deleteAll()

    @Query("SELECT * FROM location_points WHERE  configId = :configId AND isUploaded = 0 ORDER BY timestamp LIMIT :limit OFFSET :offset  ")
    suspend fun getPendingPointsByConfigWithOffset(
        configId: String,
        limit: Int,
        offset: Int
    ): List<LocationPoint>

}

data class PendingGroupResult(
    val sessionId: String,
    val configId: String,
    val count: Int
)
