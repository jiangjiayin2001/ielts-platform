[CmdletBinding()]
param(
    [string]$SecretDirectory
)

Set-StrictMode -Version 2.0
$ErrorActionPreference = 'Stop'

function Get-ValidatedSecretValue {
    param(
        [Parameter(Mandatory = $true)][string]$Name,
        [Parameter(Mandatory = $true)][byte[]]$Bytes
    )

    if ($null -eq $Bytes -or $Bytes.Length -eq 0) {
        throw "Empty secret file: $Name"
    }

    if ([Array]::IndexOf($Bytes, [byte]13) -ge 0) {
        throw "CR character found in secret file: $Name"
    }

    $trailingLfCount = 0
    for ($i = $Bytes.Length - 1; $i -ge 0 -and $Bytes[$i] -eq 10; $i--) {
        $trailingLfCount++
    }

    if ($trailingLfCount -gt 1) {
        throw "Multiple trailing LF characters found in secret file: $Name"
    }

    $contentLength = $Bytes.Length - $trailingLfCount
    if ($contentLength -eq 0) {
        throw "Empty secret content: $Name"
    }

    $contentBytes = New-Object byte[] $contentLength
    [Array]::Copy($Bytes, $contentBytes, $contentLength)
    $text = [System.Text.Encoding]::UTF8.GetString($contentBytes)

    if ($text.Contains([char]10)) {
        throw "Embedded line break found in secret file: $Name"
    }

    if ($text -notmatch '^[A-Za-z0-9_-]{32,128}$') {
        throw "Invalid secret format: $Name"
    }

    return $text
}

try {
    $scriptRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
    if ([string]::IsNullOrWhiteSpace($SecretDirectory)) {
        $SecretDirectory = Join-Path (Split-Path -Parent $scriptRoot) 'secrets'
    }

    $secretDirectoryPath = (Resolve-Path -LiteralPath $SecretDirectory -ErrorAction Stop).Path
    $secretPaths = [ordered]@{
        mysql_root_password = Join-Path $secretDirectoryPath 'mysql_root_password'
        mysql_app_password = Join-Path $secretDirectoryPath 'mysql_app_password'
        mysql_migrator_password = Join-Path $secretDirectoryPath 'mysql_migrator_password'
        redis_password = Join-Path $secretDirectoryPath 'redis_password'
    }

    $validated = @{}
    foreach ($entry in $secretPaths.GetEnumerator()) {
        if (-not (Test-Path -LiteralPath $entry.Value -PathType Leaf)) {
            throw "Missing secret file: $($entry.Key)"
        }

        $bytes = [System.IO.File]::ReadAllBytes($entry.Value)
        $validated[$entry.Key] = Get-ValidatedSecretValue -Name $entry.Key -Bytes $bytes
    }

    if (($validated.Values | Select-Object -Unique).Count -ne $secretPaths.Count) {
        throw "Runtime secret values must be distinct"
    }

    Write-Output "Runtime secret precheck passed."
    exit 0
}
catch {
    [Console]::Error.WriteLine("Runtime secret precheck failed: " + $_.Exception.Message)
    exit 1
}