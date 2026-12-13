package com.familyguardian.child

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import java.net.URL

class GuardianMonitorService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(NOTIFICATION_ID, notification("Aile cihaz yönetimi etkin"))
        scope.launch {
            while (isActive) {
                val prefs = getSharedPreferences("family_guardian_child", Context.MODE_PRIVATE)
                val server = prefs.getString("server", null)
                val deviceId = prefs.getString("device_id", null)
                val deviceSecret = prefs.getString("device_secret", null)
                if (!server.isNullOrBlank() && !deviceId.isNullOrBlank() && !deviceSecret.isNullOrBlank()) {
                    val state = runCatching {
                        val c = URL(server.trimEnd('/') + "/v1/devices/$deviceId/heartbeat").openConnection() as HttpURLConnection
                        try {
                            c.requestMethod = "POST"
                            c.connectTimeout = 10000
                            c.readTimeout = 10000
                            c.setRequestProperty("X-Device-Secret", deviceSecret)
                            c.doOutput = true
                            c.outputStream.use { it.write(byteArrayOf()) }
                            if (c.responseCode in 200..299) "Aile sunucusuna güvenli bağlantı etkin"
                            else "Ebeveyn onayı bekleniyor veya bağlantı yenilenmeli"
                        } finally { c.disconnect() }
                    }.getOrElse { "Bağlantı kurulamadı; yeniden denenecek" }
                    val manager = getSystemService(NotificationManager::class.java)
                    manager.notify(NOTIFICATION_ID, notification(state))
                }
                delay(60_000)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Cihaz yönetimi", NotificationManager.IMPORTANCE_LOW)
            channel.description = "Aile cihaz yönetimi bağlantı durumu"
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun notification(message: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle("Cihaz Yetkilisi")
            .setContentText(message)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .build()

    companion object {
        private const val CHANNEL_ID = "family_guardian_monitor"
        private const val NOTIFICATION_ID = 4102
    }
}
