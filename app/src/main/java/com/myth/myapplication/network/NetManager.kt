package com.myth.myapplication.network

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

object NetManager {


    private lateinit var apiService: ApiService

    fun init(){
        val retrofit = Retrofit.Builder()
            .baseUrl(" https://testapp.codeffect.top/cf-location-track/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()

        apiService = retrofit.create(ApiService::class.java)
    }

    fun getApiService(): ApiService {
        return apiService
    }

}