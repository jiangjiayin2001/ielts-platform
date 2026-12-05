[CmdletBinding()]
param()

. (Join-Path $PSScriptRoot 'common.ps1')
$kind = Get-KindExecutable
$clusters = & $kind get clusters 2>$null
Assert-CommandSucceeded 'Listing Kind clusters'

if ($clusters -contains $ClusterName) {
    Write-Output "Kind cluster already exists: $ClusterName"
}
else {
    & $kind create cluster --name $ClusterName --config (Join-Path $ProjectRoot 'infra/kind/kind-config.yaml') --wait 180s
    Assert-CommandSucceeded 'Creating the Kind cluster'
}

Set-KindContext
& kubectl cluster-info
Assert-CommandSucceeded 'Reading Kind cluster information'
& kubectl get nodes -o wide
Assert-CommandSucceeded 'Reading Kind cluster nodes'