$ErrorActionPreference = 'Stop'
$script:ProjectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$script:KindVersion = 'v0.33.0'
$script:HelmVersion = 'v4.3.2'
$script:ClusterName = 'ielts-platform-m0'
$script:Namespace = 'ielts-platform'
$script:ReleaseName = 'ielts-platform'

function Get-KindExecutable {
    $path = Join-Path $env:LOCALAPPDATA "ielts-platform-tools\kind-$KindVersion\kind.exe"
    if (-not (Test-Path -LiteralPath $path)) {
        throw "kind $KindVersion is not installed. Run scripts/kind/install-tools.ps1 first."
    }
    return $path
}

function Get-HelmExecutable {
    $path = Join-Path $env:LOCALAPPDATA "ielts-platform-tools\helm-$HelmVersion\windows-amd64\helm.exe"
    if (-not (Test-Path -LiteralPath $path)) {
        throw "Helm $HelmVersion is not installed. Run scripts/kind/install-tools.ps1 first."
    }
    return $path
}

function Assert-CommandSucceeded {
    param([string]$Operation)
    if ($LASTEXITCODE -ne 0) {
        throw "$Operation failed with exit code $LASTEXITCODE"
    }
}

function Set-KindContext {
    & kubectl config use-context "kind-$ClusterName" *> $null
    Assert-CommandSucceeded 'Switching to the project Kind context'
}