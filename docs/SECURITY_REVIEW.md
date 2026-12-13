# Güvenlik ve Gizlilik Tasarım Notları

## Güven sınırları
- Ebeveyn hesabı, API ve çocuk cihazı ayrı güven sınırlarıdır.
- Çocuk cihazından gelen hiçbir alan ebeveyn kimliği veya onay kanıtı sayılmaz.
- Cihaz kaydı yalnızca geçerli, süresi dolmamış ve kullanılmamış aile davetiyle başlatılır.
- Cihaz aile verilerine erişmeden önce sunucu tarafında ebeveyn onayı gerekir.

## Token gereksinimleri
- Kriptografik olarak güvenli rastgele token üret.
- Veritabanında ham token yerine SHA-256/HMAC özeti sakla.
- Tokenı tek kullanımlık, kısa ömürlü ve iptal edilebilir yap.
- Tokenları URL, uygulama günlükleri, analitik veya hata raporlarına yazma.
- Kayıt ve doğrulama uç noktalarına IP/cihaz bazlı oran sınırlaması uygula.

## Android gizlilik gereksinimleri
- Uygulama kimliği ve amacı doğru açıklanır.
- Konum, kullanım erişimi, bildirim erişimi gibi hassas izinler ayrı ayrı açıklanır; yalnızca özellik etkinleştirilirken istenir.
- Arka plan konum erişimi gerekiyorsa Android'in ilgili açıklama ve izin akışları izlenir.
- Sürekli çalışan işler için Android'in foreground service ve bildirim kuralları uygulanır.
- Uygulama kendisini PDF okuyucu gibi tanıtmaz, sistem ayarlarından saklanmaya veya kullanıcı iznini atlatmaya çalışmaz.
- Mesaj içerikleri, tuş vuruşları, mikrofon veya ekran gizlice toplanmaz.

## Olay kaydı
- Cihaz kaydı, ebeveyn onayı/ret, izin değişimi ve cihaz bağlantı durumu zaman damgasıyla kaydedilir.
- Günlüklerde parola, ham token, hassas konum geçmişi veya mesaj içeriği tutulmaz.
- Kullanıcıya ait veriler için silme ve saklama politikası ayrıca tanımlanır.

## Yayın öncesi zorunlu kontroller
- Kimlik doğrulama ve yetki kontrolü testleri.
- Başka bir aile hesabının cihazını onaylama girişimi testi.
- Token tekrar kullanımı ve süresi dolmuş token testleri.
- HTTPS zorunluluğu ve gizli anahtarların depoya konmadığının kontrolü.
- Bağımlılık ve Android manifest izin denetimi.
