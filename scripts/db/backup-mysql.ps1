[CmdletBinding()]
param(
    [string]$Database = 'ielts_platform',
    [string]$OutputDirectory = 'backups/mysql'
)

$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
Set-Location $projectRoot

if ($Database -notmatch '^[A-Za-z0-9_]+$') {
    throw 'Database name contains unsupported characters'
}

$outputRoot = [System.IO.Path]::GetFullPath((Join-Path $projectRoot $OutputDirectory))
$projectRootFull = [System.IO.Path]::GetFullPath($projectRoot)
if (-not $outputRoot.StartsWith($projectRootFull, [System.StringComparison]::OrdinalIgnoreCase)) {
    throw 'Backup output directory must remain inside the project workspace'
}
New-Item -ItemType Directory -Path $outputRoot -Force | Out-Null

$timestamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$backupPath = Join-Path $outputRoot ("$Database-$timestamp.sql")
$backupStream = [System.IO.File]::Open($backupPath, [System.IO.FileMode]::CreateNew, [System.IO.FileAccess]::Write, [System.IO.FileShare]::None)

$scriptBody = 'export MYSQL_PWD=$(cat /run/secrets/mysql_root_password); exec mysqldump --protocol=tcp --host=127.0.0.1 --user=root --single-transaction --quick --routines --triggers --no-tablespaces --set-gtid-purged=OFF --default-character-set=utf8mb4 ' + $Database
$dockerArgs = @('compose', 'exec', '-T', 'mysql', 'sh', '-c', $scriptBody)
$stderrPath = Join-Path $outputRoot ("$Database-$timestamp.stderr.tmp")
$utf8 = New-Object System.Text.UTF8Encoding($false)

$backupStream.Dispose()

try {
    $lines = & docker @dockerArgs 2> $stderrPath
    $exitCode = $LASTEXITCODE
    $stderr = if (Test-Path -LiteralPath $stderrPath) { Get-Content -LiteralPath $stderrPath -Raw } else { '' }
    if ($exitCode -ne 0) {
        throw "mysqldump failed with exit code $exitCode : $stderr"
    }
    [System.IO.File]::WriteAllText($backupPath, (($lines -join "`n") + "`n"), $utf8)
}
catch {
    if (Test-Path -LiteralPath $backupPath) {
        [System.IO.File]::Delete($backupPath)
    }
    throw
}
finally {
    if (Test-Path -LiteralPath $stderrPath) {
        [System.IO.File]::Delete($stderrPath)
    }
}

$hash = Get-FileHash -LiteralPath $backupPath -Algorithm SHA256
$hashPath = "$backupPath.sha256"
[System.IO.File]::WriteAllText($hashPath, "$($hash.Hash)  $([System.IO.Path]::GetFileName($backupPath))`n", $utf8)

Write-Output "Backup created: $backupPath"
Write-Output "SHA256: $($hash.Hash)"