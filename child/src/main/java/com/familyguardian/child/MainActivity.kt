package com.familyguardian.child

import android.Manifest
import android.app.AppOpsManager
import android.content.pm.PackageManager
import android.location.LocationManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.json.JSONArray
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
    var approved by remember { mutableStateOf(false) }
    var locationPermission by remember { mutableStateOf(
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    ) }
    var actionMessage by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        locationPermission = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true || grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        actionMessage = if (locationPermission) "Konum izni verildi. Konum paylaşımını başlatabilirsiniz." else "Konum izni verilmedi. Konum paylaşılmadı."
    }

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
                    approved = state == "APPROVED"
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

    LaunchedEffect(usageTotal, usageRows, approved, deviceId, server) {
        if (approved && deviceId.isNotBlank() && usageRows.isNotEmpty()) {
            runCatching {
                withContext(Dispatchers.IO) {
                    val secret = prefs.getString("device_secret", "").orEmpty()
                    val summary = JSONArray().apply {
                        usageRows.take(20).forEach { put(JSONObject().put("app", it.label).put("minutes", it.minutes)) }
                    }.toString()
                    val conn = URL(server.trimEnd('/') + "/v1/devices/$deviceId/usage").openConnection() as HttpURLConnection
                    try {
                        conn.requestMethod = "POST"; conn.connectTimeout = 12000; conn.readTimeout = 12000
                        conn.doOutput = true; conn.setRequestProperty("Content-Type", "application/json")
                        conn.setRequestProperty("X-Device-Secret", secret)
                        conn.outputStream.use { it.write(JSONObject().put("totalMinutes", usageTotal.coerceIn(0L, 1440L).toString()).put("appSummary", summary).toString().toByteArray()) }
                        if (conn.responseCode !in 200..299) throw IllegalStateException("Kullanım raporu sunucuya gönderilemedi.")
                    } finally { conn.disconnect() }
                }
            }
        }
    }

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
                        Text("Güvenlik ve konum paylaşımı", style = MaterialTheme.typography.titleMedium)
                        Text("İstersen görünür bildirimle yaklaşık 5 dakikada bir konum paylaşımını başlatabilirsin. Paylaşım açıkken bildirim kalır; istediğin zaman durdurabilirsin. Gizli takip yapılmaz.",
                            style = MaterialTheme.typography.bodySmall)
                        Button(
                            onClick = {
                                if (!locationPermission) {
                                    locationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                                } else {
                                    scope.launch {
                                        actionMessage = runCatching {
                                            val saved = withContext(Dispatchers.IO) {
                                                val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
                                                val location = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                                                    .asSequence()
                                                    .filter { manager.isProviderEnabled(it) }
                                                    .mapNotNull { provider ->
                                                        try {
                                                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                                                                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED)
                                                                manager.getLastKnownLocation(provider) else null
                                                        } catch (_: SecurityException) { null }
                                                    }
                                                    .maxByOrNull { it.time } ?: throw IllegalStateException("Konum bulunamadı. Konum servislerini açıp tekrar deneyin.")
                                                val secret = prefs.getString("device_secret", "").orEmpty()
                                                require(deviceId.isNotBlank() && server.isNotBlank() && secret.isNotBlank() && approved) { "Önce ebeveyn onayıyla aile bağlantısını tamamlayın." }
                                                val conn = URL(server.trimEnd('/') + "/v1/devices/$deviceId/location").openConnection() as HttpURLConnection
                                                try {
                                                    conn.requestMethod = "POST"; conn.connectTimeout = 15000; conn.readTimeout = 15000
                                                    conn.doOutput = true; conn.setRequestProperty("Content-Type", "application/json")
                                                    conn.setRequestProperty("X-Device-Secret", secret)
                                                    val body = JSONObject().put("latitude", location.latitude.toString())
                                                        .put("longitude", location.longitude.toString())
                                                        .put("accuracy", location.accuracy.toString()).toString()
                                                    conn.outputStream.use { it.write(body.toByteArray()) }
                                                    if (conn.responseCode !in 200..299) throw IllegalStateException("Sunucu konumu kaydedemedi.")
                                                    "Konum aile hesabına gönderildi. Zaman: " + java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale("tr", "TR")).format(java.util.Date(location.time))
                                                } finally { conn.disconnect() }
                                            }
                                            saved
                                        }.getOrElse { "Konum paylaşılamadı: ${it.message}" }
                                    }
                                }
                            },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (locationPermission) "Mevcut konumumu paylaş" else "Konum iznini ver") }
                        Button(
                            onClick = {
                                if (!locationPermission) {
                                    locationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                                } else if (approved) {
                                    try {
                                        val intent = Intent(context, LocationSharingService::class.java)
                                        ContextCompat.startForegroundService(context, intent)
                                        actionMessage = "Sürekli konum paylaşımı başladı. Bildirim alanındaki düğmeyle istediğin zaman durdurabilirsin."
                                    } catch (e: Exception) {
                                        actionMessage = "Konum paylaşımı başlatılamadı: ${e.message}"
                                    }
                                }
                            },
                            enabled = approved && !busy,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Canlı konum paylaşımını başlat") }
                        OutlinedButton(
                            onClick = {
                                context.stopService(Intent(context, LocationSharingService::class.java))
                                actionMessage = "Konum paylaşımı durduruldu."
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Konum paylaşımını durdur") }
                        Button(
                            onClick = {
                                scope.launch {
                                    actionMessage = runCatching {
                                        withContext(Dispatchers.IO) {
                                            val secret = prefs.getString("device_secret", "").orEmpty()
                                            require(approved && secret.isNotBlank()) { "Aile bağlantısı ebeveyn tarafından onaylanmalı." }
                                            val conn = URL(server.trimEnd('/') + "/v1/devices/$deviceId/sos").openConnection() as HttpURLConnection
                                            try {
                                                conn.requestMethod = "POST"; conn.connectTimeout = 15000; conn.readTimeout = 15000
                                                conn.doOutput = true; conn.setRequestProperty("Content-Type", "application/json")
                                                conn.setRequestProperty("X-Device-Secret", secret)
                                                conn.outputStream.use { it.write(JSONObject().put("message", "Çocuk cihazından yardım çağrısı").toString().toByteArray()) }
                                                if (conn.responseCode !in 200..299) throw IllegalStateException("Yardım çağrısı gönderilemedi.")
                                                "Yardım çağrısı aile sunucusuna iletildi."
                                            } finally { conn.disconnect() }
                                        }
                                    }.getOrElse { "SOS gönderilemedi: ${it.message}" }
                                }
                            },
                            enabled = approved && !busy,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("SOS — Yardım çağrısı gönder") }
                        if (actionMessage.isNotBlank()) Text(actionMessage, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                Card {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Bugünkü ekran süresi", style = MaterialTheme.typography.titleMedium)
                        if (usageAllowed) {
                            Text("${usageTotal / 60} sa ${usageTotal % 60} dk", style = MaterialTheme.typography.headlineMedium)
                            Text("Günlük özet, ebeveyn onayı bulunan aile hesabına raporlanır.", style = MaterialTheme.typography.bodySmall)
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
                    "Gizlilik: Ekran süresi için Android Kullanım Erişimi, konum için konum izni gerekir. Sürekli paylaşım yalnızca sen başlatırsan çalışır ve görünür bildirimle durdurulabilir. Mesaj, mikrofon veya ekran görüntüsü toplanmaz.",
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
