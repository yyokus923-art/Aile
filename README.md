# FAMILY GUARDIAN

Ebeveyn Android uygulaması, çocuk Android uygulaması ve Ktor/PostgreSQL API'sinden oluşan aile güvenliği projesi.

## Şu an kaynak kodunda bulunanlar

- Ebeveyn çocuk profili oluşturabilir ve 15 dakika geçerli tek kullanımlık davet bağlantısı üretebilir. QR zorunlu değildir; bağlantı çocuk cihazında açılır.
- Çocuk cihazı kayıtta PENDING olur. Ebeveyn onayı olmadan telemetri API'leri veri kabul etmez.
- Cihaz başına rastgele kimlik sırrı üretilir; sunucuda SHA-256 özeti tutulur. Onaylı cihaz HTTPS üzerinden heartbeat gönderir.
- Çocuk uygulaması Kullanım Erişimi izniyle günlük uygulama kullanım raporu üretir ve onaylı aile hesabına iletir.
- Çocuk uygulaması tek seferlik konum paylaşımını destekler. Ayrıca çocuk/cihaz kullanıcısı açıkça başlatırsa görünür Android foreground service üzerinden yaklaşık 5 dakikada bir konum paylaşır; kalıcı bildirimde durdurma düğmesi bulunur. Bu sırada yeni konumlar güvenli alan giriş/çıkış hesaplamasını da tetikler.
- Ebeveyn paneli son konumu haritada açabilir ve o koordinatı 200 m güvenli alan merkezi olarak kaydedebilir. Giriş/çıkış olayları yalnızca yeni konum paylaşımı geldikçe hesaplanır.
- Ebeveyn uygulama bazında günlük dakika sınırı tanımlayabilir. Device Owner modunda uygulama askıya alma kodu; standart modda limit aşımı bildirimi bulunur. Gerçek cihaz doğrulaması henüz yapılmadı.
- Çocuk uygulamasından SOS çağrısı gönderilebilir; ebeveyn panelinde gösterilip alındı olarak işaretlenebilir.
- Veriler PostgreSQL'de saklanır; API şemayı başlatırken oluşturur. SQL migration dosyası da günceldir.

## Henüz tamamlanmamış işler

- Kişiye özel çocuk dağıtım paketiyle kurulum sonrası otomatik aileye katılma. Tek bir genel APK güvenli biçimde hangi aileye ait olduğunu kendiliğinden belirleyemez.
- Kullanıcı tarafından başlatılan görünür konum foreground service eklendi. Android üretici pil kısıtları, konum izinleri ve gerçek cihazda yeniden başlatma davranışı henüz doğrulanmadı.
- Uygulama sınırlarının gerçek cihazlarda doğrulanması. Device Owner modunda askıya alma kodu eklendi; standart Android modunda zorla engelleme yoktur.
- Kullanıcı onaylı VPN/DNS web filtreleme.
- Gerçek push bildirimleri; SOS şu an API/panel kaydıdır.
- Gerçek ebeveyn hesap oturumu, parola sıfırlama, MFA ve aile bazlı RBAC. Mevcut yönetim API'si hâlâ tek bir güçlü yönetici anahtarına dayanır.
- Web yönetim paneli ve tam aile bazlı RBAC/MFA. Ebeveyn uygulamasında JSON veri dışa aktarma ve profil ile ilişkili verileri kalıcı silme uç noktaları eklendi; saklama temizliği sunucu başlangıcında uygulanır.
- Fiziksel cihaz testleri, üretim imzası ve canlı backend/DB dağıtımı.

## Derleme ve yayın politikası

Ürün özellikleri tamamlanana kadar Android CI yalnızca Kotlin kaynak kodunu kontrol eder:

```bash
gradle :parent:compileDebugKotlin :child:compileDebugKotlin --no-daemon
gradle :backend:build
```

Bu aşamada CI APK veya dağıtım ZIP'i üretmez. APK yayın kapısı ancak kritik özellikler, entegrasyon testleri ve gerçek cihaz kontrolleri tamamlandıktan sonra açılacaktır.

Veri yaşam döngüsü: konum (varsayılan 90 gün), kullanım (180 gün), SOS (365 gün) ve geofence olayları (konum saklama süresi) eski kayıtları sunucu başlangıcında temizlenir. `LOCATION_RETENTION_DAYS`, `USAGE_RETENTION_DAYS`, `SOS_RETENTION_DAYS` ortam değişkenleriyle ayarlanabilir. Profil silme tüm bağlı cihaz ve telemetri kayıtlarını PostgreSQL `ON DELETE CASCADE` ile kaldırır.

## Sunucu yapılandırması

Backend için PostgreSQL ve ortam değişkenleri gerekir:

- `DB_URL`
- `DB_USER`
- `DB_PASSWORD`
- `ADMIN_API_KEY` (en az 32 karakter, güçlü ve gizli)

Sunucu yalnızca HTTPS arkasında yayınlanmalıdır. Depoda gerçek veritabanı parolası veya üretim imza anahtarı bulunmamalıdır.

## Güvenlik ve gizlilik

Gizli izleme, izin atlatma, tuş kaydı veya özel mesajların okunması yoktur. Konum ve kullanım erişimi Android'in resmi izin akışları ve görünür bilgilendirmeyle etkinleştirilir. Fiziksel cihaz ve canlı servis testleri yapılmadan uygulama üretime hazır sayılmaz.
