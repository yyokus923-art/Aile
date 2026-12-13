# FAMILY GUARDIAN — Çocuk cihazı Device Owner test kurulumu

Bu test kurulumu Android'in resmî Device Owner API'sini kullanır. Kurulum sırasında cihazın sahibi/ebeveyni bilgilendirilmiş şekilde yönetim yetkisi verir. Uygulama sistem ayarlarında "Cihaz Yetkilisi" olarak görünür ve devam eden bağlantı kontrolü için kalıcı bildirim gösterir.

## Emülatör hazırlığı
1. Android Studio > Device Manager > Create Device.
2. Pixel profili ve Android 14/15 sistem imajı seçin.
3. Emülatörü başlatın.
4. Device Owner kurulumu yalnızca yeni/fabrika ayarlarına döndürülmüş, henüz hesap eklenmemiş cihazda yapılabilir.
5. APK'yı yükleyin:
   `adb install -r Aile-Takip-Cocuk.apk`
6. Device Owner olarak kaydedin:
   `adb shell dpm set-device-owner com.familyguardian.child/.GuardianAdminReceiver`
7. Durumu kontrol edin:
   `adb shell dpm list-owners`
8. Ebeveyn uygulamasından davet oluşturup çocuk APK'sında davet bağlantısını açın.

## Sıfırlama
Test cihazı üzerinde Device Owner'ı kaldırmak için yönetim ayarlarından devreden çıkarın veya emülatörü fabrika ayarlarına döndürün. Üretim cihazında sıfırlama veri kaybına neden olabilir.

## Gerçek Android sınırları
- Device Owner, uygulamanın kaldırılmasını engelleyebilir; uygulama Android sistem ayarlarında görünür kalır.
- Servis devam eden, görünür bir Android bildirimi gösterir. Android üretici pil politikaları ve işletim sistemi kısıtlamaları yeniden başlatma sonrası başlatmayı geciktirebilir.
- Bu sürüm arka planda yalnızca bağlantı durumunu kontrol eder. Uygulama kullanımı raporu hâlâ cihaz üzerinde yereldir; ebeveyn sunucusuna gönderilmez.
- Ekran paylaşımı/uzaktan destek, Android MediaProjection oturumunda cihaz kullanıcısının açık onayını gerektirir.
- Keylogger, şifre çıkarma, özel mesaj/e-posta okuma, gizli kamera/mikrofon veya görünmez ekran kaydı içermez.
