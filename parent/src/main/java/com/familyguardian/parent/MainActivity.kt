package com.familyguardian.parent

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { ParentHome() } }
    }
}

@Composable
private fun ParentHome() {
    var childName by remember { mutableStateOf("") }
    var showInfo by remember { mutableStateOf(false) }
    Scaffold { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { Text("FAMILY GUARDIAN", style = MaterialTheme.typography.headlineMedium) }
            item { Text("Ebeveyn Paneli", style = MaterialTheme.typography.titleLarge) }
            item { Text("Aile cihazlarının güvenliğini şeffaf izinlerle yönetin.") }
            item { OutlinedTextField(value = childName, onValueChange = { childName = it }, label = { Text("Çocuk profili adı") }, modifier = Modifier.fillMaxWidth()) }
            item { Button(onClick = { showInfo = true }, enabled = childName.isNotBlank()) { Text("Eşleştirme sürecini başlat") } }
            item { Card { Column(Modifier.padding(16.dp)) {
                Text("Kontrol merkezi", style = MaterialTheme.typography.titleLarge)
                Text("Konum paylaşımı • Ekran süresi • Uygulama kullanımı • Güvenli bölgeler")
                Text("Bu başlangıç sürümünde canlı veri bağlantısı henüz etkin değildir.")
            } } }
            item { Text("Gizlilik: Çocuk cihazında hangi verilerin paylaşıldığı açıkça gösterilmelidir. İzinler kullanıcı tarafından Android ayarlarından verilir.") }
        }
    }
    if (showInfo) AlertDialog(onDismissRequest = { showInfo = false }, confirmButton = { TextButton(onClick = { showInfo = false }) { Text("Tamam") } }, title = { Text("Güvenli eşleştirme") }, text = { Text("Sunucu tarafında tek kullanımlık, süreli bir davet kodu üretilecektir. Bu sürümde backend eşleştirmesi henüz uygulanmadı.") })
}
