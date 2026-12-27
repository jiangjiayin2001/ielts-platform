[CmdletBinding()]
param()

. (Join-Path $PSScriptRoot 'common.ps1')
$kind = Get-KindExecutable
Set-KindContext

$images = @(
    'ielts-web:m0-77',
    'ielts-api-gateway:m0-9',
    'ielts-business-api:m0-57',
    'ielts-ai-service:m0-11'
)

# MySQL and Redis use fully-qualified official image digests and are pulled by the
# Kind node when the StatefulSets are created. Loading Docker Desktop's digest-only
# data images through kind 0.33 can fail because the local image store omits a
# referenced manifest content blob.
foreach ($image in $images) {
    & docker image inspect $image *> $null
    Assert-CommandSucceeded "Checking local image $image"
    & $kind load docker-image --name $ClusterName $image
    Assert-CommandSucceeded "Loading image $image into Kind"
}