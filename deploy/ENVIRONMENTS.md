# OLDB ortam kurulumu

| Ortam | PostgreSQL | Docker projesi | E-posta |
| --- | --- | --- | --- |
| local | localhost üzerindeki oldb_local veya mevcut mydatabase | oldb | Mailpit |
| prod | db üzerindeki oldb_prod, oldb_prod rolü | oldb-prod | SMTP |

Otomatik testler test profiliyle bellekte H2 kullanır. Bu profil dağıtım için kullanılmaz.

## Yerel geliştirme

Depo kökünde .env.local yoksa .env.local.example dosyasını .env.local olarak kopyala.
Boş parola alanını doldur. LOCAL_JWT_SECRET için en az 32 rastgele baytın Base64 karşılığını kullan.
Örneğin Node ile aşağıdaki komutu her anahtar için ayrı çalıştır.

    node -p "require('node:crypto').randomBytes(48).toString('base64')"

Mevcut oldb_postgres_data biriminde ilk kurulumda kullanılan veritabanı adı, kullanıcı ve parola korunmalı.
Compose değişkenleri mevcut PostgreSQL rollerini değiştirmez. Yeni birimlerde oldb_local kullan.
.env.local ve .env.prod dosyalarını Git'e ekleme.

    docker compose --env-file .env.local config --quiet
    docker compose --env-file .env.local up -d
    cd oldb-backend
    ./mvnw spring-boot:run

Spring Boot depo kökünden veya oldb-backend içinden başlatılabilir. Varsayılan profil local.
Mobil cihazda oldb-mobile/.env.local içinde EXPO_PUBLIC_API_URL değerini geliştirme bilgisayarının
yerel ağ adresine ayarla. Kullanıcı oturumları JWT anahtarı değişince yeniden giriş gerektirebilir.

## Production

VPS üzerinde .env.prod.example dosyasından .env.prod oluştur. OLD_B_DOMAIN için protokol ve yol içermeyen alan adı kullan.
HTTPS adresleri bu değerden üretilir. SUPPORT_EMAIL, ACME_EMAIL, SMTP, gönderici,
yedekleme ve PostgreSQL bilgilerini doldur. SECURITY_JWT_SECRET_KEY için bağımsız bir Base64 anahtar üret.
PostgreSQL 17 için yeni bir production birimi kullan. Eski bir 16 veri dizinini doğrudan bağlama.
Dağıtım öncesinde yapılandırmayı sırları yazdırmadan doğrula.

    docker compose -f docker-compose.prod.yml --env-file .env.prod config --quiet

EAS production ortamında EXPO_PUBLIC_API_URL değerini aynı HTTPS kök adresine ayarla.
Mobil uygulama alan adını ve yasal sayfa bağlantılarını bu adresten türetir.
EXPO_PUBLIC_ değişkenleri uygulamada görünür. Bunlara gizli değer koyma.
Alan adı değişiminden sonra iOS uygulamasını yeniden derle ve Universal Links yapılandırmasını doğrula.

## Production kaynakları ve yönlendirme testi

Başlangıç hesabı 2 vCPU ve 4 GiB RAM olan bir VPS içindir. API 1 CPU ve 1536 MiB,
PostgreSQL 0,75 CPU ve 768 MiB, Caddy 0,25 CPU ve 256 MiB ile sınırlıdır.
API bellek sınırının yüzde 55'i JVM heap üst sınırıdır. Değerleri yük testi sonucuna göre güncelle.
Her production servisi en fazla üç adet 10 MiB Docker log dosyası tutar.

Caddy kendi sağlığını 127.0.0.1 üzerinde 8081 portundan kontrol eder. Dışarıdan API sağlığını
/actuator/health üzerinden izle. Sağlık kontrolü tek başına konteyneri yeniden başlatmaz.

Yeni controller yolları için deploy/Caddyfile ve deploy/scripts/check-routes.sh dosyalarını
birlikte güncelle. Depo kökünde PowerShell ile izole testi çalıştır.

    docker run --rm --network none -v "${PWD}/deploy:/checks:ro" -v "${PWD}/deploy/static:/srv/static:ro" caddy:2.8-alpine sh /checks/scripts/check-routes.sh

Bu test API yerine yerel bir HTTP yanıtı kullanır. TLS, gerçek API ve veritabanı bağlantısı ayrıca doğrulanmalıdır.
