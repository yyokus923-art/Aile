package com.familyguardian.parent

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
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
            MaterialTheme {
                ParentHome(
                    initialUrl = prefs.getString("server", "https://aile-takip-api.onrender.com") ?: "",
                    initialKey = prefs.getString("admin_key", "") ?: "",
                    onSave = { url, key -> prefs.edit().putString("server", url).putString("admin_key", key).apply() },
                    request = { url, key, path, method, body ->
                        withContext(Dispatchers.IO) {
                            val conn = (URL(url.trimEnd('/') + path).openConnection() as HttpURLConnection)
                            try {
                                conn.requestMethod = method
                                conn.connectTimeout = 15000
                                conn.readTimeout = 15000
                                conn.setRequestProperty("Content-Type", "application/json")
                                conn.setRequestProperty("X-Admin-Key", key)
                                if (body != null) {
                                    conn.doOutput = true
                                    conn.outputStream.use { it.write(body.toByteArray()) }
                                }
                                val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
                                val text = stream?.bufferedReader()?.use { it.readText() } ?: "{}"
                                if (conn.responseCode !in 200..299) throw IllegalStateException("Sunucu hatası ${conn.responseCode}: $text")
                                JSONObject(text)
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
    var message by remember { mutableStateOf("Sunucu adresini ve yönetim anahtarını girin.") }
    var children by remember { mutableStateOf(listOf<Pair<String, String>>()) }
    var devices by remember { mutableStateOf(listOf<JSONObject>()) }
    var busy by remember { mutableStateOf(false) }
    var inviteLink by remember { mutableStateOf("") }

    fun launchRequest(block: suspend () -> Unit) {
        // UI actions are launched by the caller's coroutine scope below.
    }

    val clipboard = LocalClipboardManager.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    fun run(action: suspend () -> Unit) {
        scope.launch {
            busy = true
            try { action() } catch (e: Exception) { message = e.message ?: "İşlem başarısız." }
            finally { busy = false }
        }
    }
    fun refresh() = run {
        val childJson = request(server, key, "/v1/admin/children", "GET", null).optJSONArray("children") ?: JSONArray()
        children = (0 until childJson.length()).map { childJson.getJSONObject(it).let { x -> x.optString("id") to x.optString("displayName") } }
        val deviceJson = request(server, key, "/v1/admin/devices", "GET", null).optJSONArray("devices") ?: JSONArray()
        devices = (0 until deviceJson.length()).map { deviceJson.getJSONObject(it) }
        message = "Bilgiler güncellendi."
    }

    Scaffold { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text("FAMILY GUARDIAN", style = MaterialTheme.typography.headlineMedium) }
            item { Text("Ebeveyn Yönetim Paneli", style = MaterialTheme.typography.titleLarge) }
            item { OutlinedTextField(server, { server = it }, label = { Text("Sunucu adresi (HTTPS)") }, modifier = Modifier.fillMaxWidth()) }
            item { OutlinedTextField(key, { key = it }, label = { Text("Yönetim anahtarı") }, modifier = Modifier.fillMaxWidth()) }
            item { Button(onClick = { onSave(server, key); run { request(server, key, "/health", "GET", null); message = "Sunucu bağlantısı başarılı." } }, enabled = !busy && server.startsWith("https://") && key.length >= 32, modifier = Modifier.fillMaxWidth()) { Text("Bağlantıyı Kaydet ve Test Et") } }
            item { Divider() }
            item { Text("Çocuk profili oluştur", style = MaterialTheme.typography.titleMedium) }
            item { OutlinedTextField(childName, { childName = it }, label = { Text("Çocuğun adı") }, modifier = Modifier.fillMaxWidth()) }
            item { Button(onClick = {
                run {
                    val profile = request(server, key, "/v1/admin/children", "POST", JSONObject().put("displayName", childName).toString())
                    val invitation = request(server, key, "/v1/admin/invitations", "POST", JSONObject().put("childProfileId", profile.getString("id")).toString())
                    val uri = Uri.Builder().scheme("aileguardian").authority("enroll").appendQueryParameter("server", server.trimEnd('/')).appendQueryParameter("token", invitation.getString("token")).build()
                    inviteLink = uri.toString()
                    childName = ""
                    message = "Davet oluşturuldu. Bağlantıyı çocuk cihazında açın. 15 dakika geçerlidir."
                    refresh()
                }
            }, enabled = !busy && childName.isNotBlank() && key.length >= 32, modifier = Modifier.fillMaxWidth()) { Text("Profil Oluştur ve Davet Bağlantısı Üret") } }
            if (inviteLink.isNotBlank()) item {
                Card { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Çocuk cihazında açılacak davet bağlantısı")
                    Text(inviteLink, style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { clipboard.setText(AnnotatedString(inviteLink)); message = "Davet bağlantısı panoya kopyalandı." }) { Text("Kopyala") }
                        OutlinedButton(onClick = {
                            val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, inviteLink)
                            context.startActivity(Intent.createChooser(share, "Davet bağlantısını gönder"))
                        }) { Text("Paylaş") }
                    }
                } }
            }
            item { Button(onClick = { refresh() }, enabled = !busy && key.length >= 32, modifier = Modifier.fillMaxWidth()) { Text("Cihazları Yenile") } }
            item { Text("Çocuk profilleri", style = MaterialTheme.typography.titleMedium) }
            if (children.isEmpty()) item { Text("Henüz profil bulunmuyor.") }
            items(children) { child -> Text("• ${child.second}  (${child.first.take(8)})") }
            item { Text("Cihaz onayları", style = MaterialTheme.typography.titleMedium) }
            if (devices.isEmpty()) item { Text("Henüz kayıtlı cihaz bulunmuyor.") }
            items(devices, key = { it.optString("id") }) { d ->
                Card { Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(d.optString("childName") + " — " + d.optString("deviceName"), style = MaterialTheme.typography.titleSmall)
                    Text(d.optString("deviceModel") + " • " + d.optString("status"))
                    if (d.optString("status") == "PENDING") Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { run { request(server, key, "/v1/admin/devices/${d.getString("id")}/decision", "POST", JSONObject().put("decision", "APPROVED").toString()); refresh() } }) { Text("Onayla") }
                        OutlinedButton(onClick = { run { request(server, key, "/v1/admin/devices/${d.getString("id")}/decision", "POST", JSONObject().put("decision", "REJECTED").toString()); refresh() } }) { Text("Reddet") }
                    }
                } }
            }
            item { Text(message, style = MaterialTheme.typography.bodySmall) }
            item { Text("Not: Davet bağlantısı tek kullanımlıktır ve 15 dakika sonra geçersiz olur. Yönetim anahtarını kimseyle paylaşmayın.", style = MaterialTheme.typography.bodySmall) }
        }
    }
}
