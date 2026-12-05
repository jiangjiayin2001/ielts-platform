[CmdletBinding()]
param()

. (Join-Path $PSScriptRoot 'common.ps1')
$helm = Get-HelmExecutable
Set-KindContext

& kubectl -n $Namespace get pods -o wide
Assert-CommandSucceeded 'Listing Kubernetes pods'

$homeResponse = Invoke-WebRequest -Uri 'http://127.0.0.1:15173/' -UseBasicParsing -TimeoutSec 15
if ($homeResponse.StatusCode -ne 200) {
    throw "Web homepage returned HTTP $($homeResponse.StatusCode)"
}

$requestId = 'kind-request-001'
$traceId = '33333333333333333333333333333333'
$health = Invoke-WebRequest -Uri 'http://127.0.0.1:15173/api/v1/health' `
    -Headers @{ 'X-Request-Id' = $requestId; 'X-Trace-Id' = $traceId } `
    -UseBasicParsing -TimeoutSec 15
if ($health.StatusCode -ne 200) {
    throw "Web API chain returned HTTP $($health.StatusCode)"
}
if ($health.Headers['X-Request-Id'] -ne $requestId -or $health.Headers['X-Trace-Id'] -ne $traceId) {
    throw 'Request or trace ID was not preserved through the Kubernetes chain'
}

& kubectl -n $Namespace exec deploy/ielts-platform-web -- wget -qO- http://api-gateway:8080/actuator/health/readiness *> $null
Assert-CommandSucceeded 'Web to Gateway Kubernetes DNS check'
& kubectl -n $Namespace exec deploy/ielts-platform-api-gateway -- wget -qO- http://business-api:8081/actuator/health/readiness *> $null
Assert-CommandSucceeded 'Gateway to Business API Kubernetes DNS check'
& kubectl -n $Namespace exec deploy/ielts-platform-business-api -c business-api -- wget -qO- http://127.0.0.1:8081/actuator/health/readiness *> $null
Assert-CommandSucceeded 'Business API database readiness check'
& kubectl -n $Namespace exec deploy/ielts-platform-ai-service -- python -c "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8000/health/readiness', timeout=3)" *> $null
Assert-CommandSucceeded 'AI Service readiness check'

$gatewayMetrics = & kubectl -n $Namespace exec deploy/ielts-platform-api-gateway -- wget -qO- http://127.0.0.1:8080/actuator/prometheus
if (($gatewayMetrics -join "`n") -notmatch 'jvm_memory_used_bytes' -or ($gatewayMetrics -join "`n") -notmatch 'http_server_requests_seconds') {
    throw 'Gateway Prometheus metrics are incomplete'
}
$businessMetrics = & kubectl -n $Namespace exec deploy/ielts-platform-business-api -c business-api -- wget -qO- http://127.0.0.1:8081/actuator/prometheus
if (($businessMetrics -join "`n") -notmatch 'hikaricp_connections' -or ($businessMetrics -join "`n") -notmatch 'ielts_database_ready' -or ($businessMetrics -join "`n") -notmatch 'ielts_redis_available') {
    throw 'Business API Prometheus metrics are incomplete'
}

$mysqlCheck = & kubectl -n $Namespace exec ielts-platform-mysql-0 -- sh -lc 'export MYSQL_PWD="$(cat /run/secrets/mysql_root_password)"; mysql --protocol=tcp --host=127.0.0.1 --user=root --batch --skip-column-names --execute="SELECT version, success FROM ielts_platform.flyway_schema_history ORDER BY installed_rank;"'
Assert-CommandSucceeded 'Reading Flyway history from the Kind MySQL pod'
if (($mysqlCheck -join "`n") -notmatch '1\s+1') {
    throw 'Flyway history is missing in the Kind MySQL pod'
}

Write-Output 'HTTP_HOME=200'
Write-Output 'HTTP_API_CHAIN=200'
Write-Output "REQUEST_ID=$requestId"
Write-Output "TRACE_ID=$traceId"
Write-Output 'KUBERNETES_DNS=PASS'
Write-Output 'AI_SERVICE=PASS'
Write-Output 'METRICS=PASS'
Write-Output 'FLYWAY_HISTORY=PASS'
& $helm list -n $Namespace
& kubectl -n $Namespace get pvc