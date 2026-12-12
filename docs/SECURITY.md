# Güvenlik ve gizlilik ilkeleri

- Çocuk cihazında izleme kapsamı ve paylaşılan veriler görünür olmalıdır.
- İzinler Android'in standart kullanıcı onay ekranlarıyla alınır; atlatılmaz.
- Enrollment token tek kullanımlık, kısa ömürlü, sunucu tarafında hash'lenmiş ve iptal edilebilir olmalıdır.
- APK içine API anahtarı, servis hesabı veya imza anahtarı gömülmez.
- Üretimde TLS, güvenli parola özeti, MFA, RBAC, oran sınırlama, audit log ve şifreli yedekleme gerekir.
- Normal uygulama modu ile Android Enterprise Device Owner modu ayrı ele alınır.
- Bu depo henüz üretim güvenlik denetiminden geçmemiştir.
