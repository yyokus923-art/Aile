package com.familyguardian.parent

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("family_guardian", MODE_PRIVATE)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = androidx.compose.ui.graphics.Color(0xFF173B63),
                    secondary = androidx.compose.ui.graphics.Color(0xFF16836B),
                    background = androidx.compose.ui.graphics.Color(0xFFF4F6FA),
                    surface = androidx.compose.ui.graphics.Color.White
                )
            ) {
                ParentHome(
                    initialUrl = prefs.getString("server", "https://aile-takip-api.onrender.com") ?: "",
                    initialKey = prefs.getString("admin_key", "") ?: "",
                    onSave = { url, key ->
                        prefs.edit().putString("server", url).putString("admin_key", key).apply()
                    },
                    request = { url, key, path, method, body ->
                        withContext(Dispatchers.IO) {
                            val conn = URL(url.trimEnd('/') + path).openConnection() as HttpURLConnection
                            try {
                                conn.requestMethod = method
                                conn.connectTimeout = 18000
                                conn.readTimeout = 18000
                                conn.setRequestProperty("Accept", "application/json")
                                conn.setRequestProperty("Content-Type", "application/json")
                                if (key.isNotBlank()) conn.setRequestProperty("X-Admin-Key", key)
                                if (body != null) {
                                    conn.doOutput = true
                                    conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                                }
                                val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
                                val response = stream?.bufferedReader()?.use { it.readText() } ?: "{}"
                                if (conn.responseCode !in 200..299) {
                                    throw IllegalStateException("Sunucu hatası ${conn.responseCode}: ${response.take(180)}")
                                }
                                JSONObject(response)
                            } finally { conn.disconnect() }
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun ParentHome(
    initialUrl: String,
    initialKey: String,
    onSave: (String, String) -> Unit,
    request: suspend (String, String, String, String, String?) -> JSONObject
) {
    var server by remember { mutableStateOf(initialUrl) }
    var key by remember { mutableStateOf(initialKey) }
    var childName by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("Başlamak için sunucu bağlantısını kurun.") }
    var connectionOk by remember { mutableStateOf(false) }
    var children by remember { mutableStateOf(listOf<Pair<String, String>>()) }
    var devices by remember { mutableStateOf(listOf<JSONObject>()) }
    var snapshots by remember { mutableStateOf(mapOf<String, JSONObject>()) }
    var busy by remember { mutableStateOf(false) }
    var inviteLink by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    fun runTask(block: suspend () -> Unit) {
        scope.launch {
            busy = true
            try { block() }
            catch (e: Exception) {
                connectionOk = false
                message = e.message ?: "İşlem tamamlanamadı."
            } finally { busy = false }
        }
    }

    suspend fun refreshData() {
        val childJson = request(server, key, "/v1/admin/children", "GET", null)
            .optJSONArray("children") ?: JSONArray()
        children = (0 until childJson.length()).map { i ->
            childJson.getJSONObject(i).let { it.optString("id") to it.optString("displayName") }
        }
        val deviceJson = request(server, key, "/v1/admin/devices", "GET", null)
            .optJSONArray("devices") ?: JSONArray()
        val loadedDevices = (0 until deviceJson.length()).map { deviceJson.getJSONObject(it) }
        devices = loadedDevices
        val details = mutableMapOf<String, JSONObject>()
        loadedDevices.filter { it.optString("status") == "APPROVED" }.forEach { device ->
            val id = device.optString("id")
            runCatching {
                details[id] = request(server, key, "/v1/admin/devices/$id/snapshot", "GET", null)
            }
        }
        snapshots = details
        connectionOk = true
    }

    fun connectAndRefresh() = runTask {
        require(server.startsWith("https://")) { "Güvenli HTTPS sunucu adresi girin." }
        require(key.length >= 32) { "Yönetici anahtarı en az 32 karakter olmalı." }
        onSave(server.trim(), key)
        request(server, "", "/health", "GET", null)
        refreshData()
        message = "Bağlantı kuruldu. Aile paneli güncellendi."
    }

    LaunchedEffect(connectionOk, server, key) {
        if (connectionOk && server.isNotBlank() && key.length >= 32) {
            while (true) {
                kotlinx.coroutines.delay(30_000)
                runCatching { refreshData() }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar {
                NavigationBarItem(selected = true, onClick = {}, icon = { Text("⌂") }, label = { Text("Genel Bakış") })
                NavigationBarItem(selected = false, onClick = { showSettings = true }, icon = { Text("⚙") }, label = { Text("Ayarlar") })
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("FAMILY GUARDIAN", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text("Aile kontrol merkezi", style = MaterialTheme.typography.headlineMedium)
                    Text("Ailenizin dijital güvenliği tek ekranda.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("SİSTEM DURUMU", color = androidx.compose.ui.graphics.Color.White.copy(alpha = .75f), style = MaterialTheme.typography.labelMedium)
                        Text(if (connectionOk) "Sunucu bağlantısı aktif" else "Bağlantı kurulmadı",
                            color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.titleLarge)
                        Text("${children.size} çocuk profili  •  ${devices.size} bağlı cihaz",
                            color = androidx.compose.ui.graphics.Color.White.copy(alpha = .85f))
                        Button(
                            onClick = { connectAndRefresh() },
                            enabled = !busy && key.length >= 32,
                            colors = ButtonDefaults.buttonColors(containerColor = androidx.compose.ui.graphics.Color.White, contentColor = MaterialTheme.colorScheme.primary)
                        ) { Text(if (busy) "Bağlanıyor…" else "Bağlantıyı yenile") }
                    }
                }
            }
            item {
                Card(shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Çocuk cihazını aileye ekle", style = MaterialTheme.typography.titleLarge)
                        Text("Tek adımda profil ve güvenli davet bağlantısı oluştur. Davet çocuk cihazında açıldığında kayıt otomatik tamamlanır.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedTextField(
                            value = childName, onValueChange = { childName = it },
                            label = { Text("Çocuğun adı") }, singleLine = true,
                            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)
                        )
                        Button(
                            onClick = {
                                runTask {
                                    require(key.length >= 32) { "Önce Ayarlar bölümünden yönetici anahtarını kaydedin." }
                                    val profile = request(server, key, "/v1/admin/children", "POST",
                                        JSONObject().put("displayName", childName.trim()).toString())
                                    val invite = request(server, key, "/v1/admin/invitations", "POST",
                                        JSONObject().put("childProfileId", profile.getString("id")).toString())
                                    inviteLink = Uri.Builder().scheme("aileguardian").authority("enroll")
                                        .appendQueryParameter("server", server.trimEnd('/'))
                                        .appendQueryParameter("token", invite.getString("token")).build().toString()
                                    childName = ""
                                    refreshData()
                                    message = "Davet hazır. Bağlantıyı çocuk telefonunda açın. 15 dakika geçerlidir."
                                }
                            },
                            enabled = !busy && childName.isNotBlank() && key.length >= 32,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) { Text(if (busy) "Hazırlanıyor…" else "Tek dokunuşla davet oluştur") }
                    }
                }
            }
            if (inviteLink.isNotBlank()) item {
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Davet bağlantısı hazır", style = MaterialTheme.typography.titleMedium)
                        Text("Bu bağlantıyı yalnızca eşleştireceğiniz çocuk cihazında açın.", style = MaterialTheme.typography.bodySmall)
                        Text(inviteLink, style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                clipboard.setText(AnnotatedString(inviteLink))
                                message = "Davet panoya kopyalandı."
                            }) { Text("Kopyala") }
                            OutlinedButton(onClick = {
                                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, inviteLink)
                                context.startActivity(Intent.createChooser(send, "Davet bağlantısını gönder"))
                            }) { Text("Paylaş") }
                        }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Çocuk profilleri", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = { runTask { refreshData(); message = "Aile bilgileri güncellendi." } }, enabled = !busy && key.length >= 32) { Text("Yenile") }
                }
            }
            if (children.isEmpty()) item {
                Card(shape = RoundedCornerShape(16.dp)) {
                    Text("Henüz çocuk profili eklenmedi.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(children, key = { it.first }) { child ->
                var confirmDelete by remember(child.first) { mutableStateOf(false) }
                Card(shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(child.second, style = MaterialTheme.typography.titleMedium)
                        Text("Profil • ${child.first.take(8)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                runTask {
                                    val export = request(server, key, "/v1/admin/children/${child.first}/export", "GET", null)
                                    clipboard.setText(AnnotatedString(export.toString(2)))
                                    message = "${child.second} profili ve ilişkili veriler dışa aktarıldı; panoya kopyalandı."
                                }
                            }, enabled = !busy && key.length >= 32) { Text("Verileri dışa aktar") }
                            TextButton(onClick = { confirmDelete = true }, enabled = !busy) {
                                Text("Profili ve verileri sil", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
                if (confirmDelete) {
                    AlertDialog(
                        onDismissRequest = { confirmDelete = false },
                        title = { Text("Çocuk profilini ve tüm verilerini sil?") },
                        text = { Text("Bu işlem cihaz eşleşmelerini, konum geçmişini, kullanım raporlarını, güvenli alanları ve SOS kayıtlarını kalıcı olarak siler.") },
                        confirmButton = {
                            TextButton(onClick = {
                                confirmDelete = false
                                runTask {
                                    request(server, key, "/v1/admin/children/${child.first}", "DELETE", null)
                                    refreshData()
                                    message = "${child.second} profili ve ilişkili kişisel veriler silindi."
                                }
                            }) { Text("Kalıcı olarak sil", color = MaterialTheme.colorScheme.error) }
                        },
                        dismissButton = {
                            TextButton(onClick = { confirmDelete = false }) { Text("Vazgeç") }
                        }
                    )
                }
            }
            item { Text("Bağlı cihazlar", style = MaterialTheme.typography.titleLarge) }
            if (devices.isEmpty()) item {
                Card(shape = RoundedCornerShape(16.dp)) {
                    Text("Henüz çocuk cihazı bağlanmadı. Davet bağlantısını ikinci bir Android cihaza gönderin.",
                        Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(devices, key = { it.optString("id") }) { device ->
                Card(shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(device.optString("childName", "Çocuk") + " • " + device.optString("deviceName", "Android"),
                            style = MaterialTheme.typography.titleMedium)
                        Text(device.optString("deviceModel"), style = MaterialTheme.typography.bodySmall)
                        AssistChip(onClick = {}, label = { Text(
                            when (device.optString("status")) {
                                "APPROVED" -> "Onaylandı"
                                "PENDING" -> "Ebeveyn onayı bekliyor"
                                else -> "Eşleştirme reddedildi"
                            }
                        ) })
                        Text(
                            if (device.optString("lastSeen").isNotBlank()) "Son bağlantı: ${device.optString("lastSeen")}" else "Henüz çevrimiçi değil",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val detail = snapshots[device.optString("id")]
                        val location = detail?.optJSONObject("location")
                        val usage = detail?.optJSONObject("usage")
                        if (location != null) {
                            Text("Son paylaşılan konum: ${location.optString("latitude")}, ${location.optString("longitude")}",
                                style = MaterialTheme.typography.bodySmall)
                            Text("Konum zamanı: ${location.optString("recordedAt")}",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton(onClick = {
                                val uri = Uri.parse("https://www.google.com/maps/search/?api=1&query=${location.optString("latitude")},${location.optString("longitude")}")
                                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                            }) { Text("Haritada aç") }
                            OutlinedButton(onClick = {
                                runTask {
                                    request(server, key, "/v1/admin/devices/${device.optString("id")}/geofences", "POST",
                                        JSONObject().put("name", "Güvenli Alan")
                                            .put("latitude", location.optString("latitude"))
                                            .put("longitude", location.optString("longitude"))
                                            .put("radiusMeters", "200").toString())
                                    refreshData()
                                    message = "Son paylaşılan konum 200 metrelik güvenli alan olarak kaydedildi."
                                }
                            }, enabled = !busy) { Text("Bu konumu güvenli alan yap (200 m)") }
                        } else if (device.optString("status") == "APPROVED") {
                            Text("Henüz çocuk cihazından konum paylaşılmadı.", style = MaterialTheme.typography.bodySmall)
                        }
                        if (usage != null) {
                            Text("Bugünkü bildirilen ekran süresi: ${usage.optInt("totalMinutes")} dakika",
                                style = MaterialTheme.typography.bodySmall)
                            Text("Rapor zamanı: ${usage.optString("recordedAt")}",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        val locationHistory = detail?.optJSONArray("locationHistory") ?: JSONArray()
                        if (locationHistory.length() > 1) {
                            Text("Son konum paylaşımları", style = MaterialTheme.typography.titleSmall)
                            (0 until minOf(locationHistory.length(), 5)).forEach { historyIndex ->
                                val point = locationHistory.getJSONObject(historyIndex)
                                Text("${point.optString("recordedAt")} • ${point.optString("latitude")}, ${point.optString("longitude")}",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        val fenceEvents = detail?.optJSONArray("geofenceEvents") ?: JSONArray()
                        (0 until fenceEvents.length()).forEach { eventIndex ->
                            val event = fenceEvents.getJSONObject(eventIndex)
                            Text(
                                "Güvenli alan: ${event.optString("name")} • ${if (event.optString("transition") == "ENTERED") "Giriş" else "Çıkış"} • ${event.optString("createdAt")}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        var limitPackage by remember(device.optString("id")) { mutableStateOf("") }
                        var limitMinutes by remember(device.optString("id")) { mutableStateOf("60") }
                        val policies = detail?.optJSONArray("appLimits") ?: JSONArray()
                        if (policies.length() > 0) {
                            Text("Uygulama günlük sınırları", style = MaterialTheme.typography.titleSmall)
                            (0 until policies.length()).forEach { policyIndex ->
                                val policy = policies.getJSONObject(policyIndex)
                                Text("${policy.optString("packageName")}: günlük ${policy.optInt("dailyLimitMinutes")} dakika",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        OutlinedTextField(
                            value = limitPackage, onValueChange = { limitPackage = it },
                            label = { Text("Uygulama paket adı") }, singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = limitMinutes, onValueChange = { limitMinutes = it.filter(Char::isDigit).take(4) },
                            label = { Text("Günlük sınır (dakika)") }, singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(
                            onClick = {
                                runTask {
                                    val mins = limitMinutes.toIntOrNull() ?: error("Dakika sınırını girin.")
                                    request(server, key, "/v1/admin/devices/${device.optString("id")}/app-limits", "POST",
                                        JSONObject().put("packageName", limitPackage.trim())
                                            .put("dailyLimitMinutes", mins.toString()).toString())
                                    limitPackage = ""
                                    refreshData()
                                    message = "Uygulama günlük sınırı kaydedildi."
                                }
                            },
                            enabled = !busy && device.optString("status") == "APPROVED" &&
                                limitPackage.isNotBlank() && (limitMinutes.toIntOrNull() ?: 0) in 1..1440,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Günlük uygulama sınırı ekle") }
                        Text("Not: Uygulamayı otomatik askıya alma yalnızca Android Device Owner olarak tam yönetilen cihazlarda çalışır. Standart cihazda sınır aşımı bildirimi gösterilir.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val alerts = detail?.optJSONArray("sosAlerts") ?: JSONArray()
                        (0 until alerts.length()).forEach { alertIndex ->
                            val alert = alerts.getJSONObject(alertIndex)
                            Card(colors = CardDefaults.cardColors(containerColor = if (alert.optString("status") == "OPEN") MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant)) {
                                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text("SOS: ${alert.optString("message")}", style = MaterialTheme.typography.bodyMedium)
                                    Text("${alert.optString("createdAt")} • ${if (alert.optString("status") == "OPEN") "Yanıt bekliyor" else "Onaylandı"}",
                                        style = MaterialTheme.typography.bodySmall)
                                    if (alert.optString("status") == "OPEN") {
                                        TextButton(onClick = {
                                            runTask {
                                                request(server, key, "/v1/admin/sos/${alert.optString("id")}/acknowledge", "POST", "{}")
                                                refreshData()
                                                message = "SOS bildirimi alındı olarak işaretlendi."
                                            }
                                        }, enabled = !busy) { Text("Bildirimi aldım") }
                                    }
                                }
                            }
                        }
                        if (device.optString("status") == "PENDING") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    runTask {
                                        request(server, key, "/v1/admin/devices/${device.optString("id")}/decision", "POST",
                                            JSONObject().put("decision", "APPROVED").toString())
                                        refreshData()
                                        message = "Çocuk cihazı onaylandı."
                                    }
                                }, enabled = !busy) { Text("Cihazı onayla") }
                                OutlinedButton(onClick = {
                                    runTask {
                                        request(server, key, "/v1/admin/devices/${device.optString("id")}/decision", "POST",
                                            JSONObject().put("decision", "REJECTED").toString())
                                        refreshData()
                                        message = "Cihaz eşleştirmesi reddedildi."
                                    }
                                }, enabled = !busy) { Text("Reddet") }
                            }
                        }
                        else if (device.optString("status") == "APPROVED") {
                            OutlinedButton(onClick = {
                                runTask {
                                    request(server, key, "/v1/admin/devices/${device.optString("id")}/revoke", "POST", "{}")
                                    refreshData()
                                    message = "Çocuk cihazının aile bağlantısı kaldırıldı."
                                }
                            }, enabled = !busy) { Text("Cihaz bağlantısını kaldır") }
                        }
                    }
                }
            }
            item {
                Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                Text("Gizlilik: Konum yalnızca çocuk cihazındaki açık paylaşım düğmesiyle gönderilir. Ekran süresi için Kullanım Erişimi gerekir. Mesaj ve mikrofon verileri toplanmaz.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text("Sunucu ve güvenlik ayarları") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(server, { server = it }, label = { Text("Sunucu adresi") }, singleLine = true)
                    OutlinedTextField(key, { key = it }, label = { Text("Yönetici anahtarı") },
                        visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    Text("Anahtar yalnızca bu cihazda saklanır. Kimseyle paylaşmayın.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSave(server.trim(), key)
                    showSettings = false
                    message = "Ayarlar bu cihaza kaydedildi."
                    if (key.length >= 32) connectAndRefresh()
                }) { Text("Kaydet ve bağlan") }
            },
            dismissButton = { TextButton(onClick = { showSettings = false }) { Text("Kapat") } }
        )
    }
}
