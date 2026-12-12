# FAMILY GUARDIAN

Aile dijital güvenliği platformu. Ebeveyn ve çocuk Android uygulamaları ile güvenli backend.

## Proje durumu
Bu depo, derlenebilir başlangıç uygulaması ve CI yapılandırmasıdır. Üretim sürümü değildir. Gerçek cihazlarda test, güvenlik incelemesi, sunucu dağıtımı ve imzalı yayın APK'ları tamamlanmadan kullanıma hazır kabul edilmemelidir.

## Modüller
- `parent`: Ebeveyn paneli
- `child`: Çocuk cihazı uygulaması (şeffaf ve kullanıcı tarafından etkinleştirilen)
- `backend`: Ktor API başlangıç servisi
- `database`: PostgreSQL şeması
- `docs`: Mimari ve güvenlik notları

## Derleme
Android modülleri: `gradle :parent:assembleDebug :child:assembleDebug`
Backend: `gradle :backend:build`

APK çıktıları: `parent/build/outputs/apk/debug/parent-debug.apk` ve `child/build/outputs/apk/debug/child-debug.apk`.

## Önemli sınırlar
Normal Android uygulaması, Android izinleri ve işletim sistemi kısıtlamalarını aşamaz. Cihaz sahibinin açık izni gerekir. Device Owner özellikleri yalnızca Android Enterprise tarafından usulüne uygun yönetilen cihazlarda kullanılabilir. Gizli izleme, izin atlatma, tuş kaydı veya özel mesajların gizlice okunması bu projede yer almaz.
