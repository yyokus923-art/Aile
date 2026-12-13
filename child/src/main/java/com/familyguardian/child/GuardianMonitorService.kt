package com.familyguardian.child

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import java.util.Calendar
import org.json.JSONArray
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
                if (!server.isNullOrBlank() && !deviceId.isNullOrBlank() && !deviceSecret.isNullOrBlank()) {
                    runCatching { applyAppLimits(server, deviceId, deviceSecret) }
                }
                delay(60_000)
            }
        }
    }

    private fun applyAppLimits(server: String, deviceId: String, secret: String) {
        val appOps = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val usageAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName)
        } == AppOpsManager.MODE_ALLOWED
        if (!usageAllowed) return

        val isOwner = GuardianAdminReceiver.isDeviceOwner(this)
        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val admin = ComponentName(this, GuardianAdminReceiver::class.java)
        val prefs = getSharedPreferences("family_guardian_child", Context.MODE_PRIVATE)
        val previous = prefs.getStringSet("suspended_packages", emptySet()).orEmpty()
        val connection = URL(server.trimEnd('/') + "/v1/devices/$deviceId/app-limits").openConnection() as HttpURLConnection
        val policies = try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 10000
            connection.readTimeout = 10000
            connection.setRequestProperty("X-Device-Secret", secret)
            if (connection.responseCode !in 200..299) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isOwner) {
                    previous.forEach { pkg -> runCatching { dpm.setPackagesSuspended(admin, arrayOf(pkg), false) } }
                }
                prefs.edit().remove("suspended_packages").apply()
                return
            }
            JSONArray(connection.inputStream.bufferedReader().use { it.readText() })
        } finally { connection.disconnect() }

        val start = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val now = System.currentTimeMillis()
        val usage = (getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager)
            .queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, now).orEmpty()
            .associate { it.packageName to (it.totalTimeInForeground / 60_000L).toInt() }

        val suspended = mutableSetOf<String>()
        for (i in 0 until policies.length()) {
            val policy = policies.getJSONObject(i)
            val packageName = policy.optString("packageName")
            val limit = policy.optInt("dailyLimitMinutes")
            if (packageName.isBlank() || limit !in 1..1440) continue
            val exceeded = (usage[packageName] ?: 0) >= limit
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isOwner) {
                runCatching { dpm.setPackagesSuspended(admin, arrayOf(packageName), exceeded) }
                if (exceeded) suspended.add(packageName)
            } else if (exceeded) {
                val manager = getSystemService(NotificationManager::class.java)
                manager.notify(4103, notification("$packageName günlük kullanım sınırına ulaştı. Uygulamayı engellemek için cihazın tam yönetilmesi gerekir."))
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isOwner) {
            (previous - suspended).forEach { pkg -> runCatching { dpm.setPackagesSuspended(admin, arrayOf(pkg), false) } }
        }
        getSharedPreferences("family_guardian_child", Context.MODE_PRIVATE).edit()
            .putStringSet("suspended_packages", suspended).apply()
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
