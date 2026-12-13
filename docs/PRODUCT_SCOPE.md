# FAMILY GUARDIAN — Ürün kapsamı ve mevcut uygulama durumu

## Ürün hedefi
Açık bilgilendirme ve Android'in resmi izinleriyle çalışan ebeveyn/çocuk güvenlik uygulaması. Türkçe arayüz, görünür izinler ve veri paylaşım kontrolleri esastır.

## Şu an kaynak kodunda bulunanlar
- Ebeveyn uygulamasından çocuk profili ve 15 dakika geçerli tek kullanımlık davet oluşturma.
- Davet bağlantısıyla çocuk cihazı kaydı; kayıt varsayılan olarak PENDING, ebeveyn onayı olmadan veri uç noktaları kabul edilmez.
- Cihaza özel rastgele sır; sunucuda SHA-256 özeti saklanır.
- Onaylı cihazdan kimliği doğrulanmış heartbeat.
- Çocuk uygulamasında Kullanım Erişimi izniyle bugünkü uygulama kullanımını yerel görüntüleme ve günlük özetini aile API'sine iletme.
- Konum için açık Android konum izni ve tek seferlik paylaşım düğmesi. Ek olarak kullanıcı tarafından başlatılan, görünür bildirimli foreground service yaklaşık 5 dakikada bir konum yollar; kullanıcı uygulamadan veya bildirimden durdurabilir. Bu sırada geofence olayları yeni konum raporlarıyla hesaplanır.
- Çocuk uygulamasından SOS gönderme; ebeveyn panelinde SOS kayıtlarını görme ve alındı olarak işaretleme.
- Ebeveyn panelinde son paylaşılan koordinatı haritada açma.
- Uygulama bazında günlük dakika sınırı tanımlama; tam yönetilen Device Owner cihazında uygulamayı askıya alma, standart cihazda ise sınır aşımı bildirimi. Bu özellik Kullanım Erişimi izni gerektirir.
- Ebeveyn, son paylaşılan konumu 200 metre yarıçaplı güvenli alan olarak kaydedebilir; kullanıcı başlattığı görünür konum paylaşımı açıkken giriş/çıkış olayı hesaplanır.

## Henüz geliştirilmemiş / doğrulanmamış özellikler
- Kurulumdan sonra kişiye özel dağıtım paketiyle otomatik aileye katılma (genel APK kendi başına aileyi belirleyemez).
- Gerçek Android cihazlarda konum foreground service, üretici pil kısıtları ve yeniden başlatma davranışı doğrulanmalı.
- Uygulama süre sınırlarının gerçek cihazlarda doğrulanması; standart Android modunda otomatik engelleme garantisi yoktur. Device Owner modunda askıya alma kodu eklendi ancak gerçek cihazda henüz test edilmedi.
- VPN/DNS tabanlı internet ve web filtreleme.
- Push bildirimleri, hesap/parola/MFA ve çok kullanıcılı RBAC.
- Web yönetim paneli, hesap oturumu/MFA/RBAC ve tam KVKK süreçleri. Ebeveyn uygulamasına profil verisi JSON dışa aktarma ve bağlı verileri silme eklendi; sunucu başlangıcında saklama süresi dolan kayıtlar temizlenir.
- Fiziksel cihazlarda uçtan uca test, üretim imzası ve canlı backend dağıtımı.

## Eşleştirme ve gizlilik
Davet bağlantısı QR gerektirmez. Çocuk cihazında bağlantı açıldığında kayıt başlar; bu, uygulamanın kurulumdan sonra kendiliğinden doğru aileyi bulduğu anlamına gelmez. Konum paylaşımı çocuk uygulamasındaki görünür işlemle başlar. Gizli izleme, mesaj/klavye/mikrofon/kamera verisi toplama veya Android izin ekranlarını atlatma yoktur.

## Android derleme politikası
Ürün kapsamı tamamlanıp test edilene kadar CI yalnızca Kotlin kaynak kodunu derler; APK ve dağıtım ZIP'i üretmez. APK yayın kapısı ayrıca açılacaktır.
