package com.familyguardian.child

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * User-started, visible location sharing. Android displays an ongoing notification
 * while location is being shared; stopping the service immediately ends updates.
 */
class LocationSharingService : Service(), LocationListener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var locationManager: LocationManager

    override fun onCreate() {
        super.onCreate()
        createChannel()
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSharing()
            return START_NOT_STICKY
        }
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) {
            stopSharing()
            return START_NOT_STICKY
        }
        try {
            if (fine && locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 300_000L, 100f, this)
            }
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 300_000L, 100f, this)
            }
            locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)?.let(::onLocationChanged)
        } catch (_: SecurityException) {
            stopSharing()
            return START_NOT_STICKY
        } catch (_: Exception) {
            stopSharing()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onLocationChanged(location: Location) {
        val prefs = getSharedPreferences("family_guardian_child", Context.MODE_PRIVATE)
        val server = prefs.getString("server", "").orEmpty()
        val deviceId = prefs.getString("device_id", "").orEmpty()
        val secret = prefs.getString("device_secret", "").orEmpty()
        if (server.isBlank() || deviceId.isBlank() || secret.isBlank()) return
        scope.launch {
            runCatching {
                val connection = URL(server.trimEnd('/') + "/v1/devices/$deviceId/location").openConnection() as HttpURLConnection
                try {
                    connection.requestMethod = "POST"
                    connection.connectTimeout = 15000
                    connection.readTimeout = 15000
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.setRequestProperty("X-Device-Secret", secret)
                    val body = JSONObject()
                        .put("latitude", location.latitude.toString())
                        .put("longitude", location.longitude.toString())
                        .put("accuracy", location.accuracy.toString())
                        .toString()
                    connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                    if (connection.responseCode !in 200..299) throw IllegalStateException("Konum sunucuya gönderilemedi")
                } finally {
                    connection.disconnect()
                }
            }
        }
    }

    @Deprecated("Deprecated by Android")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    override fun onProviderEnabled(provider: String) = Unit
    override fun onProviderDisabled(provider: String) = Unit

    private fun stopSharing() {
        runCatching { locationManager.removeUpdates(this) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    override fun onDestroy() {
        runCatching { locationManager.removeUpdates(this) }
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Canlı konum paylaşımı", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Kullanıcı tarafından başlatılan aile konum paylaşımı"
                }
            )
        }
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, LocationSharingService::class.java).setAction(ACTION_STOP)
        val stopPending = PendingIntent.getService(
            this, 1, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("Aile konum paylaşımı açık")
            .setContentText("Konumun yaklaşık 5 dakikada bir aile hesabına gönderilir.")
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Paylaşımı durdur", stopPending)
            .build()
    }

    companion object {
        const val ACTION_STOP = "com.familyguardian.child.STOP_LOCATION_SHARING"
        private const val CHANNEL_ID = "family_guardian_location"
        private const val NOTIFICATION_ID = 4201
    }
}
