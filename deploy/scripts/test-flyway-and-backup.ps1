# Isolated Flyway migrate + encrypted backup/restore smoke test.
# Does not touch existing databases.
$ErrorActionPreference = "Stop"
$root = Resolve-Path (Join-Path $PSScriptRoot "..\..")
$backend = Join-Path $root "oldb-backend"
$work = Join-Path $env:TEMP ("oldb-flyway-test-" + [guid]::NewGuid().ToString("N").Substring(0, 8))
New-Item -ItemType Directory -Force -Path $work | Out-Null

$container = "oldb-flyway-test-tmp"
$port = 55433
$image = "postgres:16"
$passphrase = "test-backup-passphrase-only"

Write-Host "Work dir: $work"
cmd /c "docker rm -f $container >nul 2>&1"
docker run -d --name $container `
  -e POSTGRES_USER=oldb `
  -e POSTGRES_PASSWORD=oldb `
  -e POSTGRES_DB=oldb_migrate `
  -p "${port}:5432" `
  $image | Out-Null

try {
  for ($i = 0; $i -lt 40; $i++) {
    docker exec $container pg_isready -U oldb -d oldb_migrate 2>$null | Out-Null
    if ($LASTEXITCODE -eq 0) { break }
    Start-Sleep -Seconds 1
  }

  $migrationDir = Join-Path $backend "src\main\resources\db\migration"
  if (-not (Test-Path (Join-Path $migrationDir "V1__baseline.sql"))) {
    throw "Missing V1__baseline.sql — run generate-flyway-baseline.ps1 first"
  }

  Write-Host "Running Flyway migrate via Spring Boot (prod-like: validate + flyway) ..."
  Push-Location $backend
  $env:SPRING_DATASOURCE_URL = "jdbc:postgresql://localhost:$port/oldb_migrate"
  $env:SPRING_DATASOURCE_USERNAME = "oldb"
  $env:SPRING_DATASOURCE_PASSWORD = "oldb"
  $env:SPRING_JPA_HIBERNATE_DDL_AUTO = "validate"
  $env:SPRING_FLYWAY_ENABLED = "true"
  $env:SPRING_DOCKER_COMPOSE_ENABLED = "false"
  $env:CATALOG_OPENLIBRARY_IMPORT_ON_EMPTY = "false"
  $env:MANAGEMENT_HEALTH_MAIL_ENABLED = "false"
  $env:SECURITY_JWT_SECRET_KEY = "dGVzdC1vbmx5LWp3dC1zZWNyZXQta2V5LTMyLWJ5dGVzISE="
  $env:APP_AUTH_ACTIVATION_BASE_URL = "https://example.test/api/auth/activate"
  $env:APP_AUTH_FRONTEND_LOGIN_URL = "oldb://home"
  $env:APP_AUTH_PASSWORD_RESET_URL_TEMPLATE = "https://example.test/reset-password?token={token}"
  $env:SPRING_MAIL_HOST = "localhost"
  $env:SPRING_MAIL_USERNAME = "x"
  $env:SPRING_MAIL_PASSWORD = "y"
  $env:APP_CORS_ALLOWED_ORIGIN_PATTERNS = "https://example.test"
  # Use a lightweight test that boots context with flyway
  ./mvnw -q -Dtest=FlywayMigrateIT test
  if ($LASTEXITCODE -ne 0) { throw "FlywayMigrateIT failed" }
  Pop-Location

  Write-Host "Encrypted backup (openssl via Docker) ..."
  $dumpFile = Join-Path $work "oldb.dump"
  $encFile = Join-Path $work "oldb.dump.enc"
  docker exec $container pg_dump -U oldb -d oldb_migrate -Fc -f /tmp/oldb.dump
  docker cp "${container}:/tmp/oldb.dump" $dumpFile

  docker run --rm -v "${work}:/w" alpine:3.20 sh -c "apk add --no-cache openssl >/dev/null && openssl enc -aes-256-cbc -salt -pbkdf2 -in /w/oldb.dump -out /w/oldb.dump.enc -pass pass:$passphrase"
  if (-not (Test-Path $encFile)) { throw "Encrypted backup missing" }

  Write-Host "Restore into fresh database ..."
  docker exec $container psql -U oldb -d postgres -c "SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname = 'oldb_restore' AND pid <> pg_backend_pid();" | Out-Null
  docker exec $container psql -U oldb -d postgres -c "DROP DATABASE IF EXISTS oldb_restore;"
  docker exec $container psql -U oldb -d postgres -c "CREATE DATABASE oldb_restore;"
  $restored = Join-Path $work "oldb.restored.dump"
  docker run --rm -v "${work}:/w" alpine:3.20 sh -c "apk add --no-cache openssl >/dev/null && openssl enc -d -aes-256-cbc -pbkdf2 -in /w/oldb.dump.enc -out /w/oldb.restored.dump -pass pass:$passphrase"
  docker cp $restored "${container}:/tmp/oldb.restored.dump"
  docker exec $container pg_restore -U oldb -d oldb_restore --clean --if-exists /tmp/oldb.restored.dump
  $count = (docker exec $container psql -U oldb -d oldb_restore -tAc "select count(*) from information_schema.tables where table_schema='public'").Trim()
  Write-Host "Restored public tables: $count"
  if ([int]$count -lt 5) { throw "Restore produced too few tables" }

  Write-Host "PASS: flyway migrate + encrypted backup/restore"
}
finally {
  cmd /c "docker rm -f $container >nul 2>&1"
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}
