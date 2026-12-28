# Sprint 9.1 — Yerel kaynak karşılaştırması

29 Aralık 2026 · Ortak Git atası `4f25c52`

| Kaynak | Uç commit | Diğer dalda olmayan commit | Ortak atadan beri değişen izlenen dosya |
| --- | --- | ---: | ---: |
| cursor/featured-books-and-activity | ef5def2 | 11 | 284 |
| dev | d91b52f | 3 | 62 |

Sayılar çalışma dizinindeki kaydedilmemiş düzenlemeleri içerir. Mobil bağımsız depodur. Ana depo sayımlarına dahil edilmedi.

## Karar bekleyen dosyalar

| Alan | Dosyalar | Öneri |
| --- | --- | --- |
| Yerel ortam | docker-compose.yml | Çalışan PostgreSQL 17 ve Mailpit ayarlarını koru. Mevcut veri birimini değiştirme. |
| Web | App.js, APIService.js | Cursor özellikleri ve yetkileriyle dev oturum davranışını birleştir. |
| Backend yapılandırması | oldb-backend/.env.example, oldb-backend/.gitignore, application.properties, application-prod.properties, application-test.properties | Örnekleri gerçek sırlar olmadan birleştir. Otomatik testleri izole tut. |
| Kimlik ve yetki | JwtAuthenticationFilter.java, SecurityConfiguration.java, AdminBootstrap.java, AuthController.java, AuthenticationService.java | Oturum sürekliliğini korurken erişim kurallarını ve yönetici kontrollerini doğrula. |
| E-posta | EmailController.java, MailService.java | dev tarafında silinen genel gönderim işlevini kaldır. Cursor sürümünde bu uç yalnız yöneticiye açık. SecurityConfigurationIT beklentilerini ve hız sınırı kurallarını gözden geçir. |
| İçerik | BookController.java, UserActivityController.java | Yeni kitap ve aktivite davranışını koru, dev ortam ayarlarını uygula. |
| Test | FlixlyApplicationTests.java | İzole test yapılandırmasıyla bağlamı çalıştır. |

Bu 18 dosyaya ek olarak dev tarafında izlenmeyen kök `.gitignore` mevcut sürümle birleştirilmeli. Mobil depo, yerel sırlar ve yedekler ana depoya girmemeli.

## Otomatik birleşebilen 11 dosya

BookSummaryView.js, ActivityFeedController.java, AdminController.java, AuthorApprovalController.java, BookApprovalController.java, CatalogEditorController.java, GenreController.java, ProfileSummaryController.java, ProfileInfoDTO.java, JwtService.java ve ProfileService.java.

## Doğrulama ve sınırlar

Ortak atadaki içerik ile iki çalışma dizininin içerikleri satır sonları normalize edilerek üç yönlü karşılaştırıldı. İki dizinde de `git diff --check` geçti. Metin düzeyinde birleşme, çalışma zamanı uyumluluğunu garanti etmez.

Birleştirmede Cursor tarafındaki BookDistributionTest ve GenrePreferenceAccessTest ile dev tarafındaki web ortam örneğini ayrıca dahil et. Boş kök package-lock.json, .expo ve backups dizinlerini dışarıda tut. Birleşim sonrasında backend testlerini, web derlemesini ve mobil tip ve lint kontrollerini çalıştır. GitHub ve canlı ortam işlemleri ayrı onay bekler.
