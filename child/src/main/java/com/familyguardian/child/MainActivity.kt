package com.familyguardian.child

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val link = intent?.data
        setContent { MaterialTheme { ChildHome(link) } }
    }
}

@Composable
private fun ChildHome(link: Uri?) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("family_guardian_child", android.content.Context.MODE_PRIVATE) }
    var status by remember { mutableStateOf("Aile daveti bekleniyor.") }
    var deviceId by remember { mutableStateOf(prefs.getString("device_id", "") ?: "") }
    var server by remember { mutableStateOf(prefs.getString("server", "") ?: "") }
    var busy by remember { mutableStateOf(false) }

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
                                .put("appVersion", "1.0.0")
                                .toString()
                            conn.outputStream.use { it.write(body.toByteArray()) }
                            val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
                            val text = stream?.bufferedReader()?.use { it.readText() } ?: "{}"
                            if (conn.responseCode !in 200..299) throw IllegalStateException(text)
                            JSONObject(text)
                        } finally { conn.disconnect() }
                    }
                    deviceId = result.getString("deviceId")
                    prefs.edit().putString("device_id", deviceId).putString("server", server).apply()
                    status = "Cihazınız ebeveyn onayı bekliyor."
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
                        "APPROVED" -> "Cihaz ebeveyn tarafından onaylandı."
                        "REJECTED" -> "Cihaz eşleştirmesi reddedildi."
                        else -> "Cihazınız ebeveyn onayı bekliyor."
                    }
                    if (state == "APPROVED" || state == "REJECTED") break
                } catch (_: Exception) { status = "Sunucuya erişilemiyor. Bağlantı yeniden denenecek." }
                kotlinx.coroutines.delay(15000)
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("FAMILY GUARDIAN", style = MaterialTheme.typography.headlineMedium)
        Text("Çocuk Cihazı", style = MaterialTheme.typography.titleLarge)
        Card { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Eşleştirme durumu", style = MaterialTheme.typography.titleMedium)
            Text(status)
            if (busy) CircularProgressIndicator()
        } }
        Text("Bu uygulama cihaz kaydı ve eşleştirme durumunu gösterir. Konum veya uygulama kullanım verisi şu an toplanmaz. Gelecekteki özellikler ayrı izin ve açık bilgilendirme gerektirir.")
        if (deviceId.isBlank()) Text("Ebeveyninizin verdiği davet bağlantısını bu cihazda açın. Davet tek kullanımlıdır ve 15 dakika geçerlidir.")
    }
}
