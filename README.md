# FAMILY GUARDIAN

Ebeveyn Android uygulaması, çocuk Android uygulaması ve Ktor/PostgreSQL API'sinden oluşan aile güvenliği projesi.

## Mevcut doğrulanabilir kapsam

- Ebeveyn uygulamasında çocuk profili oluşturma ve 15 dakikalık, tek kullanımlık davet üretme.
- QR zorunlu değildir. Ebeveyn davet bağlantısını çocuk cihazında açarak kayıt yapar.
- Davet kaydı sonrasında çocuk cihazı **PENDING** durumunda bekler; ebeveyn panelinden açıkça onaylanmadan yönetilen cihaz olarak etkinleşmez.
- Her kayıt için rastgele cihaz sırrı üretilir; sunucuda yalnızca SHA-256 özeti tutulur.
- Onaylanan çocuk uygulaması, cihaz sırrını HTTPS üzerinden göndererek kimliği doğrulanmış heartbeat yapar.
- Ebeveyn panelinde cihaz onaylama/reddetme ve son bağlantı zamanı gösterilir.
- Çocuk cihazında Android Kullanım Erişimi izni verilirse bugünkü uygulama kullanımı yerel olarak görüntülenir.
- Android yeniden başlatma alıcısı ve görünür devam eden servis iskeleti vardır.

## Henüz tamamlanmamış üretim özellikleri

Konum ve konum geçmişi, coğrafi alanlar, uzaktan ekran süresi raporlama, uygulama zaman sınırları/engelleme, VPN/DNS web filtreleme, SOS, push bildirimleri, tam hesap/parola/MFA/RBAC sistemi, web yönetim paneli, veri dışa aktarma/silme akışları ve kapsamlı entegrasyon testleri henüz tamamlanmış değildir. Bu özellikler mevcut APK'da varmış gibi kabul edilmemelidir.

## Cihaz eşleştirme hakkında önemli not

Genel amaçlı tek bir APK, hangi ebeveyn hesabına ait olduğunu kendiliğinden güvenli biçimde bilemez. Bu nedenle mevcut sürümde davet bağlantısı gerekir. İstenen kurulum sonrası otomatik görünme deneyimi, her çocuk profiline özel, kısa ömürlü tek kullanımlık kimlik bilgisiyle oluşturulmuş kişiselleştirilmiş dağıtım paketi gerektirir; genel APK'ya sabit aile anahtarı gömülmez. Android kurulum ve izin onayları kullanıcı tarafından verilir.

## Derleme

```bash
gradle :parent:assembleDebug :child:assembleDebug
gradle :backend:build
```

CI, ebeveyn ve çocuk için debug APK üretir. Debug APK üretimi üretim imzası değildir; fiziksel cihaz testi ve canlı backend kurulumu yerine geçmez.

## Sunucu

Backend için PostgreSQL ve aşağıdaki ortam değişkenleri gerekir:

- `DB_URL`
- `DB_USER`
- `DB_PASSWORD`
- `ADMIN_API_KEY` (en az 32 karakter, güçlü ve gizli)

Sunucu yalnızca HTTPS arkasında yayınlanmalıdır. Gerçek veritabanı ve gizli anahtarlar yapılandırılmadan uygulama sunucuya bağlanamaz.

## Güvenlik ve gizlilik

Gizli izleme, izin atlatma, tuş kaydı veya özel mesajların gizlice okunması yoktur. Kullanım erişimi ve ileride eklenecek konum/filtreleme izinleri Android'in resmi izin akışları ve görünür bilgilendirme ile alınmalıdır.
