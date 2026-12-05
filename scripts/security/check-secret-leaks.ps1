[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
Set-Location $projectRoot

$secretFiles = @(
    'secrets/mysql_root_password',
    'secrets/mysql_app_password',
    'secrets/mysql_migrator_password',
    'secrets/redis_password'
)

$secrets = @()
foreach ($relativePath in $secretFiles) {
    if (-not (Test-Path -LiteralPath $relativePath)) {
        continue
    }

    $text = [System.IO.File]::ReadAllText((Resolve-Path -LiteralPath $relativePath), [System.Text.Encoding]::UTF8)
    if ($text.EndsWith("`n", [System.StringComparison]::Ordinal)) {
        $text = $text.Substring(0, $text.Length - 1)
    }
    if (-not [string]::IsNullOrWhiteSpace($text)) {
        $secrets += $text
    }
}

if ($secrets.Count -eq 0) {
    throw 'No configured Secret values were available for leak detection'
}

$logText = (& docker compose logs --no-color 2>&1 | Out-String)
if ($LASTEXITCODE -ne 0) {
    throw "docker compose logs failed with exit code $LASTEXITCODE"
}

$imageNames = @(& docker compose config --images 2>&1 | Where-Object { $_ -and -not $_.StartsWith('WARN') } | Select-Object -Unique)
if ($LASTEXITCODE -ne 0 -or $imageNames.Count -eq 0) {
    throw "Unable to resolve Compose images for leak detection"
}

$imageText = ''
foreach ($image in $imageNames) {
    $imageText += (& docker image inspect $image 2>&1 | Out-String)
    if ($LASTEXITCODE -ne 0) {
        throw "Unable to inspect Docker image metadata for leak detection"
    }
}
$leaks = @()
foreach ($secret in $secrets) {
    if ($logText.IndexOf($secret, [System.StringComparison]::Ordinal) -ge 0) {
        $leaks += 'container logs'
    }
    if ($imageText.IndexOf($secret, [System.StringComparison]::Ordinal) -ge 0) {
        $leaks += 'Docker image metadata'
    }
}

if ($leaks.Count -gt 0) {
    throw ('Secret value detected in: ' + (($leaks | Select-Object -Unique) -join ', '))
}

Write-Output "PASS: configured Secret values were not found in Compose logs or inspected image metadata."