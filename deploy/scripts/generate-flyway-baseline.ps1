# Generates Flyway V1 baseline from Hibernate schema on an ISOLATED Postgres.
# Does not touch any existing local/prod database.
$ErrorActionPreference = "Stop"
$root = Resolve-Path (Join-Path $PSScriptRoot "..\..")
$backend = Join-Path $root "oldb-backend"
$outFile = Join-Path $backend "src\main\resources\db\migration\V1__baseline.sql"

$container = "oldb-flyway-baseline-tmp"
$port = 55432
$image = "postgres:16"

Write-Host "Starting isolated Postgres on localhost:$port ..."
cmd /c "docker rm -f $container >nul 2>&1"
docker run -d --name $container `
  -e POSTGRES_USER=oldb `
  -e POSTGRES_PASSWORD=oldb `
  -e POSTGRES_DB=oldb_baseline `
  -p "${port}:5432" `
  $image | Out-Null

try {
  $ready = $false
  for ($i = 0; $i -lt 40; $i++) {
    docker exec $container pg_isready -U oldb -d oldb_baseline 2>$null | Out-Null
    if ($LASTEXITCODE -eq 0) { $ready = $true; break }
    Start-Sleep -Seconds 1
  }
  if (-not $ready) { throw "Postgres did not become ready" }

  Write-Host "Bootstrapping schema via SchemaBootstrapIT ..."
  Push-Location $backend
  $env:OLDB_SCHEMA_BOOTSTRAP_JDBC_URL = "jdbc:postgresql://localhost:$port/oldb_baseline"
  $env:OLDB_SCHEMA_BOOTSTRAP_USER = "oldb"
  $env:OLDB_SCHEMA_BOOTSTRAP_PASSWORD = "oldb"
  ./mvnw -q -Dtest=SchemaBootstrapIT test
  if ($LASTEXITCODE -ne 0) { throw "SchemaBootstrapIT failed" }
  Pop-Location

  Write-Host "Dumping schema to $outFile ..."
  $rawFile = Join-Path $env:TEMP "oldb-baseline-raw.sql"
  docker exec $container pg_dump -U oldb -d oldb_baseline --schema-only --no-owner --no-privileges | Out-File -FilePath $rawFile -Encoding utf8
  if (-not (Test-Path $rawFile) -or (Get-Item $rawFile).Length -lt 500) { throw "Schema dump empty" }

  $lines = Get-Content $rawFile | Where-Object {
    $_ -notmatch '^\\restrict' -and
    $_ -notmatch '^\\unrestrict' -and
    $_ -notmatch '^-- Dumped' -and
    $_ -notmatch '^-- PostgreSQL database dump'
  }
  $header = @(
    '-- OLDB Flyway baseline (generated from Hibernate schema on an isolated Postgres).',
    '-- Existing databases that already have this schema: flyway baseline -baselineVersion=1',
    '-- Fresh installs: flyway migrate applies this file, then ddl-auto=validate.',
    ''
  )
  $dir = Split-Path $outFile -Parent
  New-Item -ItemType Directory -Force -Path $dir | Out-Null
  ($header + $lines) | Set-Content -Path $outFile -Encoding utf8
  Remove-Item $rawFile -Force -ErrorAction SilentlyContinue
  Write-Host "OK: $outFile ($((Get-Item $outFile).Length) bytes)"
}
finally {
  cmd /c "docker rm -f $container >nul 2>&1"
  Write-Host "Isolated container removed."
}
