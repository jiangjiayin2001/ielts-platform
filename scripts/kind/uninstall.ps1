[CmdletBinding()]
param()

. (Join-Path $PSScriptRoot 'common.ps1')
$helm = Get-HelmExecutable
Set-KindContext

& $helm uninstall $ReleaseName -n $Namespace --wait --timeout 5m
Assert-CommandSucceeded 'Uninstalling the Helm release'

$remainingPods = $null
for ($attempt = 0; $attempt -lt 30; $attempt++) {
    $remainingPods = & kubectl -n $Namespace get pods --no-headers 2>$null
    if (-not $remainingPods) {
        break
    }
    Start-Sleep -Seconds 2
}
if ($remainingPods) {
    throw 'Pods remain after Helm uninstall'
}

Write-Output 'HELM_UNINSTALL=PASS'
Write-Output 'PersistentVolumeClaims are intentionally retained for data safety.'
& kubectl -n $Namespace get pvc