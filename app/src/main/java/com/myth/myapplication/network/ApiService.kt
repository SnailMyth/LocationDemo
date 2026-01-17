package com.myth.myapplication.network

import com.myth.myapplication.model.GpsStatusData
import com.myth.myapplication.model.UploadRequest
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

interface ApiService {
    @GET("api/config/upload/android")
    suspend fun getConfig(
        @Query("device_id") deviceId: String,
        @Query("osv") osVersion: String,
        @Query("model") model: String,
    ): Response<ConfigResponse>

    @POST("api/location/upload")
    suspend fun uploadLocations(
        @Body request: RequestBody
    ): Response<ResponseBody>

    @POST("api/location/gps/upload")
    suspend fun uploadGpsStatus(
        @Body requestBody: RequestBody
    ): Response<ResponseBody>
}