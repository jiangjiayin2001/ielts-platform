[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
Set-Location $projectRoot

$psOutput = & docker compose ps --format json
if ($LASTEXITCODE -ne 0) {
    throw "docker compose ps failed with exit code $LASTEXITCODE"
}
$services = @($psOutput | ForEach-Object { $_ | ConvertFrom-Json })
foreach ($required in @('web', 'api-gateway', 'business-api', 'ai-service', 'mysql', 'redis')) {
    $service = $services | Where-Object { $_.Service -eq $required } | Select-Object -First 1
    if (-not $service) {
        throw "Required Compose service is missing: $required"
    }
    if ($service.State -ne 'running' -or $service.Health -ne 'healthy') {
        throw "Compose service is not healthy: $required state=$($service.State) health=$($service.Health)"
    }
}

$requestId = 'compose-cross-service-001'
$traceId = '44444444444444444444444444444444'
$health = Invoke-WebRequest -Uri 'http://localhost:5173/api/v1/health' `
    -Headers @{ 'X-Request-Id' = $requestId; 'X-Trace-Id' = $traceId } `
    -UseBasicParsing -TimeoutSec 10
if ($health.StatusCode -ne 200) {
    throw "Web to Gateway to Business API returned HTTP $($health.StatusCode)"
}
if ($health.Headers['X-Request-Id'] -ne $requestId -or $health.Headers['X-Trace-Id'] -ne $traceId) {
    throw 'Request or trace ID mismatch across the Compose HTTP chain'
}

$homeResponse = Invoke-WebRequest -Uri 'http://localhost:5173/' -UseBasicParsing -TimeoutSec 10
if ($homeResponse.StatusCode -ne 200) {
    throw "Web homepage returned HTTP $($homeResponse.StatusCode)"
}

& docker exec ielts-platform-ai-service-1 python -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8000/health/liveness', timeout=3)" *> $null
if ($LASTEXITCODE -ne 0) {
    throw 'AI Service liveness check failed'
}

$webToMysql = & docker exec ielts-platform-web-1 sh -c 'if nc -z -w 2 mysql 3306 2>/dev/null; then echo ALLOWED; else echo BLOCKED; fi'
$webToRedis = & docker exec ielts-platform-web-1 sh -c 'if nc -z -w 2 redis 6379 2>/dev/null; then echo ALLOWED; else echo BLOCKED; fi'
$webToAi = & docker exec ielts-platform-web-1 sh -c 'if nc -z -w 2 ai-service 8000 2>/dev/null; then echo ALLOWED; else echo BLOCKED; fi'
if ($webToMysql -ne 'BLOCKED' -or $webToRedis -ne 'BLOCKED' -or $webToAi -ne 'BLOCKED') {
    throw "Web network isolation failed: mysql=$webToMysql redis=$webToRedis ai=$webToAi"
}

$aiProbeScript = @"
import socket
import sys
rc = 1
try:
    connection = socket.create_connection(('mysql', 3306), 2)
    connection.close()
    rc = 0
except OSError:
    pass
print('ALLOWED' if rc == 0 else 'BLOCKED')
sys.exit(9 if rc == 0 else 0)
"@
$aiEgress = & docker exec ielts-platform-ai-service-1 python -c $aiProbeScript
if ($aiEgress -ne 'BLOCKED') {
    throw 'AI Service can reach the core MySQL network'
}

$networkLines = @{}
foreach ($container in @(
    'ielts-platform-web-1',
    'ielts-platform-api-gateway-1',
    'ielts-platform-business-api-1',
    'ielts-platform-mysql-1',
    'ielts-platform-ai-service-1',
    'ielts-platform-redis-1'
)) {
    $networkLines[$container] = & docker inspect -f '{{range $k,$v := .NetworkSettings.Networks}}{{$k}} {{end}}' $container
}
if ($networkLines['ielts-platform-mysql-1'] -notmatch 'data-network' -or $networkLines['ielts-platform-mysql-1'] -match 'edge-network|backend-network|cache-network|ai-network') {
    throw 'MySQL network membership is invalid'
}
if ($networkLines['ielts-platform-business-api-1'] -notmatch 'backend-network' -or $networkLines['ielts-platform-business-api-1'] -notmatch 'data-network' -or $networkLines['ielts-platform-business-api-1'] -notmatch 'cache-network') {
    throw 'Business API network membership is invalid'
}

$published = & docker compose ps --format json | ForEach-Object { ([CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
Set-Location $projectRoot

$psOutput = & docker compose ps --format json
if ($LASTEXITCODE -ne 0) {
    throw "docker compose ps failed with exit code $LASTEXITCODE"
}
$services = @($psOutput | ForEach-Object { $_ | ConvertFrom-Json })
foreach ($required in @('web', 'api-gateway', 'business-api', 'ai-service', 'mysql', 'redis')) {
    $service = $services | Where-Object { $_.Service -eq $required } | Select-Object -First 1
    if (-not $service) {
        throw "Required Compose service is missing: $required"
    }
    if ($service.State -ne 'running' -or $service.Health -ne 'healthy') {
        throw "Compose service is not healthy: $required state=$($service.State) health=$($service.Health)"
    }
}

$requestId = 'compose-cross-service-001'
$traceId = '44444444444444444444444444444444'
$health = Invoke-WebRequest -Uri 'http://localhost:5173/api/v1/health' `
    -Headers @{ 'X-Request-Id' = $requestId; 'X-Trace-Id' = $traceId } `
    -UseBasicParsing -TimeoutSec 10
if ($health.StatusCode -ne 200) {
    throw "Web to Gateway to Business API returned HTTP $($health.StatusCode)"
}
if ($health.Headers['X-Request-Id'] -ne $requestId -or $health.Headers['X-Trace-Id'] -ne $traceId) {
    throw 'Request or trace ID mismatch across the Compose HTTP chain'
}

$homeResponse = Invoke-WebRequest -Uri 'http://localhost:5173/' -UseBasicParsing -TimeoutSec 10
if ($homeResponse.StatusCode -ne 200) {
    throw "Web homepage returned HTTP $($homeResponse.StatusCode)"
}

& docker exec ielts-platform-ai-service-1 python -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8000/health/liveness', timeout=3)" *> $null
if ($LASTEXITCODE -ne 0) {
    throw 'AI Service liveness check failed'
}

$webToMysql = & docker exec ielts-platform-web-1 sh -c 'if nc -z -w 2 mysql 3306 2>/dev/null; then echo ALLOWED; else echo BLOCKED; fi'
$webToRedis = & docker exec ielts-platform-web-1 sh -c 'if nc -z -w 2 redis 6379 2>/dev/null; then echo ALLOWED; else echo BLOCKED; fi'
$webToAi = & docker exec ielts-platform-web-1 sh -c 'if nc -z -w 2 ai-service 8000 2>/dev/null; then echo ALLOWED; else echo BLOCKED; fi'
if ($webToMysql -ne 'BLOCKED' -or $webToRedis -ne 'BLOCKED' -or $webToAi -ne 'BLOCKED') {
    throw "Web network isolation failed: mysql=$webToMysql redis=$webToRedis ai=$webToAi"
}

$aiProbeScript = @"
import socket
import sys
rc = 1
try:
    connection = socket.create_connection(('mysql', 3306), 2)
    connection.close()
    rc = 0
except OSError:
    pass
print('ALLOWED' if rc == 0 else 'BLOCKED')
sys.exit(9 if rc == 0 else 0)
"@
$aiEgress = & docker exec ielts-platform-ai-service-1 python -c $aiProbeScript
if ($aiEgress -ne 'BLOCKED') {
    throw 'AI Service can reach the core MySQL network'
}

$networkLines = @{}
foreach ($container in @(
    'ielts-platform-web-1',
    'ielts-platform-api-gateway-1',
    'ielts-platform-business-api-1',
    'ielts-platform-mysql-1',
    'ielts-platform-ai-service-1',
    'ielts-platform-redis-1'
)) {
    $networkLines[$container] = & docker inspect -f '{{range $k,$v := .NetworkSettings.Networks}}{{$k}} {{end}}' $container
}
if ($networkLines['ielts-platform-mysql-1'] -notmatch 'data-network' -or $networkLines['ielts-platform-mysql-1'] -match 'edge-network|backend-network|cache-network|ai-network') {
    throw 'MySQL network membership is invalid'
}
if ($networkLines['ielts-platform-business-api-1'] -notmatch 'backend-network' -or $networkLines['ielts-platform-business-api-1'] -notmatch 'data-network' -or $networkLines['ielts-platform-business-api-1'] -notmatch 'cache-network') {
    throw 'Business API network membership is invalid'
}

$published = & docker compose ps --format json | ForEach-Object { ($_ | ConvertFrom-Json).Publishers } | Where-Object { $_.PublishedPort -gt 0 }
if (@($published).Count -ne 1 -or $published.Service -ne 'web' -or $published.PublishedPort -ne 5173) {
    throw 'Only the Web service may publish a host port'
}

Write-Output 'COMPOSE_SERVICES_HEALTHY=PASS'
Write-Output 'WEB_HOME=PASS'
Write-Output 'WEB_GATEWAY_BUSINESS_CHAIN=PASS'
Write-Output "REQUEST_ID=$requestId"
Write-Output "TRACE_ID=$traceId"
Write-Output 'AI_SERVICE_HEALTH=PASS'
Write-Output 'WEB_NETWORK_ISOLATION=PASS'
Write-Output 'AI_MYSQL_ISOLATION=PASS'
Write-Output 'ONLY_WEB_PORT_PUBLISHED=PASS'
 | ConvertFrom-Json).Publishers } | Where-Object { [CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
Set-Location $projectRoot

$psOutput = & docker compose ps --format json
if ($LASTEXITCODE -ne 0) {
    throw "docker compose ps failed with exit code $LASTEXITCODE"
}
$services = @($psOutput | ForEach-Object { $_ | ConvertFrom-Json })
foreach ($required in @('web', 'api-gateway', 'business-api', 'ai-service', 'mysql', 'redis')) {
    $service = $services | Where-Object { $_.Service -eq $required } | Select-Object -First 1
    if (-not $service) {
        throw "Required Compose service is missing: $required"
    }
    if ($service.State -ne 'running' -or $service.Health -ne 'healthy') {
        throw "Compose service is not healthy: $required state=$($service.State) health=$($service.Health)"
    }
}

$requestId = 'compose-cross-service-001'
$traceId = '44444444444444444444444444444444'
$health = Invoke-WebRequest -Uri 'http://localhost:5173/api/v1/health' `
    -Headers @{ 'X-Request-Id' = $requestId; 'X-Trace-Id' = $traceId } `
    -UseBasicParsing -TimeoutSec 10
if ($health.StatusCode -ne 200) {
    throw "Web to Gateway to Business API returned HTTP $($health.StatusCode)"
}
if ($health.Headers['X-Request-Id'] -ne $requestId -or $health.Headers['X-Trace-Id'] -ne $traceId) {
    throw 'Request or trace ID mismatch across the Compose HTTP chain'
}

$homeResponse = Invoke-WebRequest -Uri 'http://localhost:5173/' -UseBasicParsing -TimeoutSec 10
if ($homeResponse.StatusCode -ne 200) {
    throw "Web homepage returned HTTP $($homeResponse.StatusCode)"
}

& docker exec ielts-platform-ai-service-1 python -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8000/health/liveness', timeout=3)" *> $null
if ($LASTEXITCODE -ne 0) {
    throw 'AI Service liveness check failed'
}

$webToMysql = & docker exec ielts-platform-web-1 sh -c 'if nc -z -w 2 mysql 3306 2>/dev/null; then echo ALLOWED; else echo BLOCKED; fi'
$webToRedis = & docker exec ielts-platform-web-1 sh -c 'if nc -z -w 2 redis 6379 2>/dev/null; then echo ALLOWED; else echo BLOCKED; fi'
$webToAi = & docker exec ielts-platform-web-1 sh -c 'if nc -z -w 2 ai-service 8000 2>/dev/null; then echo ALLOWED; else echo BLOCKED; fi'
if ($webToMysql -ne 'BLOCKED' -or $webToRedis -ne 'BLOCKED' -or $webToAi -ne 'BLOCKED') {
    throw "Web network isolation failed: mysql=$webToMysql redis=$webToRedis ai=$webToAi"
}

$aiProbeScript = @"
import socket
import sys
rc = 1
try:
    connection = socket.create_connection(('mysql', 3306), 2)
    connection.close()
    rc = 0
except OSError:
    pass
print('ALLOWED' if rc == 0 else 'BLOCKED')
sys.exit(9 if rc == 0 else 0)
"@
$aiEgress = & docker exec ielts-platform-ai-service-1 python -c $aiProbeScript
if ($aiEgress -ne 'BLOCKED') {
    throw 'AI Service can reach the core MySQL network'
}

$networkLines = @{}
foreach ($container in @(
    'ielts-platform-web-1',
    'ielts-platform-api-gateway-1',
    'ielts-platform-business-api-1',
    'ielts-platform-mysql-1',
    'ielts-platform-ai-service-1',
    'ielts-platform-redis-1'
)) {
    $networkLines[$container] = & docker inspect -f '{{range $k,$v := .NetworkSettings.Networks}}{{$k}} {{end}}' $container
}
if ($networkLines['ielts-platform-mysql-1'] -notmatch 'data-network' -or $networkLines['ielts-platform-mysql-1'] -match 'edge-network|backend-network|cache-network|ai-network') {
    throw 'MySQL network membership is invalid'
}
if ($networkLines['ielts-platform-business-api-1'] -notmatch 'backend-network' -or $networkLines['ielts-platform-business-api-1'] -notmatch 'data-network' -or $networkLines['ielts-platform-business-api-1'] -notmatch 'cache-network') {
    throw 'Business API network membership is invalid'
}

$published = & docker compose ps --format json | ForEach-Object { ($_ | ConvertFrom-Json).Publishers } | Where-Object { $_.PublishedPort -gt 0 }
if (@($published).Count -ne 1 -or $published.Service -ne 'web' -or $published.PublishedPort -ne 5173) {
    throw 'Only the Web service may publish a host port'
}

Write-Output 'COMPOSE_SERVICES_HEALTHY=PASS'
Write-Output 'WEB_HOME=PASS'
Write-Output 'WEB_GATEWAY_BUSINESS_CHAIN=PASS'
Write-Output "REQUEST_ID=$requestId"
Write-Output "TRACE_ID=$traceId"
Write-Output 'AI_SERVICE_HEALTH=PASS'
Write-Output 'WEB_NETWORK_ISOLATION=PASS'
Write-Output 'AI_MYSQL_ISOLATION=PASS'
Write-Output 'ONLY_WEB_PORT_PUBLISHED=PASS'
.PublishedPort -gt 0 }
$nonWebPublished = @($published | Where-Object { [CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
Set-Location $projectRoot

$psOutput = & docker compose ps --format json
if ($LASTEXITCODE -ne 0) {
    throw "docker compose ps failed with exit code $LASTEXITCODE"
}
$services = @($psOutput | ForEach-Object { $_ | ConvertFrom-Json })
foreach ($required in @('web', 'api-gateway', 'business-api', 'ai-service', 'mysql', 'redis')) {
    $service = $services | Where-Object { $_.Service -eq $required } | Select-Object -First 1
    if (-not $service) {
        throw "Required Compose service is missing: $required"
    }
    if ($service.State -ne 'running' -or $service.Health -ne 'healthy') {
        throw "Compose service is not healthy: $required state=$($service.State) health=$($service.Health)"
    }
}

$requestId = 'compose-cross-service-001'
$traceId = '44444444444444444444444444444444'
$health = Invoke-WebRequest -Uri 'http://localhost:5173/api/v1/health' `
    -Headers @{ 'X-Request-Id' = $requestId; 'X-Trace-Id' = $traceId } `
    -UseBasicParsing -TimeoutSec 10
if ($health.StatusCode -ne 200) {
    throw "Web to Gateway to Business API returned HTTP $($health.StatusCode)"
}
if ($health.Headers['X-Request-Id'] -ne $requestId -or $health.Headers['X-Trace-Id'] -ne $traceId) {
    throw 'Request or trace ID mismatch across the Compose HTTP chain'
}

$homeResponse = Invoke-WebRequest -Uri 'http://localhost:5173/' -UseBasicParsing -TimeoutSec 10
if ($homeResponse.StatusCode -ne 200) {
    throw "Web homepage returned HTTP $($homeResponse.StatusCode)"
}

& docker exec ielts-platform-ai-service-1 python -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8000/health/liveness', timeout=3)" *> $null
if ($LASTEXITCODE -ne 0) {
    throw 'AI Service liveness check failed'
}

$webToMysql = & docker exec ielts-platform-web-1 sh -c 'if nc -z -w 2 mysql 3306 2>/dev/null; then echo ALLOWED; else echo BLOCKED; fi'
$webToRedis = & docker exec ielts-platform-web-1 sh -c 'if nc -z -w 2 redis 6379 2>/dev/null; then echo ALLOWED; else echo BLOCKED; fi'
$webToAi = & docker exec ielts-platform-web-1 sh -c 'if nc -z -w 2 ai-service 8000 2>/dev/null; then echo ALLOWED; else echo BLOCKED; fi'
if ($webToMysql -ne 'BLOCKED' -or $webToRedis -ne 'BLOCKED' -or $webToAi -ne 'BLOCKED') {
    throw "Web network isolation failed: mysql=$webToMysql redis=$webToRedis ai=$webToAi"
}

$aiProbeScript = @"
import socket
import sys
rc = 1
try:
    connection = socket.create_connection(('mysql', 3306), 2)
    connection.close()
    rc = 0
except OSError:
    pass
print('ALLOWED' if rc == 0 else 'BLOCKED')
sys.exit(9 if rc == 0 else 0)
"@
$aiEgress = & docker exec ielts-platform-ai-service-1 python -c $aiProbeScript
if ($aiEgress -ne 'BLOCKED') {
    throw 'AI Service can reach the core MySQL network'
}

$networkLines = @{}
foreach ($container in @(
    'ielts-platform-web-1',
    'ielts-platform-api-gateway-1',
    'ielts-platform-business-api-1',
    'ielts-platform-mysql-1',
    'ielts-platform-ai-service-1',
    'ielts-platform-redis-1'
)) {
    $networkLines[$container] = & docker inspect -f '{{range $k,$v := .NetworkSettings.Networks}}{{$k}} {{end}}' $container
}
if ($networkLines['ielts-platform-mysql-1'] -notmatch 'data-network' -or $networkLines['ielts-platform-mysql-1'] -match 'edge-network|backend-network|cache-network|ai-network') {
    throw 'MySQL network membership is invalid'
}
if ($networkLines['ielts-platform-business-api-1'] -notmatch 'backend-network' -or $networkLines['ielts-platform-business-api-1'] -notmatch 'data-network' -or $networkLines['ielts-platform-business-api-1'] -notmatch 'cache-network') {
    throw 'Business API network membership is invalid'
}

$published = & docker compose ps --format json | ForEach-Object { ($_ | ConvertFrom-Json).Publishers } | Where-Object { $_.PublishedPort -gt 0 }
if (@($published).Count -ne 1 -or $published.Service -ne 'web' -or $published.PublishedPort -ne 5173) {
    throw 'Only the Web service may publish a host port'
}

Write-Output 'COMPOSE_SERVICES_HEALTHY=PASS'
Write-Output 'WEB_HOME=PASS'
Write-Output 'WEB_GATEWAY_BUSINESS_CHAIN=PASS'
Write-Output "REQUEST_ID=$requestId"
Write-Output "TRACE_ID=$traceId"
Write-Output 'AI_SERVICE_HEALTH=PASS'
Write-Output 'WEB_NETWORK_ISOLATION=PASS'
Write-Output 'AI_MYSQL_ISOLATION=PASS'
Write-Output 'ONLY_WEB_PORT_PUBLISHED=PASS'
.Service -ne 'web' })
$invalidWebPorts = @($published | Where-Object { [CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
Set-Location $projectRoot

$psOutput = & docker compose ps --format json
if ($LASTEXITCODE -ne 0) {
    throw "docker compose ps failed with exit code $LASTEXITCODE"
}
$services = @($psOutput | ForEach-Object { $_ | ConvertFrom-Json })
foreach ($required in @('web', 'api-gateway', 'business-api', 'ai-service', 'mysql', 'redis')) {
    $service = $services | Where-Object { $_.Service -eq $required } | Select-Object -First 1
    if (-not $service) {
        throw "Required Compose service is missing: $required"
    }
    if ($service.State -ne 'running' -or $service.Health -ne 'healthy') {
        throw "Compose service is not healthy: $required state=$($service.State) health=$($service.Health)"
    }
}

$requestId = 'compose-cross-service-001'
$traceId = '44444444444444444444444444444444'
$health = Invoke-WebRequest -Uri 'http://localhost:5173/api/v1/health' `
    -Headers @{ 'X-Request-Id' = $requestId; 'X-Trace-Id' = $traceId } `
    -UseBasicParsing -TimeoutSec 10
if ($health.StatusCode -ne 200) {
    throw "Web to Gateway to Business API returned HTTP $($health.StatusCode)"
}
if ($health.Headers['X-Request-Id'] -ne $requestId -or $health.Headers['X-Trace-Id'] -ne $traceId) {
    throw 'Request or trace ID mismatch across the Compose HTTP chain'
}

$homeResponse = Invoke-WebRequest -Uri 'http://localhost:5173/' -UseBasicParsing -TimeoutSec 10
if ($homeResponse.StatusCode -ne 200) {
    throw "Web homepage returned HTTP $($homeResponse.StatusCode)"
}

& docker exec ielts-platform-ai-service-1 python -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8000/health/liveness', timeout=3)" *> $null
if ($LASTEXITCODE -ne 0) {
    throw 'AI Service liveness check failed'
}

$webToMysql = & docker exec ielts-platform-web-1 sh -c 'if nc -z -w 2 mysql 3306 2>/dev/null; then echo ALLOWED; else echo BLOCKED; fi'
$webToRedis = & docker exec ielts-platform-web-1 sh -c 'if nc -z -w 2 redis 6379 2>/dev/null; then echo ALLOWED; else echo BLOCKED; fi'
$webToAi = & docker exec ielts-platform-web-1 sh -c 'if nc -z -w 2 ai-service 8000 2>/dev/null; then echo ALLOWED; else echo BLOCKED; fi'
if ($webToMysql -ne 'BLOCKED' -or $webToRedis -ne 'BLOCKED' -or $webToAi -ne 'BLOCKED') {
    throw "Web network isolation failed: mysql=$webToMysql redis=$webToRedis ai=$webToAi"
}

$aiProbeScript = @"
import socket
import sys
rc = 1
try:
    connection = socket.create_connection(('mysql', 3306), 2)
    connection.close()
    rc = 0
except OSError:
    pass
print('ALLOWED' if rc == 0 else 'BLOCKED')
sys.exit(9 if rc == 0 else 0)
"@
$aiEgress = & docker exec ielts-platform-ai-service-1 python -c $aiProbeScript
if ($aiEgress -ne 'BLOCKED') {
    throw 'AI Service can reach the core MySQL network'
}

$networkLines = @{}
foreach ($container in @(
    'ielts-platform-web-1',
    'ielts-platform-api-gateway-1',
    'ielts-platform-business-api-1',
    'ielts-platform-mysql-1',
    'ielts-platform-ai-service-1',
    'ielts-platform-redis-1'
)) {
    $networkLines[$container] = & docker inspect -f '{{range $k,$v := .NetworkSettings.Networks}}{{$k}} {{end}}' $container
}
if ($networkLines['ielts-platform-mysql-1'] -notmatch 'data-network' -or $networkLines['ielts-platform-mysql-1'] -match 'edge-network|backend-network|cache-network|ai-network') {
    throw 'MySQL network membership is invalid'
}
if ($networkLines['ielts-platform-business-api-1'] -notmatch 'backend-network' -or $networkLines['ielts-platform-business-api-1'] -notmatch 'data-network' -or $networkLines['ielts-platform-business-api-1'] -notmatch 'cache-network') {
    throw 'Business API network membership is invalid'
}

$published = & docker compose ps --format json | ForEach-Object { ($_ | ConvertFrom-Json).Publishers } | Where-Object { $_.PublishedPort -gt 0 }
if (@($published).Count -ne 1 -or $published.Service -ne 'web' -or $published.PublishedPort -ne 5173) {
    throw 'Only the Web service may publish a host port'
}

Write-Output 'COMPOSE_SERVICES_HEALTHY=PASS'
Write-Output 'WEB_HOME=PASS'
Write-Output 'WEB_GATEWAY_BUSINESS_CHAIN=PASS'
Write-Output "REQUEST_ID=$requestId"
Write-Output "TRACE_ID=$traceId"
Write-Output 'AI_SERVICE_HEALTH=PASS'
Write-Output 'WEB_NETWORK_ISOLATION=PASS'
Write-Output 'AI_MYSQL_ISOLATION=PASS'
Write-Output 'ONLY_WEB_PORT_PUBLISHED=PASS'
.Service -eq 'web' -and [CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
Set-Location $projectRoot

$psOutput = & docker compose ps --format json
if ($LASTEXITCODE -ne 0) {
    throw "docker compose ps failed with exit code $LASTEXITCODE"
}
$services = @($psOutput | ForEach-Object { $_ | ConvertFrom-Json })
foreach ($required in @('web', 'api-gateway', 'business-api', 'ai-service', 'mysql', 'redis')) {
    $service = $services | Where-Object { $_.Service -eq $required } | Select-Object -First 1
    if (-not $service) {
        throw "Required Compose service is missing: $required"
    }
    if ($service.State -ne 'running' -or $service.Health -ne 'healthy') {
        throw "Compose service is not healthy: $required state=$($service.State) health=$($service.Health)"
    }
}

$requestId = 'compose-cross-service-001'
$traceId = '44444444444444444444444444444444'
$health = Invoke-WebRequest -Uri 'http://localhost:5173/api/v1/health' `
    -Headers @{ 'X-Request-Id' = $requestId; 'X-Trace-Id' = $traceId } `
    -UseBasicParsing -TimeoutSec 10
if ($health.StatusCode -ne 200) {
    throw "Web to Gateway to Business API returned HTTP $($health.StatusCode)"
}
if ($health.Headers['X-Request-Id'] -ne $requestId -or $health.Headers['X-Trace-Id'] -ne $traceId) {
    throw 'Request or trace ID mismatch across the Compose HTTP chain'
}

$homeResponse = Invoke-WebRequest -Uri 'http://localhost:5173/' -UseBasicParsing -TimeoutSec 10
if ($homeResponse.StatusCode -ne 200) {
    throw "Web homepage returned HTTP $($homeResponse.StatusCode)"
}

& docker exec ielts-platform-ai-service-1 python -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8000/health/liveness', timeout=3)" *> $null
if ($LASTEXITCODE -ne 0) {
    throw 'AI Service liveness check failed'
}

$webToMysql = & docker exec ielts-platform-web-1 sh -c 'if nc -z -w 2 mysql 3306 2>/dev/null; then echo ALLOWED; else echo BLOCKED; fi'
$webToRedis = & docker exec ielts-platform-web-1 sh -c 'if nc -z -w 2 redis 6379 2>/dev/null; then echo ALLOWED; else echo BLOCKED; fi'
$webToAi = & docker exec ielts-platform-web-1 sh -c 'if nc -z -w 2 ai-service 8000 2>/dev/null; then echo ALLOWED; else echo BLOCKED; fi'
if ($webToMysql -ne 'BLOCKED' -or $webToRedis -ne 'BLOCKED' -or $webToAi -ne 'BLOCKED') {
    throw "Web network isolation failed: mysql=$webToMysql redis=$webToRedis ai=$webToAi"
}

$aiProbeScript = @"
import socket
import sys
rc = 1
try:
    connection = socket.create_connection(('mysql', 3306), 2)
    connection.close()
    rc = 0
except OSError:
    pass
print('ALLOWED' if rc == 0 else 'BLOCKED')
sys.exit(9 if rc == 0 else 0)
"@
$aiEgress = & docker exec ielts-platform-ai-service-1 python -c $aiProbeScript
if ($aiEgress -ne 'BLOCKED') {
    throw 'AI Service can reach the core MySQL network'
}

$networkLines = @{}
foreach ($container in @(
    'ielts-platform-web-1',
    'ielts-platform-api-gateway-1',
    'ielts-platform-business-api-1',
    'ielts-platform-mysql-1',
    'ielts-platform-ai-service-1',
    'ielts-platform-redis-1'
)) {
    $networkLines[$container] = & docker inspect -f '{{range $k,$v := .NetworkSettings.Networks}}{{$k}} {{end}}' $container
}
if ($networkLines['ielts-platform-mysql-1'] -notmatch 'data-network' -or $networkLines['ielts-platform-mysql-1'] -match 'edge-network|backend-network|cache-network|ai-network') {
    throw 'MySQL network membership is invalid'
}
if ($networkLines['ielts-platform-business-api-1'] -notmatch 'backend-network' -or $networkLines['ielts-platform-business-api-1'] -notmatch 'data-network' -or $networkLines['ielts-platform-business-api-1'] -notmatch 'cache-network') {
    throw 'Business API network membership is invalid'
}

$published = & docker compose ps --format json | ForEach-Object { ($_ | ConvertFrom-Json).Publishers } | Where-Object { $_.PublishedPort -gt 0 }
if (@($published).Count -ne 1 -or $published.Service -ne 'web' -or $published.PublishedPort -ne 5173) {
    throw 'Only the Web service may publish a host port'
}

Write-Output 'COMPOSE_SERVICES_HEALTHY=PASS'
Write-Output 'WEB_HOME=PASS'
Write-Output 'WEB_GATEWAY_BUSINESS_CHAIN=PASS'
Write-Output "REQUEST_ID=$requestId"
Write-Output "TRACE_ID=$traceId"
Write-Output 'AI_SERVICE_HEALTH=PASS'
Write-Output 'WEB_NETWORK_ISOLATION=PASS'
Write-Output 'AI_MYSQL_ISOLATION=PASS'
Write-Output 'ONLY_WEB_PORT_PUBLISHED=PASS'
.PublishedPort -ne 5173 })
if (-not $published -or $nonWebPublished.Count -gt 0 -or $invalidWebPorts.Count -gt 0) {
    throw 'Only the Web service may publish host port 5173'
}
Write-Output 'COMPOSE_SERVICES_HEALTHY=PASS'
Write-Output 'WEB_HOME=PASS'
Write-Output 'WEB_GATEWAY_BUSINESS_CHAIN=PASS'
Write-Output "REQUEST_ID=$requestId"
Write-Output "TRACE_ID=$traceId"
Write-Output 'AI_SERVICE_HEALTH=PASS'
Write-Output 'WEB_NETWORK_ISOLATION=PASS'
Write-Output 'AI_MYSQL_ISOLATION=PASS'
Write-Output 'ONLY_WEB_PORT_PUBLISHED=PASS'
