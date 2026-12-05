[CmdletBinding()]
param()

. (Join-Path $PSScriptRoot 'common.ps1')
$helm = Get-HelmExecutable
Set-KindContext

$history = & $helm history $ReleaseName -n $Namespace -o json | ConvertFrom-Json
Assert-CommandSucceeded 'Reading Helm release history'
$currentRevision = ($history | Where-Object { $_.status -eq 'deployed' } | Select-Object -Last 1).revision
if (-not $currentRevision) {
    throw 'Unable to determine the current Helm revision'
}

& $helm upgrade $ReleaseName (Join-Path $ProjectRoot 'infra/helm/ielts-platform') `
    --namespace $Namespace --set web.replicaCount=2 --wait --timeout 10m
Assert-CommandSucceeded 'Running the safe Helm upgrade test'
& kubectl -n $Namespace rollout status deployment/ielts-platform-web --timeout=180s
Assert-CommandSucceeded 'Waiting for upgraded Web rollout'
$replicas = & kubectl -n $Namespace get deployment ielts-platform-web -o jsonpath='{.spec.replicas}'
if ($replicas -ne '2') {
    throw "Expected 2 Web replicas after upgrade, got $replicas"
}

& $helm rollback $ReleaseName $currentRevision -n $Namespace --wait --timeout 10m
Assert-CommandSucceeded 'Running the Helm rollback test'
& kubectl -n $Namespace rollout status deployment/ielts-platform-web --timeout=180s
Assert-CommandSucceeded 'Waiting for rolled back Web rollout'
$replicas = & kubectl -n $Namespace get deployment ielts-platform-web -o jsonpath='{.spec.replicas}'
if ($replicas -ne '1') {
    throw "Expected 1 Web replica after rollback, got $replicas"
}

Write-Output "HELM_UPGRADE_REVISION_BASE=$currentRevision"
Write-Output 'HELM_UPGRADE=PASS'
Write-Output 'HELM_ROLLBACK=PASS'