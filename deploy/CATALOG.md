# İlk katalog aktarımı

Node.js 18+ ve Docker CLI kullanılır. Komutlar ana depo kökünden çalışır. Gerçek veriyi
dışarı aktarmadan, başka bir makineye göndermeden veya canlıya yazmadan önce ayrı onay al.

## Yalıtılmış test

    node deploy/scripts/test-catalog.cjs

Test ağsız, geçici PostgreSQL 17 konteynerinde iki veritabanı oluşturur.
Migration SQL dosyalarını sırayla çalıştırır. Flyway geçmişi oluşturmaz.
Kaynak ve hedef katalogları karşılaştırır. Bozuk bağlantı, beklenmeyen sütun,
geçersiz mağaza, ikinci aktarım ve değişmiş görsel örneklerini reddeder.

## Kapsam

Dokuz tablo için sütun listeleri deploy/scripts/catalog.cjs içindedir.
Yazar, çevirmen, kitap, tanımlayıcı, çok satan listesi ve öğeleri, vitrin ve öğeleri,
mağaza bağlantıları ve fiyatları taşınır. Türler kitap satırındadır. Şemada yayınevi
için yalnız publisher_id vardır. Taslak listeler ve pasif bağlantılar durumlarıyla korunur.
Kullanıcı tabloları, puanlar, yorumlar, avatarlar, created_by, updated_by,
admin_notes ve editor_notes aktarılmaz. Serbest metinler ve harici URL'ler otomatik
anonimleştirilmez. Aktarım öncesi içerik ve taslakları incele.

## Paket oluşturma

    node deploy/scripts/catalog.cjs export CONTAINER DATABASE USER DIRECTORY UPLOAD_ROOT

DIRECTORY yeni bir klasör olmalı. Örneğin önceden oluşturulmuş catalog-exports
klasörü altında yeni bir alt dizin seç. Sorgu tek bir salt okunur snapshot kullanır.
JSON bellekte işlenir. Kaynak sorgu çıktısı için sınır 256 MiB.
HTTP ve HTTPS görsellerinin URL'leri korunur, dışarıdan dosya indirilmez.
UPLOAD_ROOT kaynak uploads dizinidir. Yalnız başvurulan covers ve portraits dosyaları
pakete eklenir. Yerel dosya yoksa bu argüman atlanabilir. Desteklenmeyen yolları
ve eksik dosyaları aktarım öncesi gözden geçir.

## Boş hedefte prova

Önce hedefe uygulamanın migration'larını uygula. Uygulamayı yazmaya açmadan çalıştır.
Prova tablo kilidi alır ve tüm veritabanı değişikliklerini geri alır.

    node deploy/scripts/catalog.cjs import CONTAINER oldb_prod oldb_prod DIRECTORY

Yalnız güvenilir kaynaktan gelmiş paketi kullan. İçe aktarma görsel özetlerini kontrol eder.
Paket içindeki uploads dizini varsa canlıya geçiş sırasında yalnız bu dosyaları hedef
uploads birimine aynı alt yollarla, mevcut dosyaların üzerine yazmadan ayrıca yerleştir.
Veritabanı aracı Docker birimine yazmaz. Dosya izinlerini ve HTTP yanıtlarını kontrol et.

Gerçek yazma için onaydan sonra aynı komutun sonuna --apply eklenir. Hedefte tek bir
katalog kaydı bile varsa işlem durur. Tablolar ve kimlik sayaçları tek transaction içinde
güncellenir. Sonrasında dokuz tablonun sayılarını, örnek kitapları, vitrin sıralamasını,
kapakları ve fiyatları doğrula. Paket ile canlı veritabanı yedeğini ayrı tut.
