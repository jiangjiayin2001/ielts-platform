[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
Set-Location $projectRoot

& pwsh -NoProfile -File .\scripts\check-runtime-secrets.ps1
if ($LASTEXITCODE -ne 0) {
    throw "Runtime secret precheck failed with exit code $LASTEXITCODE"
}

& docker compose up -d --wait redis business-api
if ($LASTEXITCODE -ne 0) {
    throw "Redis or Business API startup failed with exit code $LASTEXITCODE"
}

& docker compose run --rm --no-deps -e SPRING_PROFILES_ACTIVE=redis-probe business-api *> $null
if ($LASTEXITCODE -ne 0) {
    throw "Business API Redis probe failed with exit code $LASTEXITCODE"
}

$metrics = & docker exec ielts-platform-business-api-1 sh -lc 'wget -qO- http://127.0.0.1:8081/actuator/prometheus'
if (($metrics -join "`n") -notmatch 'ielts_redis_available\{[^}]*\}\s+1\.0') {
    throw 'Redis availability metric is not UP after the cache probe'
}

& docker compose stop redis
Start-Sleep -Seconds 2
$liveness = & docker exec ielts-platform-business-api-1 wget -qO- http://127.0.0.1:8081/actuator/health/liveness
$livenessExit = $LASTEXITCODE
$readiness = & docker exec ielts-platform-business-api-1 wget -qO- http://127.0.0.1:8081/actuator/health/readiness
$readinessExit = $LASTEXITCODE
if ($livenessExit -ne 0 -or $readinessExit -ne 0) {
    throw 'Business API liveness or readiness failed while Redis was stopped'
}

$webResponse = Invoke-WebRequest -Uri 'http://localhost:5173/api/v1/health' -UseBasicParsing -TimeoutSec 10
if ($webResponse.StatusCode -ne 200) {
    throw "Business API HTTP chain failed while Redis was stopped: HTTP $($webResponse.StatusCode)"
}

& docker compose start redis
& docker compose up -d --wait redis
if ($LASTEXITCODE -ne 0) {
    throw "Redis recovery failed with exit code $LASTEXITCODE"
}
& docker compose run --rm --no-deps -e SPRING_PROFILES_ACTIVE=redis-probe business-api *> $null
if ($LASTEXITCODE -ne 0) {
    throw "Redis recovery probe failed with exit code $LASTEXITCODE"
}

Write-Output 'REDIS_CACHE_READ_WRITE=PASS'
Write-Output 'REDIS_SECRET_AUTH=PASS'
Write-Output 'REDIS_METRIC=PASS'
Write-Output 'REDIS_FAILURE_CORE_API_DEGRADATION=PASS'
Write-Output 'REDIS_RECOVERY=PASS'