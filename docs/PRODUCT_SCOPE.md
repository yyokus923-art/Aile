# FAMILY GUARDIAN — Ürün kapsamı ve uygulama planı

## Ürün hedefi
Açık bilgilendirme ve Android'in resmi izinleriyle çalışan, ebeveyn ve çocuk uygulamalarından oluşan aile güvenliği ürünü. Ebeveyn paneli Türkçe, mobil kullanım odaklı ve tek akışlı olacaktır.

## Eşleştirme akışı
1. Ebeveyn uygulaması tek dokunuşla çocuk profili ve 15 dakika geçerli, tek kullanımlık davet oluşturur.
2. Davet çocuk cihazında açılır; çocuk uygulaması cihazı sunucuya kaydeder.
3. Davet ebeveyn tarafından üretildiği ve tek kullanımlık olduğu için kayıt otomatik onaylanır; ayrıca bekleyen cihaz listesinde manuel onay gerekmez.
4. Ebeveyn paneli bağlı cihazı otomatik yenileyerek gösterir.
5. Aynı telefonda iki APK'nın kurulması, iki ayrı fiziksel cihaz arasında çalışma testinin yerini tutmaz. Gerçek eşleştirme için ikinci telefon veya Android emülatörü gerekir.

## Özellik hedefleri
- Aile ve çocuk profilleri, birden fazla çocuk cihazı
- Cihaz bağlantı durumu ve son görülme
- Konum paylaşımı: açık izin, görünür konum servisi ve çocuk cihazında sürekli bildirim
- Ekran süresi: Android Kullanım Erişimi izniyle günlük toplam ve uygulama bazlı süre
- Zaman planları ve mola hatırlatmaları
- Güvenli alan giriş/çıkış uyarıları (konum izni ve arka plan çalışma kısıtlarına bağlı)
- Günlük/haftalık raporlar ve ebeveyn bildirimleri
- İzin durumu, veri saklama süresi, dışa aktarma ve cihaz bağlantısını kaldırma

## Güvenlik ve gizlilik sınırları
- Gizli çalışma, uygulama gizleme veya başka uygulama gibi görünme yoktur.
- Android izin ekranları atlatılmaz; mikrofon, kamera, mesaj, klavye veya özel sohbet içeriği toplanmaz.
- Konum ve kullanım verileri yalnızca açıkça etkinleştirilen özellikler için işlenir.
- Çocuk uygulamasında çalışan özellikler ve veri paylaşımı görünür biçimde açıklanır.
- Tek kullanımlık davet bağlantısını elinde bulunduran cihaz otomatik eşleşir; davet bağlantısı özel tutulmalıdır.

## Mevcut uygulama durumu
Bu commit ile davet bağlantısıyla yapılan kayıt otomatik onaylanacak şekilde düzenlenmiştir. Bu değişiklik tam ebeveyn kontrol ürününün tamamlandığı anlamına gelmez. Konum, kullanım raporu, zaman sınırı, güvenli alan, hesap oturumu ve üretim güvenliği henüz ayrı geliştirme ve cihaz testleri gerektirir.

## Dağıtım notu
Backend kodu değiştiğinde Render servisi GitHub ana dalından yeniden dağıtılmalıdır. API'nin /health yanıtı yalnızca servis sağlığını doğrular; her özelliğin çalıştığını kanıtlamaz.
