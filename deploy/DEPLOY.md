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

## Docker rehearsal

Run from the repository root with Bash, OpenSSL and Docker Compose 2.24.4 or newer.

    bash deploy/scripts/rehearse.sh

The script builds the production API, applies migrations on empty PostgreSQL 17,
and checks the catalog and uploads through Caddy. It recreates containers, backs up
both volumes' application data, replaces the disposable volumes and tests recovery.
It uses a random project, an internal network, no published ports, HTTP inside the
network and no SMTP health probe. Public TLS, DNS and delivery require separate tests.

## Backups

Set OLDB_BACKUP_PASSPHRASE in the backup process environment from a private secret
store. Keep a separate recovery copy. Use a dedicated directory (default /var/backups/oldb).
Do not parse .env.prod with xargs. Run from the project root with db and api healthy.

    sh deploy/backup/backup.sh

### Daily offsite backup on a systemd VPS

Use the timer instead of a second cron job. It runs at 03:15 Istanbul time and
catches up after downtime. The service expects the checkout at /opt/oldb.
Configure the service account's SSH alias with a dedicated key and a verified host
key. On the remote host create a private oldb-backups directory and configure
independent retention. The remote account needs scp, sha256sum and mv.

Create /etc/oldb/backup-key with a single line containing the backup secret.
Set permissions to 0600 on that file and /etc/oldb/backup.env. Example environment:

    OLDB_BACKUP_HOST=oldb-vault
    OLDB_ALERT_URL=https://replace.invalid/webhook
    OLDB_BACKUP_KEEP_DAYS=14

The webhook must accept a JSON text field. The job uploads only the encrypted
archive and checks the remote SHA-256 before publishing it. Monitor the timer
and service journal separately for missed runs or unavailable webhooks.
Local pruning occurs after a successful local archive, before remote transfer.

After VPS setup and approval, install and check the job from the project root:

    install -m 0644 deploy/backup/oldb-backup.{service,timer} /etc/systemd/system/
    systemctl daemon-reload
    systemctl start oldb-backup.service
    journalctl -u oldb-backup.service -n 30
    systemctl enable --now oldb-backup.timer
    systemctl list-timers oldb-backup.timer

Run bash deploy/backup/test-daily.sh for a local simulation without network access.

Monitor exit status, copy successful archives off-host and verify the trusted copy
before recovery. Default local retention is 14 days. Schedule during a quiet period.
The PostgreSQL snapshot and uploads are captured sequentially. Pause writes if they
must represent exactly the same instant.

Restore only a trusted archive to a fresh project with an empty database and uploads
volume. Do not reuse production volume names. Use the same COMPOSE_PROJECT_NAME for
all recovery steps, and set the recovery secret in the shell environment.

    export COMPOSE_PROJECT_NAME=oldb-recovery
    docker compose -f docker-compose.prod.yml --env-file .env.prod build api
    docker compose -f docker-compose.prod.yml --env-file .env.prod up -d --wait db
    sh deploy/backup/restore.sh /path/to/oldb-XXXX.tar.enc

Check both resources before exposing the recovery project. If file extraction fails
after database restore, retry on a new empty recovery project. Database restore is
transactional, filesystem extraction is separate.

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
