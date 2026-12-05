[CmdletBinding()]
param()

. (Join-Path $PSScriptRoot 'common.ps1')
$helm = Get-HelmExecutable
Set-KindContext

& pwsh -NoProfile -File (Join-Path $ProjectRoot 'scripts/check-runtime-secrets.ps1')
Assert-CommandSucceeded 'Runtime Secret precheck'

& kubectl create namespace $Namespace --dry-run=client -o yaml | kubectl apply -f -
Assert-CommandSucceeded 'Creating the Kubernetes namespace'

$mysqlRootSecret = Join-Path $ProjectRoot 'secrets/mysql_root_password'
$mysqlAppSecret = Join-Path $ProjectRoot 'secrets/mysql_app_password'
$mysqlMigratorSecret = Join-Path $ProjectRoot 'secrets/mysql_migrator_password'
$redisSecret = Join-Path $ProjectRoot 'secrets/redis_password'

& kubectl -n $Namespace create secret generic ielts-platform-secrets `
    "--from-file=mysql_root_password=$mysqlRootSecret" `
    "--from-file=mysql_app_password=$mysqlAppSecret" `
    "--from-file=mysql_migrator_password=$mysqlMigratorSecret" `
    "--from-file=redis_password=$redisSecret" `
    --dry-run=client -o yaml | kubectl apply -f -
Assert-CommandSucceeded 'Creating the Kubernetes Secret from local Secret files'

& $helm upgrade --install $ReleaseName (Join-Path $ProjectRoot 'infra/helm/ielts-platform') `
    --namespace $Namespace --create-namespace --wait --timeout 10m
Assert-CommandSucceeded 'Installing or upgrading the Helm release'

& kubectl -n $Namespace wait --for=condition=complete --timeout=180s -l app.kubernetes.io/name=db-migrate job
Assert-CommandSucceeded 'Waiting for database migration Job'

& kubectl -n $Namespace rollout status deployment/ielts-platform-web --timeout=180s
Assert-CommandSucceeded 'Waiting for Web rollout'
& kubectl -n $Namespace rollout status deployment/ielts-platform-api-gateway --timeout=180s
Assert-CommandSucceeded 'Waiting for Gateway rollout'
& kubectl -n $Namespace rollout status deployment/ielts-platform-business-api --timeout=180s
Assert-CommandSucceeded 'Waiting for Business API rollout'
& kubectl -n $Namespace rollout status deployment/ielts-platform-ai-service --timeout=180s
Assert-CommandSucceeded 'Waiting for AI Service rollout'

& kubectl -n $Namespace get pods -o wide
& $helm list -n $Namespace