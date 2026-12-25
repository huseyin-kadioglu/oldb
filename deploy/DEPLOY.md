# OLDB production deploy prep (Sprint 4A)

Single VPS: **Caddy (HTTPS) → Spring Boot API → Postgres**. No Kubernetes, Redis, Kafka, S3, or managed DB.

## Prerequisites (when you are ready to go live)

- One VPS (2 GB RAM recommended)
- Domain DNS A/AAAA → VPS
- SMTP credentials
- Apple Developer team for Sign in with Apple + Associated Domains
- Filled `.env.prod` from `.env.prod.example`

This repo stage does **not** rent servers or deploy live.

## One-time on an existing Postgres (catalog already filled)

Do this against a **snapshot / staging copy**, never blindly on the only copy of production data:

```bash
# After API image is available and env points at the existing DB:
docker compose -f docker-compose.prod.yml --env-file .env.prod run --rm api \
  java -jar /app/app.jar \
  # Or use Flyway CLI:
  # flyway -url=... -user=... -password=... baseline -baselineVersion=1
```

Spring Boot Flyway can baseline via:

```
SPRING_FLYWAY_BASELINE_ON_MIGRATE=true  # only for the first cutover boot
SPRING_FLYWAY_BASELINE_VERSION=1
```

Then set `baseline-on-migrate=false` again. Schema must already match `V1__baseline.sql`.

## Fresh VPS install (empty disk)

```bash
cp .env.prod.example .env.prod
# edit secrets + domain
docker compose -f docker-compose.prod.yml --env-file .env.prod up -d --build
```

Flyway applies `V1__baseline.sql`; Hibernate runs `ddl-auto=validate`.

## Backups

```bash
export $(grep -v '^#' .env.prod | xargs)
./deploy/backup/backup.sh
# scp /var/backups/oldb/oldb-*.tar.enc off-box
./deploy/backup/restore.sh /path/to/oldb-XXXX.tar.enc
```

## E-posta (SMTP)

Aktivasyon ve şifre sıfırlama mailleri SMTP ile gider. Lokalde Mailpit (`localhost:8025`) mailleri yakalar, gerçek kutuya göndermez. Prod'da gerçek bir transactional SMTP sağlayıcısı gerekir (Resend, Brevo, Mailgun, Amazon SES, Postmark vb.; kendi mail sunucunuzu kurmayın, spam'e düşer).

1. Sağlayıcıda hesap açın ve gönderim alan adını ekleyin (ör. `oldb.app`).
2. Sağlayıcının verdiği DNS kayıtlarını alan adına ekleyin: SPF, DKIM ve önerilirse DMARC (`v=DMARC1; p=none; rua=mailto:...`). Doğrulama bitmeden mailler spam'e düşer veya reddedilir.
3. `.env.prod` içine yazın:
   - `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT=587` (STARTTLS prod'da zorunlu), `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`, `SPRING_MAIL_SSL_TRUST` (host ile aynı)
   - `APP_AUTH_MAIL_FROM=OLDB <noreply@your-domain.com>`: doğrulanmış alan adında olmalı. Çoğu sağlayıcıda SMTP kullanıcı adı bir e-posta adresi değildir (`resend`, `apikey` gibi), bu yüzden bu alan zorunlu; boş veya `example.com` ise API başlamaz.
4. Şifreleri yalnızca VPS'teki `.env.prod` içinde tutun, repoya koymayın. Parola sızarsa sağlayıcıdan yenisini üretip API'yi yeniden başlatın.
5. Canlıya almadan önce gerçek bir adresle kayıt olup aktivasyon ve şifre sıfırlama maillerinin Gmail ve iCloud'da gelen kutusuna (spam değil) düştüğünü deneyin.
6. Hacim: günlük birkaç yüz mail için sağlayıcıların ücretsiz katmanı yeter. Sağlayıcı panelinden bounce/şikayet oranını izleyin.

## iOS app env

Üretim derlemesi `oldb-mobile/eas.json` içindeki production profilini kullanır:

```
EXPO_PUBLIC_API_URL=https://oldb.app
EXPO_PUBLIC_PRIVACY_URL=https://oldb.app/privacy
EXPO_PUBLIC_TERMS_URL=https://oldb.app/terms
EXPO_PUBLIC_SUPPORT_URL=https://oldb.app/support
EXPO_PUBLIC_COMMUNITY_GUIDELINES_URL=https://oldb.app/community
```

`oldb.app` DNS ve HTTPS yayına alınmadan bu adresler çalışmaz. Apple Team ID değerini `deploy/static/.well-known/apple-app-site-association` içindeki `TEAMID` yerine yazın. Associated Domains uygulama tarafında `applinks:oldb.app` olarak ayarlıdır.

İnceleme hesabı repoda tutulmaz. Canlı API ayağa kalkınca önceden aktive edilmiş bir hesap oluşturun ve App Store Connect inceleme notuna yazın.
