# Ücretsiz test sunucusu kurulumu (Render)

Bu depo `render.yaml` Blueprint tanımını içerir.

1. GitHub hesabınızla https://render.com giriş yapın.
2. New > Blueprint seçin ve `yyokus923-art/Aile` deposunu bağlayın.
3. Blueprint'in oluşturacağı `aile-takip-api` web servisi ve `aile-takip-db` veritabanını inceleyip Apply edin.
4. Dağıtım tamamlanınca API adresi `https://aile-takip-api.onrender.com` olur. `/health` adresi `status: ok` döndürmelidir.
5. Render Dashboard > aile-takip-api > Environment bölümündeki otomatik üretilmiş `ADMIN_API_KEY` değerini kopyalayın. Bu anahtarı kimseyle paylaşmayın.
6. Ebeveyn APK'sında sunucu adresi ve yönetim anahtarı alanlarını doldurup Bağlantıyı Kaydet ve Test Et düğmesine basın.

## Ücretsiz katmanın sınırları

Render ücretsiz web servisi bir süre trafik almadığında uykuya geçebilir; ilk istek yavaş açılabilir. Ücretsiz PostgreSQL deneme veritabanının süre ve kapasite sınırları vardır ve kalıcı üretim verisi için uygun değildir. Gerçek aile verilerini bu geçici test ortamında tutmayın. Süre dolmadan ücretli/kalıcı veritabanına geçiş veya yedekleme planı yapılmalıdır.

## Güvenlik

- `ADMIN_API_KEY` yalnızca ebeveyn cihazında tutulmalı, çocuk cihazına gönderilmemelidir.
- Davet bağlantısı tek kullanımlıdır ve 15 dakika sonra sona erer.
- Çocuk uygulaması sadece cihaz kimliği/modeli ve uygulama sürümünü eşleştirme için gönderir; bu sürüm konum, mesaj, mikrofon veya ekran verisi toplamaz.
- Bu MVP, çok kullanıcılı hesap/rol yönetimi ve üretim güvenlik denetimi tamamlanmadan geniş kullanıma açılmamalıdır.
