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

## iOS app env

```
EXPO_PUBLIC_API_URL=https://api.example.com
EXPO_PUBLIC_PRIVACY_URL=https://api.example.com/privacy
EXPO_PUBLIC_TERMS_URL=https://api.example.com/terms
EXPO_PUBLIC_SUPPORT_URL=https://api.example.com/support
EXPO_PUBLIC_COMMUNITY_GUIDELINES_URL=https://api.example.com/community
```

Set Apple Team ID in `deploy/static/.well-known/apple-app-site-association` and enable Associated Domains on the iOS app.
