[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)][string]$BackupFile,
    [string]$TargetDatabase = 'ielts_platform_restore_test'
)

$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
Set-Location $projectRoot

if ($TargetDatabase -notmatch '^[A-Za-z0-9_]+$') {
    throw 'Target database name contains unsupported characters'
}
if ($TargetDatabase -eq 'ielts_platform') {
    throw 'Refusing to restore over the primary development database'
}

$backupPath = (Resolve-Path -LiteralPath $BackupFile).Path
if ((Get-Item -LiteralPath $backupPath).Length -eq 0) {
    throw 'Backup file is empty'
}

$hashPath = "$backupPath.sha256"
if (Test-Path -LiteralPath $hashPath) {
    $expected = (Get-Content -LiteralPath $hashPath -Raw).Split(' ')[0].Trim()
    $actual = (Get-FileHash -LiteralPath $backupPath -Algorithm SHA256).Hash
    if ($expected -ne $actual) {
        throw 'Backup checksum verification failed'
    }
}

$createSql = "CREATE DATABASE IF NOT EXISTS $TargetDatabase CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci"
& docker compose exec -T mysql sh -c "export MYSQL_PWD=`$(cat /run/secrets/mysql_root_password); exec mysql --protocol=tcp --host=127.0.0.1 --user=root --execute='$createSql'"
if ($LASTEXITCODE -ne 0) {
    throw "Target database creation failed with exit code $LASTEXITCODE"
}

$restoreStream = [System.IO.File]::OpenRead($backupPath)
$arguments = 'compose exec -T mysql sh -c "export MYSQL_PWD=$(cat /run/secrets/mysql_root_password); exec mysql --protocol=tcp --host=127.0.0.1 --user=root --default-character-set=utf8mb4 ' + $TargetDatabase + '"'
$process = New-Object System.Diagnostics.Process
$process.StartInfo = New-Object System.Diagnostics.ProcessStartInfo
$process.StartInfo.FileName = 'docker'
$process.StartInfo.Arguments = $arguments
$process.StartInfo.UseShellExecute = $false
$process.StartInfo.RedirectStandardInput = $true
$process.StartInfo.RedirectStandardOutput = $true
$process.StartInfo.RedirectStandardError = $true
$process.StartInfo.CreateNoWindow = $true

try {
    if (-not $process.Start()) {
        throw 'Unable to start mysql restore process'
    }

    $stderrTask = $process.StandardError.ReadToEndAsync()
    $stdoutTask = $process.StandardOutput.ReadToEndAsync()
    $restoreStream.CopyTo($process.StandardInput.BaseStream)
    $process.StandardInput.BaseStream.Flush()
    $process.StandardInput.Close()
    $process.WaitForExit()
    $stderr = $stderrTask.GetAwaiter().GetResult()
    $null = $stdoutTask.GetAwaiter().GetResult()
    if ($process.ExitCode -ne 0) {
        throw "mysql restore failed with exit code $($process.ExitCode): $stderr"
    }
}
finally {
    $restoreStream.Dispose()
    $process.Dispose()
}

Write-Output "Restore completed into isolated database: $TargetDatabase"