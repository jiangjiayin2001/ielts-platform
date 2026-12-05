[CmdletBinding()]
param()

. (Join-Path $PSScriptRoot 'common.ps1')
$kind = Get-KindExecutable
$response = Read-Host "Type DELETE-$ClusterName to delete only this project Kind cluster"
if ($response -ne "DELETE-$ClusterName") {
    throw 'Kind cluster deletion cancelled'
}
& $kind delete cluster --name $ClusterName
Assert-CommandSucceeded 'Deleting the project Kind cluster'