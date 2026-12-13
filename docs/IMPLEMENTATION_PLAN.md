# FAMILY GUARDIAN — Uygulama ve doğrulama planı

## Kaynak kodunda mevcut
- İki Android Compose uygulaması ve Ktor/PostgreSQL API.
- Süreli/tek kullanımlık davet, bekleyen cihaz kaydı ve ebeveyn onayı.
- Cihaza özel kimlik doğrulama sırrı ve heartbeat.
- Çocuk cihazından açık izinle konum paylaşımı, ekran süresi özeti ve SOS API'leri.
- Ebeveyn panelinde konum, kullanım raporu ve SOS kayıtlarını gösterme.

## Tamamlanması gereken geliştirme aşamaları

### 1. Kimlik ve aile izolasyonu
- [ ] Tek yönetici anahtarı yerine gerçek ebeveyn oturumu, parola saklama, oturum yenileme ve MFA.
- [ ] Her ebeveynin yalnızca kendi çocuk profillerini/cihazlarını görebildiğini test et.
- [ ] Davet iptali, cihaz bağlantısını kaldırma ve cihaz sırrı döndürme.
- [ ] API oran sınırlama ve denetim kayıtları.

### 2. Konum ve güvenli alan
- [ ] Sürekli konum paylaşımı için görünür foreground service ve Android sürüm izin akışları.
- [ ] Konum geçmişi, saklama süresi ve silme.
- [ ] Ebeveynin güvenli alan oluşturması; cihaz tarafında giriş/çıkış tespiti.
- [ ] Konum kapalı, izin kaldırılmış, pil tasarrufu ve çevrimdışı senaryoları.

### 3. Ekran süresi ve uygulama sınırları
- [ ] Günlük/haftalık raporlar ve uygulama bazında limit tanımlama.
- [ ] Standart Android modunda yalnızca rapor/hatırlatma sun; zorla engelleme iddiasında bulunma.
- [ ] Tam yönetilen cihazlarda Device Owner üzerinden uygulama askıya alma için ayrı kurulum ve doğrulama.
- [ ] Kullanım izni kaldırılınca ebeveyn durumunu güncelle.

### 4. İnternet güvenliği
- [ ] Android VpnService ile kullanıcı onaylı, görünür DNS/domain filtreleme.
- [ ] Filtre listeleri, istisnalar, kapatma ve bağlantı kesilmesi davranışı.
- [ ] TLS içeriğini çözmeye veya özel mesajları okumaya çalışma.

### 5. SOS ve bildirim
- [ ] SOS için gerçek push bildirim sağlayıcısı ve ebeveyn alındı/çözüldü akışı.
- [ ] Ağ yokken güvenli kuyruk ve tekrar gönderim.
- [ ] Sahte/tekrarlı SOS önleme ve denetim izi.

### 6. Hesap, web ve KVKK
- [ ] Web yönetim paneli ve güvenli oturum.
- [ ] Veri dışa aktarma, silme, saklama politikası ve izin geçmişi.
- [ ] Çok dilli kaynak dizeleri; varsayılan Türkçe.
- [ ] Tehdit modellemesi ve bağımsız güvenlik incelemesi.

### 7. Yayın kapısı
- [ ] Backend entegrasyon ve migration testleri.
- [ ] İki veya daha fazla fiziksel Android cihazda eşleştirme/izin/konum/SOS testleri.
- [ ] Android 10–15 davranış testi ve pil/arka plan kısıtları.
- [ ] Üretim imzalama anahtarı güvenli CI secret olarak tanımlanır; depoya eklenmez.
- [ ] Üretim backend, PostgreSQL yedekleme, HTTPS, log ve alarm.
- [ ] Yalnızca tüm kritik testler geçince release APK ve dağıtım ZIP'i üretilir.

## Derleme politikası
CI şu aşamada `:parent:compileDebugKotlin` ve `:child:compileDebugKotlin` ile kaynak kod kontrolü yapar. Bu iş akışı APK üretmez. Derleme/test sonucu olmadan özellik tamamlandı sayılmaz; fiziksel cihaz ve canlı sunucu testi yapılmadan üretime hazır denmez.
