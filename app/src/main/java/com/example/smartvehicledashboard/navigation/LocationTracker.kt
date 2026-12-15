package com.example.smartvehicledashboard.navigation

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.os.Looper
import com.example.smartvehicledashboard.AppConfig
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority

/** The phone's GPS, once a second, delivered on the main thread. */
class LocationTracker(context: Context) {

    private val client = LocationServices.getFusedLocationProviderClient(context.applicationContext)
    private var callback: LocationCallback? = null

    val isRunning: Boolean get() = callback != null

    /** Starts updates. Returns false if the location permission is missing. */
    @SuppressLint("MissingPermission") // the screen asks for it first; SecurityException is caught
    fun start(onLocation: (Location) -> Unit): Boolean {
        if (callback != null) return true
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, AppConfig.GPS_INTERVAL_MS)
            .setMinUpdateIntervalMillis(AppConfig.GPS_INTERVAL_MS / 2)
            .build()
        val cb = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let(onLocation)
            }
        }
        return try {
            client.requestLocationUpdates(request, cb, Looper.getMainLooper())
            callback = cb
            true
        } catch (e: SecurityException) {
            false
        }
    }

    fun stop() {
        callback?.let { client.removeLocationUpdates(it) }
        callback = null
    }
}
