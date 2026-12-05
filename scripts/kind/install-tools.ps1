[CmdletBinding()]
param()

. (Join-Path $PSScriptRoot 'common.ps1')
$toolsRoot = Join-Path $env:LOCALAPPDATA 'ielts-platform-tools'
New-Item -ItemType Directory -Path $toolsRoot -Force | Out-Null

$kindDirectory = Join-Path $toolsRoot "kind-$KindVersion"
$kindPath = Join-Path $kindDirectory 'kind.exe'
if (-not (Test-Path -LiteralPath $kindPath)) {
    New-Item -ItemType Directory -Path $kindDirectory -Force | Out-Null
    $kindUrl = "https://github.com/kubernetes-sigs/kind/releases/download/$KindVersion/kind-windows-amd64"
    $checksumUrl = "$kindUrl.sha256sum"
    Invoke-WebRequest -Uri $kindUrl -OutFile $kindPath -UseBasicParsing
    $response = Invoke-WebRequest -Uri $checksumUrl -UseBasicParsing
    $checksumText = if ($response.Content -is [byte[]]) {
        [System.Text.Encoding]::UTF8.GetString($response.Content)
    }
    else {
        [string]$response.Content
    }
    $expected = $checksumText.Trim().Split(' ')[0].ToLowerInvariant()
    $actual = (Get-FileHash -LiteralPath $kindPath -Algorithm SHA256).Hash.ToLowerInvariant()
    if ($expected -ne $actual) {
        throw 'kind checksum verification failed'
    }
}

$helmDirectory = Join-Path $toolsRoot "helm-$HelmVersion"
$helmPath = Join-Path $helmDirectory 'windows-amd64\helm.exe'
if (-not (Test-Path -LiteralPath $helmPath)) {
    New-Item -ItemType Directory -Path $helmDirectory -Force | Out-Null
    $zipPath = Join-Path $helmDirectory 'helm.zip'
    $checksumPath = Join-Path $helmDirectory 'helm.zip.sha256sum'
    $zipUrl = "https://get.helm.sh/helm-$HelmVersion-windows-amd64.zip"
    Invoke-WebRequest -Uri $zipUrl -OutFile $zipPath -UseBasicParsing
    Invoke-WebRequest -Uri "$zipUrl.sha256sum" -OutFile $checksumPath -UseBasicParsing
    $expected = (Get-Content -LiteralPath $checksumPath -Raw).Trim().Split(' ')[0].ToLowerInvariant()
    $actual = (Get-FileHash -LiteralPath $zipPath -Algorithm SHA256).Hash.ToLowerInvariant()
    if ($expected -ne $actual) {
        throw 'Helm checksum verification failed'
    }
    Expand-Archive -LiteralPath $zipPath -DestinationPath $helmDirectory -Force
}

& $kindPath version
& $helmPath version --short
Write-Output "Kind executable: $kindPath"
Write-Output "Helm executable: $helmPath"