[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
Set-Location $projectRoot

$sourceDatabase = 'm0_4_7_source_test'
$restoreDatabase = 'm0_4_7_restore_test'
$backupPaths = @()

function Invoke-RootSql {
    param([string]$Sql)
    & docker compose exec -T -e "MYSQL_TEST_SQL=$Sql" mysql sh -lc 'export MYSQL_PWD="$(cat /run/secrets/mysql_root_password)"; mysql --protocol=tcp --host=127.0.0.1 --user=root --batch --skip-column-names --execute="$MYSQL_TEST_SQL"; status=$?; unset MYSQL_PWD; exit $status'
    if ($LASTEXITCODE -ne 0) {
        throw "MySQL test setup command failed with exit code $LASTEXITCODE"
    }
}

try {
    Invoke-RootSql "DROP DATABASE IF EXISTS $sourceDatabase; DROP DATABASE IF EXISTS $restoreDatabase; CREATE DATABASE $sourceDatabase CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci; CREATE TABLE $sourceDatabase.backup_probe (id INT PRIMARY KEY, value_text VARCHAR(100) NOT NULL); INSERT INTO $sourceDatabase.backup_probe VALUES (1, 'alpha'), (2, 'beta'), (3, CONVERT(0xE4B8ADE69687 USING utf8mb4));"

    $backupOutput = & pwsh -NoProfile -File .\scripts\db\backup-mysql.ps1 -Database $sourceDatabase -OutputDirectory "backups/test-$sourceDatabase"
    if ($LASTEXITCODE -ne 0) {
        throw "Backup command failed with exit code $LASTEXITCODE"
    }

    $backupLine = $backupOutput | Where-Object { $_ -like 'Backup created:*' } | Select-Object -First 1
    if (-not $backupLine) {
        throw 'Backup command did not report an output path'
    }
    $backupPath = $backupLine.Substring('Backup created:'.Length).Trim()
    $backupPaths += $backupPath
    if (Test-Path -LiteralPath "$backupPath.sha256") {
        $backupPaths += "$backupPath.sha256"
    }

    & pwsh -NoProfile -File .\scripts\db\restore-mysql.ps1 -BackupFile $backupPath -TargetDatabase $restoreDatabase
    if ($LASTEXITCODE -ne 0) {
        throw "Restore command failed with exit code $LASTEXITCODE"
    }

    $sourceState = & docker compose exec -T -e "MYSQL_TEST_SQL=SELECT COUNT(*), COALESCE(SUM(id),0), COALESCE(HEX(GROUP_CONCAT(value_text ORDER BY id)),'') FROM $sourceDatabase.backup_probe" mysql sh -lc 'export MYSQL_PWD="$(cat /run/secrets/mysql_root_password)"; mysql --protocol=tcp --host=127.0.0.1 --user=root --batch --skip-column-names --execute="$MYSQL_TEST_SQL"; status=$?; unset MYSQL_PWD; exit $status'
    $sourceExit = $LASTEXITCODE
    $restoreState = & docker compose exec -T -e "MYSQL_TEST_SQL=SELECT COUNT(*), COALESCE(SUM(id),0), COALESCE(HEX(GROUP_CONCAT(value_text ORDER BY id)),'') FROM $restoreDatabase.backup_probe" mysql sh -lc 'export MYSQL_PWD="$(cat /run/secrets/mysql_root_password)"; mysql --protocol=tcp --host=127.0.0.1 --user=root --batch --skip-column-names --execute="$MYSQL_TEST_SQL"; status=$?; unset MYSQL_PWD; exit $status'
    $restoreExit = $LASTEXITCODE

    if ($sourceExit -ne 0 -or $restoreExit -ne 0) {
        throw 'Unable to query source or restored test data'
    }
    if (($sourceState -join "`n") -ne ($restoreState -join "`n")) {
        throw "Restored data does not match source data: source=$sourceState restored=$restoreState"
    }
    if (($restoreState -join '') -notmatch '^3\s+6\s+616C7068612C626574612CE4B8ADE69687$') {
        throw "Unexpected restored data summary: $restoreState"
    }

    Write-Output 'PASS: backup checksum, isolated restore, schema/data integrity, and UTF-8 content verification completed.'
}
finally {
    try {
        Invoke-RootSql "DROP DATABASE IF EXISTS $sourceDatabase; DROP DATABASE IF EXISTS $restoreDatabase;" 2>$null
    }
    catch {
        Write-Warning 'Isolated backup/restore test database cleanup reported an error.'
    }

    foreach ($path in $backupPaths) {
        if (Test-Path -LiteralPath $path) {
            [System.IO.File]::Delete((Resolve-Path -LiteralPath $path).Path)
        }
    }
}