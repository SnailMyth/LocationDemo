package com.myth.myapplication.location

import android.Manifest
import android.content.Context
import android.location.GnssStatus
import android.location.LocationManager
import androidx.annotation.RequiresPermission


class GpsStatusMonitor(private val context: Context) {

        private val locationManager: LocationManager by lazy {
            context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        }

        private var gnssStatusCallback: GnssStatus.Callback? = null

        interface GpsStatusCallback {
            fun onGpsStatusChanged(enabled: Boolean)
            fun onSatelliteStatusChanged(count: Int, satellites: List<SatelliteInfo>)
        }

        data class SatelliteInfo(
            val svid: Int,
            val cN0DbHz: Float,
            val elevationDegrees: Float,
            val azimuthDegrees: Float,
            val hasAlmanac: Boolean,
            val hasEphemeris: Boolean
        )

        @RequiresPermission(Manifest.permission.ACCESS_FINE_LOCATION)
        fun startMonitoring(callback: GpsStatusCallback) {
            val isGpsEnabled = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
            callback.onGpsStatusChanged(isGpsEnabled)

            gnssStatusCallback = object : GnssStatus.Callback() {
                override fun onStarted() {}

                override fun onStopped() {}

                override fun onFirstFix(ttffMillis: Int) {}

                override fun onSatelliteStatusChanged(status: GnssStatus) {
                    val satelliteInfoList = mutableListOf<SatelliteInfo>()
                    for (i in 0 until status.satelliteCount) {
                        satelliteInfoList.add(
                            SatelliteInfo(
                                svid = status.getSvid(i),
                                cN0DbHz = status.getCn0DbHz(i),
                                elevationDegrees = status.getElevationDegrees(i),
                                azimuthDegrees = status.getAzimuthDegrees(i),
                                hasAlmanac = status.hasAlmanacData(i),
                                hasEphemeris = status.hasEphemerisData(i)
                            )
                        )

                        status.usedInFix( i)
                    }
                    callback.onSatelliteStatusChanged(status.satelliteCount, satelliteInfoList)
                }
            }
            locationManager.registerGnssStatusCallback(gnssStatusCallback!!,null)
        }

        fun stopMonitoring() {
            gnssStatusCallback?.let {
                locationManager.unregisterGnssStatusCallback(it)
            }
        }
    }

