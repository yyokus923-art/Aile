# FAMILY GUARDIAN — Ürün kapsamı ve mevcut uygulama durumu

## Ürün hedefi
Açık bilgilendirme ve Android'in resmi izinleriyle çalışan ebeveyn/çocuk güvenlik uygulaması. Türkçe arayüz, görünür izinler ve veri paylaşım kontrolleri esastır.

## Şu an kaynak kodunda bulunanlar
- Ebeveyn uygulamasından çocuk profili ve 15 dakika geçerli tek kullanımlık davet oluşturma.
- Davet bağlantısıyla çocuk cihazı kaydı; kayıt varsayılan olarak PENDING, ebeveyn onayı olmadan veri uç noktaları kabul edilmez.
- Cihaza özel rastgele sır; sunucuda SHA-256 özeti saklanır.
- Onaylı cihazdan kimliği doğrulanmış heartbeat.
- Çocuk uygulamasında Kullanım Erişimi izniyle bugünkü uygulama kullanımını yerel görüntüleme ve günlük özetini aile API'sine iletme.
- Konum için çocuk cihazında açık Android konum izni ve paylaş düğmesi; o anda cihazda bulunan son bilinen konum API'ye gönderilir; son 20 paylaşım ebeveyn panelinde geçmiş olarak görüntülenir. Sürekli arka plan takibi veya canlı konum akışı değildir.
- Çocuk uygulamasından SOS gönderme; ebeveyn panelinde SOS kayıtlarını görme ve alındı olarak işaretleme.
- Ebeveyn panelinde son paylaşılan koordinatı haritada açma.
- Uygulama bazında günlük dakika sınırı tanımlama; tam yönetilen Device Owner cihazında uygulamayı askıya alma, standart cihazda ise sınır aşımı bildirimi. Bu özellik Kullanım Erişimi izni gerektirir.
- Ebeveyn, son paylaşılan konumu 200 metre yarıçaplı güvenli alan olarak kaydedebilir; sonraki açık konum paylaşımlarında giriş/çıkış olayı hesaplanır. Bu henüz arka planda otomatik konum izleme değildir.

## Henüz geliştirilmemiş / doğrulanmamış özellikler
- Kurulumdan sonra kişiye özel dağıtım paketiyle otomatik aileye katılma (genel APK kendi başına aileyi belirleyemez).
- Arka planda sürekli konum, geçmiş rotalar, güvenli bölge/geofence ve giriş-çıkış uyarıları.
- Uygulama süre sınırlarının gerçek cihazlarda doğrulanması; standart Android modunda otomatik engelleme garantisi yoktur. Device Owner modunda askıya alma kodu eklendi ancak gerçek cihazda henüz test edilmedi.
- VPN/DNS tabanlı internet ve web filtreleme.
- Push bildirimleri, hesap/parola/MFA ve çok kullanıcılı RBAC.
- Web yönetim paneli, veri dışa aktarma/silme ve tam KVKK veri yaşam döngüsü.
- Fiziksel cihazlarda uçtan uca test, üretim imzası ve canlı backend dağıtımı.

## Eşleştirme ve gizlilik
Davet bağlantısı QR gerektirmez. Çocuk cihazında bağlantı açıldığında kayıt başlar; bu, uygulamanın kurulumdan sonra kendiliğinden doğru aileyi bulduğu anlamına gelmez. Konum paylaşımı çocuk uygulamasındaki görünür işlemle başlar. Gizli izleme, mesaj/klavye/mikrofon/kamera verisi toplama veya Android izin ekranlarını atlatma yoktur.

## Android derleme politikası
Ürün kapsamı tamamlanıp test edilene kadar CI yalnızca Kotlin kaynak kodunu derler; APK ve dağıtım ZIP'i üretmez. APK yayın kapısı ayrıca açılacaktır.
