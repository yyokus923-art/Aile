# Aile Takip — Uygulama ve Mühendislik Yol Haritası

## Mevcut depo denetimi (2026-12-13)

Bu belge, `main` dalındaki kaynak kodu incelenerek hazırlanmıştır.

- Android tarafında `parent` ve `child` adında iki Kotlin/Jetpack Compose modülü vardır.
- Ebeveyn ekranındaki eşleştirme düğmesi yalnızca bilgilendirme penceresi açar; API çağrısı yapmaz.
- Çocuk uygulaması henüz cihaz kaydı yapmaz.
- Ktor backend yalnızca `GET /health` rotasını sunar.
- PostgreSQL şeması hesaplar, çocuk profilleri, davet tokenları ve izin olaylarını tanımlar; cihaz kayıt/onay tabloları yoktur.
- Android derleme iş akışı debug APK ve ZIP üretmeyi hedefler. Bu, imzalı üretim sürümü veya gerçek cihaz testi anlamına gelmez.
- Backend'in Docker tanımı vardır; ancak çalışan bir uzak sunucu adresi veya dağıtım yapılandırması depoda tanımlı değildir.

## Hedef mimari

1. **Ebeveyn uygulaması:** Hesap oturumu, çocuk profilleri, süreli davet bağlantısı/tokenı, bekleyen cihazlar, cihaz onayı/ret ve bağlantı durumu.
2. **Çocuk uygulaması:** İlk açılışta veri paylaşımını açıklayan bilgilendirme, aile davet bağlantısını alma, cihazı bekleyen kayıt olarak gönderme, onay durumunu gösterme.
3. **API:** Kimliği doğrulanmış ebeveyn işlemleri, tek kullanımlık ve süreli kayıt tokenı, cihaz kaydı, onay/ret, oran sınırlama ve denetim olayları.
4. **Veritabanı:** PostgreSQL; tokenların kendisi değil yalnızca güvenli özetleri saklanır. Cihaz durumu ve denetim geçmişi kalıcı tutulur.
5. **Android çalışma modeli:** Yalnızca gerekli ve açıklanmış izinler; görünür sistem bildirimleri gereken foreground service kullanımı; Android'in pil/arka plan kısıtlarına uyum. Gizli izleme veya izin atlatma yoktur.

## Aşamalar ve kabul ölçütleri

### A — Derlenebilir temel
- [ ] Ebeveyn ve çocuk debug APK'ları CI üzerinde derlenir.
- [ ] Backend derlemesi ve testleri CI üzerinde çalışır.
- [ ] Sağlık rotası servis durumunu ve sürüm bilgisini döndürür.
- [ ] Hata günlüklerinde parola, ham token veya kişisel veri yazılmaz.

### B — Kimlik ve eşleştirme
- [ ] Ebeveyn hesabı güvenli oturum açar.
- [ ] Ebeveyn, belirli çocuk profili için süreli ve tek kullanımlık davet oluşturur.
- [ ] Çocuk uygulaması davet bağlantısını kullanarak cihaz kaydı talebi gönderir.
- [ ] Kayıt talebi varsayılan olarak `PENDING` olur; onay olmadan aile verisine erişemez.
- [ ] Yalnızca aynı ebeveyn hesabı cihazı onaylayabilir veya reddedebilir.
- [ ] Token süresi, tekrar kullanımı, iptal ve kaba kuvvet denemeleri test edilir.

### C — Cihaz ve izin yönetimi
- [ ] Cihaz modeli, uygulama sürümü ve kayıt zamanı gibi asgari cihaz bilgileri gösterilir.
- [ ] Konum ve uygulama kullanımı gibi her özellik ayrı açıklanır ve ilgili Android izin akışıyla etkinleştirilir.
- [ ] Çocuk uygulamasında bağlantı, izin ve veri paylaşım durumu görülebilir.
- [ ] İzin geri alındığında sistem bunu algılar ve ebeveyn panelinde günceller.

### D — Kalite ve yayın
- [ ] API entegrasyon testleri ve veritabanı migration testleri.
- [ ] En az iki fiziksel Android cihazda eşleştirme testi.
- [ ] Ağ yok, token süresi dolmuş, tekrar kayıt, uygulama yeniden başlatma ve sunucu kesintisi senaryoları.
- [ ] Üretim imzalama anahtarı güvenli biçimde yönetilir; anahtar depoya eklenmez.
- [ ] APK hashleri ve sürüm notları yayınlanır.

## Geliştirme kuralı

Her aşama küçük ve gözden geçirilebilir commitlerle ilerletilir. Derleme ve test sonucu alınmadan özellik tamamlandı olarak işaretlenmez. Uzak sunucu dağıtımı, gerçek cihaz testi veya APK imzası yapılmadıysa bu durum açıkça belirtilir.
