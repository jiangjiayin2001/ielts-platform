[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$testDatabase = 'm0_4_5_flyway_integration'
$tempRoot = Join-Path ([System.IO.Path]::GetTempPath()) ("ielts-flyway-" + [guid]::NewGuid().ToString('N'))
$tempPath = $null

function Invoke-DockerCompose {
    param([Parameter(ValueFromRemainingArguments = $true)][string[]]$Arguments)
    & docker compose @Arguments
    return $LASTEXITCODE
}

function Invoke-RootSql {
    param([string]$Sql)
    & docker compose exec -T -e "TEST_SQL=$Sql" mysql sh -lc 'export MYSQL_PWD="$(cat /run/secrets/mysql_root_password)"; mysql --protocol=tcp --host=127.0.0.1 --user=root --batch --skip-column-names --execute="$TEST_SQL"; status=$?; unset MYSQL_PWD; exit $status'
    if ($LASTEXITCODE -ne 0) {
        throw "MySQL root test command failed with exit code $LASTEXITCODE"
    }
}

function Invoke-Migration {
    param(
        [string]$Profile,
        [string]$Location
    )
    & docker compose run --rm --no-deps `
        -e "SPRING_PROFILES_ACTIVE=$Profile" `
        -e "SPRING_DATASOURCE_URL=jdbc:mysql://mysql:3306/$testDatabase" `
        -e "SPRING_FLYWAY_LOCATIONS=filesystem:/flyway-test" `
        -v "${Location}:/flyway-test:ro" `
        db-migrate 2>&1 | ForEach-Object { Write-Host $_ }
    return $LASTEXITCODE
}

try {
    $resolvedTempRoot = [System.IO.Path]::GetFullPath([System.IO.Path]::GetTempPath())
    $resolvedTempPath = [System.IO.Path]::GetFullPath($tempRoot)
    if (-not $resolvedTempPath.StartsWith($resolvedTempRoot, [System.StringComparison]::OrdinalIgnoreCase)) {
        throw 'Temporary migration directory escaped the system temporary directory'
    }

    New-Item -ItemType Directory -Path $resolvedTempPath | Out-Null
    $tempPath = $resolvedTempPath
    $utf8 = New-Object System.Text.UTF8Encoding($false)

    [System.IO.File]::WriteAllText((Join-Path $tempPath 'V1__integration_baseline.sql'), "SELECT 1;`n", $utf8)
    [System.IO.File]::WriteAllText((Join-Path $tempPath 'V2__integration_failure.sql'), "SELECT * FROM m0_4_5_missing_table;`n", $utf8)

    Invoke-RootSql "DROP DATABASE IF EXISTS ``$testDatabase``; CREATE DATABASE ``$testDatabase`` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci; GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, DROP, INDEX, REFERENCES ON ``$testDatabase``.* TO 'ielts_migrator'@'%';"

    $failureExit = Invoke-Migration -Profile 'migrate' -Location $tempPath
    if ($failureExit -eq 0) {
        throw 'Expected the invalid migration to fail, but the migration command exited with 0'
    }

    $failureState = (& docker compose exec -T -e "TEST_SQL=SELECT version, success FROM ``$testDatabase``.flyway_schema_history ORDER BY installed_rank;" mysql sh -lc 'export MYSQL_PWD="$(cat /run/secrets/mysql_root_password)"; mysql --protocol=tcp --host=127.0.0.1 --user=root --batch --skip-column-names --execute="$TEST_SQL"; status=$?; unset MYSQL_PWD; exit $status') -join "`n"
    if ($LASTEXITCODE -ne 0 -or $failureState -notmatch '2\s+0') {
        throw "Failed migration history was not recorded as expected: $failureState"
    }

    $repairExit = Invoke-Migration -Profile 'migrate-repair' -Location $tempPath
    if ($repairExit -ne 0) {
        throw "Flyway repair failed with exit code $repairExit"
    }

    [System.IO.File]::WriteAllText((Join-Path $tempPath 'V2__integration_failure.sql'), "CREATE TABLE m0_4_5_fixed_migration (id INT PRIMARY KEY);`n", $utf8)

    $recoveryExit = Invoke-Migration -Profile 'migrate' -Location $tempPath
    if ($recoveryExit -ne 0) {
        throw "Migration recovery failed with exit code $recoveryExit"
    }

    $successState = (& docker compose exec -T -e "TEST_SQL=SELECT version, success FROM ``$testDatabase``.flyway_schema_history ORDER BY installed_rank; SHOW TABLES FROM ``$testDatabase`` LIKE 'm0_4_5_fixed_migration';" mysql sh -lc 'export MYSQL_PWD="$(cat /run/secrets/mysql_root_password)"; mysql --protocol=tcp --host=127.0.0.1 --user=root --batch --skip-column-names --execute="$TEST_SQL"; status=$?; unset MYSQL_PWD; exit $status') -join "`n"
    if ($LASTEXITCODE -ne 0 -or $successState -notmatch '1\s+1' -or $successState -notmatch '2\s+1' -or $successState -notmatch 'm0_4_5_fixed_migration') {
        throw "Migration recovery state was not correct: $successState"
    }

    Write-Output 'PASS: Flyway failure, repair, recovery, and history verification completed.'
    Write-Output 'Expected failure exit code was non-zero; recovery and final verification exit code was 0.'
}
finally {
    try {
        Invoke-RootSql "REVOKE ALL PRIVILEGES ON ``$testDatabase``.* FROM 'ielts_migrator'@'%'; DROP DATABASE IF EXISTS ``$testDatabase``;" 2>$null
    }
    catch {
        Write-Warning 'Database cleanup reported an error; inspect the isolated test database manually.'
    }

    if ($tempPath) {
        $resolvedTemp = [System.IO.Path]::GetFullPath($tempPath)
        $resolvedTempRoot = [System.IO.Path]::GetFullPath([System.IO.Path]::GetTempPath())
        if ($resolvedTemp.StartsWith($resolvedTempRoot, [System.StringComparison]::OrdinalIgnoreCase) -and (Test-Path -LiteralPath $resolvedTemp)) {
            Remove-Item -LiteralPath $resolvedTemp -Recurse -Force
        }
    }
}