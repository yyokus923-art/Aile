# Aile Takip

Ebeveyn ve çocuk Android uygulamalarından ve Ktor/PostgreSQL backend'inden oluşan aile güvenliği projesi.

## Depo durumu

Bu depo şu anda **başlangıç iskeletidir**; üretime hazır bir ebeveyn kontrol ürünü değildir. Ebeveyn ve çocuk Compose ekranları vardır. Backend şu an yalnızca `GET /health` sunar. Gerçek hesap oturumu, cihaz kaydı, ebeveyn onayı, canlı eşleştirme ve uzaktan cihaz yönetimi henüz tamamlanmamıştır.

Güncel teknik denetim ve aşamalı geliştirme planı: [docs/IMPLEMENTATION_PLAN.md](docs/IMPLEMENTATION_PLAN.md). Güvenlik ilkeleri: [docs/SECURITY_REVIEW.md](docs/SECURITY_REVIEW.md).

## Modüller
- `parent`: Ebeveyn Android uygulaması.
- `child`: Çocuk Android uygulaması.
- `backend`: Ktor API.
- `database`: PostgreSQL şeması.
- `docs`: Mimari, güvenlik ve geliştirme planı.

## Derleme

```bash
gradle :parent:assembleDebug :child:assembleDebug
gradle :backend:build
```

Debug APK çıktıları:
- `parent/build/outputs/apk/debug/parent-debug.apk`
- `child/build/outputs/apk/debug/child-debug.apk`

Debug APK'lar test içindir; üretim imzalı sürüm değildir. CI'da başarılı derleme, fiziksel cihazda kurulum ve çalışma testinin yerine geçmez.

## Güvenlik

Uygulama yalnızca Android'in resmi izin ve cihaz yönetimi mekanizmalarını kullanır. Uygulama kimliği ve veri paylaşımı kullanıcıya açıkça bildirilir. Gizli izleme, izin atlatma, tuş kaydı veya özel mesajların gizlice okunması bu projede yer almaz.
