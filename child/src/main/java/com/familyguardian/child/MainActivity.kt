package com.familyguardian.child

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("FAMILY GUARDIAN", style = MaterialTheme.typography.headlineMedium)
                    Text("Çocuk Cihazı")
                    Text("Bu uygulama, ebeveyninizle paylaşılan güvenlik ayarlarını ve izin durumlarını açıkça göstermek için tasarlanmıştır.")
                    Card { Column(Modifier.padding(16.dp)) {
                        Text("Şeffaflık ve izinler", style = MaterialTheme.typography.titleLarge)
                        Text("Konum, kullanım bilgisi ve bildirim erişimi gibi özellikler yalnızca Android'in resmi izin akışlarıyla ve açık onayla etkinleştirilir.")
                    } }
                    Text("Henüz bir aile hesabına bağlanmadınız. Eşleştirme servisi bu geliştirme sürümünde etkin değildir.")
                }
            }
        }
    }
}
