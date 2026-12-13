package com.familyguardian.child

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar

data class UsageRow(val label: String, val minutes: Long)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        GuardianAdminReceiver.applyOwnerPolicies(this)
        try {
            val monitor = Intent(this, GuardianMonitorService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(monitor)
            else startService(monitor)
        } catch (_: Exception) { }
        val incoming = intent?.data
        setContent { MaterialTheme { ChildHome(incoming) } }
    }
}

@Composable
private fun ChildHome(link: Uri?) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("family_guardian_child", Context.MODE_PRIVATE) }
    var status by remember { mutableStateOf("Aile daveti bekleniyor.") }
    var deviceId by remember { mutableStateOf(prefs.getString("device_id", "") ?: "") }
    var server by remember { mutableStateOf(prefs.getString("server", "") ?: "") }
    var busy by remember { mutableStateOf(false) }
    var usageAllowed by remember { mutableStateOf(hasUsageAccess(context)) }
    var usageRows by remember { mutableStateOf(emptyList<UsageRow>()) }
    var usageTotal by remember { mutableLongStateOf(0L) }

    fun loadUsage() {
        usageAllowed = hasUsageAccess(context)
        if (!usageAllowed) return
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val start = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val end = System.currentTimeMillis()
        val rows = manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end)
            .orEmpty()
            .filter { it.totalTimeInForeground >= 60_000L }
            .mapNotNull { stat ->
                val label = try {
                    val app = context.packageManager.getApplicationInfo(stat.packageName, 0)
                    context.packageManager.getApplicationLabel(app).toString()
                } catch (_: Exception) { null }
                label?.let { UsageRow(it, stat.totalTimeInForeground / 60_000L) }
            }
            .sortedByDescending { it.minutes }
        usageRows = rows
        usageTotal = rows.sumOf { it.minutes }
    }

    LaunchedEffect(link) {
        if (link != null && link.scheme == "aileguardian" && link.host == "enroll") {
            server = link.getQueryParameter("server").orEmpty()
            val token = link.getQueryParameter("token").orEmpty()
            if (!server.startsWith("https://") || token.isBlank()) {
                status = "Davet bağlantısı geçersiz."
            } else {
                busy = true
                try {
                    val result = withContext(Dispatchers.IO) {
                        val conn = URL(server.trimEnd('/') + "/v1/devices/register").openConnection() as HttpURLConnection
                        try {
                            conn.requestMethod = "POST"
                            conn.connectTimeout = 15000
                            conn.readTimeout = 15000
                            conn.doOutput = true
                            conn.setRequestProperty("Content-Type", "application/json")
                            val body = JSONObject()
                                .put("token", token)
                                .put("deviceName", Build.MODEL ?: "Android cihaz")
                                .put("deviceModel", Build.MANUFACTURER + " " + Build.MODEL)
                                .put("appVersion", "1.1.0")
                                .toString()
                            conn.outputStream.use { it.write(body.toByteArray()) }
                            val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
                            val text = stream?.bufferedReader()?.use { it.readText() } ?: "{}"
                            if (conn.responseCode !in 200..299) throw IllegalStateException(text)
                            JSONObject(text)
                        } finally { conn.disconnect() }
                    }
                    deviceId = result.getString("deviceId")
                    prefs.edit()
                        .putString("device_id", deviceId)
                        .putString("device_secret", result.getString("deviceSecret"))
                        .putString("server", server)
                        .apply()
                    status = "Cihaz kaydedildi. Ebeveyn onayı bekleniyor."
                } catch (e: Exception) {
                    status = "Kayıt başarısız: ${e.message ?: "Bağlantı hatası"}"
                } finally { busy = false }
            }
        }
    }

    LaunchedEffect(deviceId, server) {
        if (deviceId.isNotBlank() && server.isNotBlank()) {
            while (true) {
                try {
                    val state = withContext(Dispatchers.IO) {
                        val conn = URL(server.trimEnd('/') + "/v1/devices/$deviceId/status").openConnection() as HttpURLConnection
                        try {
                            conn.connectTimeout = 10000
                            conn.readTimeout = 10000
                            val text = conn.inputStream.bufferedReader().use { it.readText() }
                            JSONObject(text).optString("status", "PENDING")
                        } finally { conn.disconnect() }
                    }
                    status = when (state) {
                        "APPROVED" -> "Cihaz aile hesabına bağlı."
                        "REJECTED" -> "Cihaz eşleştirmesi reddedildi."
                        else -> "Cihaz kayıt durumu beklemede."
                    }
                    if (state == "REJECTED") break
                } catch (_: Exception) { status = "Sunucuya erişilemiyor. Yeniden denenecek." }
                kotlinx.coroutines.delay(30000)
            }
        }
    }

    LaunchedEffect(Unit) { loadUsage() }

    Scaffold { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text("FAMILY GUARDIAN", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text("Çocuk cihazı", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("Aile güvenliği ve cihaz bilgileri", style = MaterialTheme.typography.bodyMedium)
            }
            item {
                Card {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Aile bağlantısı", style = MaterialTheme.typography.titleMedium)
                        Text(status)
                        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        if (deviceId.isBlank()) Text("Ebeveyn davet bağlantısını bu cihazda açarak aileye katılabilirsiniz.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                Card {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Bugünkü ekran süresi", style = MaterialTheme.typography.titleMedium)
                        if (usageAllowed) {
                            Text("${usageTotal / 60} sa ${usageTotal % 60} dk", style = MaterialTheme.typography.headlineMedium)
                            Text("Uygulama kullanım dökümü bu cihazda görüntülenir.", style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = { loadUsage() }) { Text("Raporu yenile") }
                        } else {
                            Text("Ekran süresi raporu için Android Kullanım Erişimi izni gerekir.", style = MaterialTheme.typography.bodyMedium)
                            Button(onClick = {
                                context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }) { Text("Kullanım erişimi ayarlarını aç") }
                        }
                    }
                }
            }
            if (usageAllowed) {
                item { Text("Uygulama kullanımı", style = MaterialTheme.typography.titleMedium) }
                items(usageRows.take(12)) { row ->
                    ListItem(
                        headlineContent = { Text(row.label) },
                        supportingContent = { Text("${row.minutes / 60} sa ${row.minutes % 60} dk") }
                    )
                    HorizontalDivider()
                }
                if (usageRows.isEmpty()) item { Text("Bugün için görüntülenecek kullanım kaydı bulunamadı.", style = MaterialTheme.typography.bodySmall) }
            }
            item {
                Text(
                    "Gizlilik: Kullanım erişimi Android ayarlarından sizin tarafınızdan açılır. Bu sürüm ekran süresi özetini yalnızca bu cihazda gösterir; ebeveyne göndermez. Konum, mesaj, mikrofon veya ekran görüntüsü toplanmaz.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun hasUsageAccess(context: Context): Boolean {
    val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), context.packageName)
    } else {
        @Suppress("DEPRECATION")
        appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), context.packageName)
    }
    return mode == AppOpsManager.MODE_ALLOWED
}
