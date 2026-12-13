# İlk cihaz eşleştirme testi

## Ön koşul
- Render üzerinde API ve PostgreSQL servisi çalışır durumda olmalı.
- Ebeveyn uygulamasında HTTPS API adresi ve Render ortam değişkenindeki `ADMIN_API_KEY` girilip bağlantı testi başarılı olmalı.
- Ebeveyn ve çocuk APK'ları Android 6.0 veya üzeri cihazlara kurulmalı.

## Test akışı
1. Ebeveyn uygulamasını açın.
2. Sunucu adresi ve yönetim anahtarını girin; **Bağlantıyı Kaydet ve Test Et** düğmesine basın.
3. Çocuk profil adı girin ve **Profil Oluştur ve Davet Bağlantısı Üret** düğmesine basın.
4. Oluşan davet bağlantısını **Paylaş** ile çocuk telefonuna gönderin. Bağlantı 15 dakika içinde kullanılmalıdır.
5. Çocuk uygulamasını yükleyin ve davet bağlantısına dokunun. Uygulama cihaz kaydını otomatik gönderir.
6. Ebeveyn uygulamasında **Cihazları Yenile** düğmesine basın. Cihaz PENDING olarak görünür.
7. **Onayla** düğmesine basın. Çocuk uygulamasında onay durumu görünmelidir.
8. Aynı davet bağlantısını tekrar açmayı deneyin; tek kullanımlı olduğu için reddedilmelidir.

## Şu anki sürümün kapsamı
Bu test yalnızca hesap altında çocuk profili oluşturma, davet, cihaz kaydı ve ebeveyn onayını doğrular. Konum, ekran süresi, uygulama etkinliği, web filtreleme, bildirim veya başka izleme verileri bu sürümde toplanmaz. Bunlar ayrı, açık izinli modüller olarak geliştirilmelidir.
