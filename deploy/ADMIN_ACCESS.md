# OLDB yönetim paneli

Mevcut React uygulaması korunur. `npm run build:admin` ayrı bir giriş noktası kullanır. Docker derlemesi yalnız yönetim paketini Caddy imajına kopyalar. İnternet üzerinden iki giriş gerekir. İlkinde Caddy kullanıcı adı `oldb` ve ayrı bir erişim parolası, ikincisinde doğrulanmış OLDB yönetici hesabı kullanılır. Tarayıcı HTTP girişini bellekte tutabilir. Ortak cihazda özel pencere kullan ve çıkışta kapat.

## Yayın öncesi

1. Onaylı sürümü GitHub main dalına al. Sunucuda /opt/oldb altında temiz çalışma dizinini, geçerli yedeği ve önceki commit kimliğini doğrula. Sadece hızlı ileri güncelleme kullan.
2. DNS panelinde admin için A kaydını sunucunun IPv4 adresine yönlendir. Eski bir AAAA kaydı olmadığını doğrula.
3. Doğrulanmış hesabın ADMIN rolünü ayrı onayla tanımla. Normal hesapla erişimin reddedildiğini kontrol et.
4. `sudo docker run --rm -it caddy:2.8-alpine caddy hash-password` ile bağımsız bir parola için bcrypt özeti üret. Sunucudaki .env.prod dosyasına ADMIN_HASH değerini tek tırnak içinde ekle. Dolar işaretlerini koru. Dosya izni 600 olmalı. Parolayı terminal komutuna veya Git'e yazma.

## Manuel dağıtım

Aşağıdaki komutlar sunucuda çalışır. Yönetim etkin olduğu sürece her dağıtımda iki Compose dosyasını da kullan. Aynı terminalde devam et. Docker Compose API'nin CORS listesine yalnızca yönetim origin'ini ekler. API ve Caddy yenilenirken kısa kesinti olabilir. Veritabanını yeniden kurma veya kataloğu yeniden yükleme.

```bash
cd /opt/oldb
git status -sb
previous=$(git rev-parse HEAD)
echo "$previous"
git pull --ff-only origin main
export ADMIN_TAG=$(git rev-parse --short HEAD)
admin_compose() {
  sudo env ADMIN_TAG="$ADMIN_TAG" docker compose --env-file .env.prod -f docker-compose.prod.yml -f docker-compose.admin.yml "$@"
}
admin_compose config -q &&
admin_compose build caddy &&
admin_compose run --rm --no-deps caddy caddy validate --config /etc/caddy/Caddyfile
```

Hata varsa dur. Doğrulama geçince canlı değişiklik onayıyla devam et.

```bash
admin_compose up -d --no-deps --no-build --wait api &&
admin_compose up -d --no-deps --no-build --wait caddy
curl -fsS https://oldb.tr/actuator/health
curl -sSI https://admin.oldb.tr/admin/books
curl -fsS https://admin.oldb.tr/robots.txt
```

Beklenen sonuçlar UP, kimliksiz istekte 401 ve robots.txt içinde Disallow: /. Yönetici oturumunda X-Robots-Tag başlığını, kitap ve yazar listesini, iki vitrin alanını ve mağaza bağlantılarını kontrol et. Mobil girişin çalıştığını doğrula.

## pgAdmin

İsteğe bağlıdır. PostgreSQL için host portu açılmaz. Sunucuda .env.pgadmin dosyasını 600 izinle oluştur. PGADMIN_DEFAULT_EMAIL ve PGADMIN_DEFAULT_PASSWORD alanlarına ayrı giriş bilgileri gir. Bunlar ilk kurulumda kullanılır. Kalıcı pgadmin_data birimi oluşturulduktan sonra değişiklikleri pgAdmin içinden yap.

```bash
admin_compose --profile maintenance up -d --no-deps pgadmin
```

Windows PowerShell'de tünel açıkken panelde Veritabanı → pgAdmin’i aç bağlantısını kullan.

```powershell
ssh -N -L 127.0.0.1:5050:127.0.0.1:5050 -i "$HOME\.ssh\oldb" oldb@server.oldb.tr
```

pgAdmin'de sunucu kaydı için host db, port 5432, bakım veritabanı oldb_prod kullan. Ayrı bir PostgreSQL hesabı tanımla. Aşağıdaki örnek yalnız katalog okuma ve belirli alanları güncelleme yetkisi verir. Yetkileri ayrı onayla, oldb_prod veritabanındaki yönetici psql oturumunda uygula. Parolayı etkileşimli belirle.

```sql
CREATE ROLE oldb_catalog_editor LOGIN;
GRANT CONNECT ON DATABASE oldb_prod TO oldb_catalog_editor;
GRANT USAGE ON SCHEMA public TO oldb_catalog_editor;
GRANT SELECT ON books, authors, editorial_shelves, editorial_shelf_items, book_store_links TO oldb_catalog_editor;
GRANT UPDATE (title, description, cover_url, publication_year) ON books TO oldb_catalog_editor;
GRANT UPDATE (name, description, portrait, country, birth_year, death_year) ON authors TO oldb_catalog_editor;
\password oldb_catalog_editor
```

Manuel düzeltme öncesinde yedeği ve hedef satırı doğrula. Kullanıcı, parola ve rol tablolarını bu hesaba açma. İşin bitince tüneli Ctrl+C ile kapat ve sunucuda `admin_compose --profile maintenance stop pgadmin` çalıştır.

## İlk dağıtımı geri alma

Bakım konteynerini durdur. Ana Compose dosyasıyla önceki Caddy ve API ayarlarına dön. Bu panel sürümünde API kodu veya veritabanı şeması değişmiyor. Sonraki sürümlerde önceki imaj ve yapılandırma eşleşmesini yeniden değerlendir.

```bash
sudo docker compose --env-file .env.prod -f docker-compose.prod.yml up -d --no-deps --no-build --wait caddy api
curl -fsS https://oldb.tr/actuator/health
```

Yönetim adresini devreden çıkarıyorsan DNS kaydını da kaldır. Veritabanı birimlerini koru.
