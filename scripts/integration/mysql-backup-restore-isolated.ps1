# M0-4.7 Isolated MySQL backup/restore drill (safe, standalone).
#
# Purpose:
#   Restore a verified mysqldump backup into a TEMPORARY, fully isolated MySQL
#   instance, verify the restored schema and data with real SQL queries, then
#   clean up ONLY the resources created by this run.
#
# Isolation guarantees (highest priority):
#   - Never touches the project Compose MySQL (container/volume/network/secret).
#   - No host ports published; temporary network is created with --internal.
#   - Dedicated temporary Volume and Network with unique names.
#   - Uses the SAME MySQL image digest as the project.
#   - Per-run random password injected via a read-only bind-mounted secret file;
#     the password is never printed to console or written to the log.
#   - Cleans up only resources whose names this run created (verified before removal).
#
# Compatibility:
#   - Windows PowerShell 5.1 only; no pwsh / PowerShell 7 dependency.

[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [string]$BackupFile,

    [string]$ImageRef = 'mysql:8.4@sha256:dda33f32f0a2dce4cdbf3ffc3ea4db2a99d8f3fa4f22ad41986995f5b9fa46e5',

    [string]$TargetDatabase = 'ielts_platform_restored'
)

$ErrorActionPreference = 'Stop'

$ExpectedImageId = 'sha256:dda33f32f0a2dce4cdbf3ffc3ea4db2a99d8f3fa4f22ad41986995f5b9fa46e5'

$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
Set-Location $projectRoot

$unique = (Get-Date -Format 'yyyyMMddHHmmss') + '-' + ([System.Guid]::NewGuid().ToString('N').Substring(0, 8))
$containerName = "ielts-m047-restore-$unique"
$volumeName    = "ielts-m047-volume-$unique"
$networkName   = "ielts-m047-network-$unique"

# Tracked identities/creation flags for safe cleanup.
$createdContainer = $false
$createdVolume    = $false
$createdNetwork   = $false
$containerId      = $null
$networkId        = $null
$secretDir        = $null

function Write-Step([string]$Message) {
    Write-Output ('')
    Write-Output ('===== ' + $Message + ' =====')
}

function Assert-LastExit([int]$Code, [string]$What) {
    if ($Code -ne 0) {
        throw ("{0} failed with exit code {1}" -f $What, $Code)
    }
}

$success = $false
$failureMessage = ''

try {
    # --- 0. Strict target database name validation (must run before any Docker action) ---
    Write-Step 'Precheck: target database name validation'
    if ($TargetDatabase -notmatch '^[A-Za-z0-9_]+$') {
        throw 'Target database name contains unsupported characters (allowed: A-Z a-z 0-9 _)'
    }
    Write-Output ('[ok] target database name valid: ' + $TargetDatabase)

    Write-Step 'Resource identifiers (this run only)'
    Write-Output ('container = ' + $containerName)
    Write-Output ('volume    = ' + $volumeName)
    Write-Output ('network   = ' + $networkName)
    Write-Output ('target db = ' + $TargetDatabase)

    # --- 1. Docker up ---
    Write-Step 'Precheck: Docker availability'
    & docker info --format '{{.ServerVersion}}' | Out-Null
    Assert-LastExit $LASTEXITCODE 'docker info'
    Write-Output '[exit=0] docker info'

    # --- 2. Backup file + checksum ---
    Write-Step 'Precheck: backup file and SHA256'
    $backupPath = (Resolve-Path -LiteralPath $BackupFile).Path
    if ((Get-Item -LiteralPath $backupPath).Length -eq 0) {
        throw 'Backup file is empty'
    }
    Write-Output ('backup = ' + $backupPath + ' (' + (Get-Item -LiteralPath $backupPath).Length + ' bytes)')

    $hashPath = "$backupPath.sha256"
    if (-not (Test-Path -LiteralPath $hashPath)) {
        throw 'Backup sidecar .sha256 missing'
    }
    $expectedHash = (Get-Content -LiteralPath $hashPath -Raw).Split(' ')[0].Trim()
    $actualHash = (Get-FileHash -LiteralPath $backupPath -Algorithm SHA256).Hash
    if ($expectedHash -ne $actualHash) {
        throw 'Backup SHA256 mismatch'
    }
    Write-Output ('sha256 expected = ' + $expectedHash)
    Write-Output ('sha256 actual   = ' + $actualHash)
    Write-Output '[exit=0] backup checksum verified'

    # --- 3. Backup content guard: no cross-database statements ---
    Write-Step 'Precheck: backup content scan'
    $dangerous = Select-String -LiteralPath $backupPath -Pattern 'DROP DATABASE|CREATE DATABASE|^\s*USE\s' -CaseSensitive:$false
    if ($dangerous) {
        throw 'Backup contains DROP DATABASE / CREATE DATABASE / USE statements; refusing to restore'
    }
    Write-Output '[ok] no DROP DATABASE / CREATE DATABASE / USE statements in backup'

    # --- 4. Image digest guard ---
    Write-Step 'Precheck: MySQL image digest'
    $imageId = (& docker image inspect $ImageRef --format '{{.Id}}' | Out-String).Trim()
    if ($imageId -ne $ExpectedImageId) {
        throw ("Image digest mismatch: expected {0}, got {1}" -f $ExpectedImageId, $imageId)
    }
    Write-Output ('image = ' + $ImageRef)
    Write-Output ('imageId = ' + $imageId)
    Write-Output '[exit=0] image digest matches project'

    # --- 5. Name uniqueness ---
    Write-Step 'Precheck: temporary resource name availability'
    $c = (& docker ps -a --filter "name=$containerName" --format '{{.Names}}' | Out-String).Trim()
    $v = (& docker volume ls --filter "name=$volumeName" --format '{{.Name}}' | Out-String).Trim()
    $n = (& docker network ls --filter "name=$networkName" --format '{{.Name}}' | Out-String).Trim()
    if ($c -or $v -or $n) {
        throw 'A temporary resource name is already in use'
    }
    Write-Output '[exit=0] container/volume/network names are free'

    # --- 6. Random password injected via read-only secret file ---
    Write-Step 'Create temporary secret directory (password not logged)'
    $secretDir = Join-Path ([System.IO.Path]::GetTempPath()) ("ielts-m047-secret-" + $unique)
    New-Item -ItemType Directory -Path $secretDir -Force | Out-Null
    $secretFile = Join-Path $secretDir 'mysql_root_password'
    $password = ([System.Guid]::NewGuid().ToString('N') + [System.Guid]::NewGuid().ToString('N'))
    [System.IO.File]::WriteAllText($secretFile, $password, (New-Object System.Text.UTF8Encoding($false)))
    Write-Output '[ok] temporary secret file created (content withheld)'

    # --- 7. Create isolated network ---
    Write-Step 'Create isolated internal network'
    & docker network create --driver bridge --internal $networkName | Out-Null
    Assert-LastExit $LASTEXITCODE 'docker network create'
    $networkId = (& docker network inspect $networkName --format '{{.Id}}' | Out-String).Trim()
    $createdNetwork = $true
    Write-Output ('[exit=0] network created: ' + $networkName + ' (id=' + $networkId + ')')

    # --- 8. Create isolated volume ---
    Write-Step 'Create isolated volume'
    & docker volume create $volumeName | Out-Null
    Assert-LastExit $LASTEXITCODE 'docker volume create'
    $createdVolume = $true
    Write-Output ('[exit=0] volume created: ' + $volumeName)

    # --- 9. Run temporary MySQL container ---
    Write-Step 'Run temporary MySQL container (no published ports)'
    $runArgs = @(
        'run', '-d',
        '--name', $containerName,
        '--network', $networkName,
        '--mount', "type=volume,source=$volumeName,target=/var/lib/mysql",
        '--mount', "type=bind,source=$secretDir,target=/run/secrets,readonly",
        '-e', 'MYSQL_ROOT_PASSWORD_FILE=/run/secrets/mysql_root_password',
        '-e', 'MYSQL_ROOT_HOST=127.0.0.1',
        '-e', 'TZ=UTC',
        '--health-cmd', "MYSQL_PWD=`$(cat /run/secrets/mysql_root_password) mysqladmin --protocol=tcp --host=127.0.0.1 --user=root --silent ping",
        '--health-interval', '5s',
        '--health-timeout', '3s',
        '--health-retries', '30',
        '--health-start-period', '20s',
        $ImageRef
    )
    & docker @runArgs | Out-Null
    Assert-LastExit $LASTEXITCODE 'docker run'
    $containerId = (& docker inspect $containerName --format '{{.Id}}' | Out-String).Trim()
    $createdContainer = $true
    Write-Output ('[exit=0] container started: ' + $containerName)
    Write-Output ('containerId = ' + $containerId)

    # --- 10. Isolation verification evidence ---
    Write-Step 'Isolation verification'
    $cImageId = (& docker inspect $containerName --format '{{.Image}}' | Out-String).Trim()
    if ($cImageId -ne $ExpectedImageId) {
        throw 'Temporary container image digest mismatch'
    }
    Write-Output ('[ok] image digest = ' + $cImageId)

    $mountsJson = (& docker inspect $containerName --format '{{json .Mounts}}' | Out-String)
    if ($mountsJson -notmatch [regex]::Escape($volumeName)) {
        throw 'Temporary volume not mounted'
    }
    if ($mountsJson -match 'ielts-platform_mysql-data') {
        throw 'Existing project MySQL volume was mounted - isolation violated'
    }
    Write-Output '[ok] mounts use only this run volume (no existing mysql-data volume)'
    Write-Output ('mounts = ' + $mountsJson)

    $netsJson = (& docker inspect $containerName --format '{{json .NetworkSettings.Networks}}' | Out-String)
    if ($netsJson -notmatch [regex]::Escape($networkName)) {
        throw 'Temporary network not attached'
    }
    if ($netsJson -match 'ielts-platform_') {
        throw 'Temporary container joined an existing project network - isolation violated'
    }
    Write-Output '[ok] network is this run only'
    Write-Output ('networks = ' + $netsJson)

    $portsJson = (& docker inspect $containerName --format '{{json .HostConfig.PortBindings}}' | Out-String).Trim()
    if ($portsJson -and $portsJson -ne '{}' -and $portsJson -ne 'null') {
        throw 'Host ports published - isolation violated'
    }
    Write-Output '[ok] no host ports published'
    Write-Output ('portBindings = ' + $portsJson)

    # --- 11. Wait for MySQL readiness ---
    Write-Step 'Wait for MySQL readiness'
    $ready = $false
    for ($i = 0; $i -lt 90; $i++) {
        & docker exec $containerName sh -c "export MYSQL_PWD=`$(cat /run/secrets/mysql_root_password); mysqladmin --protocol=tcp --host=127.0.0.1 --user=root --silent ping" 2>$null
        if ($LASTEXITCODE -eq 0) {
            $ready = $true
            break
        }
        Start-Sleep -Seconds 2
    }
    if (-not $ready) {
        throw 'Temporary MySQL did not become ready within timeout'
    }
    Write-Output '[exit=0] MySQL is ready'

    # --- 12. Create restore target database ---
    Write-Step 'Create restore target database'
    $createSql = "CREATE DATABASE $TargetDatabase CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;"
    & docker exec $containerName sh -c "export MYSQL_PWD=`$(cat /run/secrets/mysql_root_password); mysql --protocol=tcp --host=127.0.0.1 --user=root --batch --skip-column-names --execute='$createSql'"
    Assert-LastExit $LASTEXITCODE 'CREATE DATABASE'
    Write-Output ('[exit=0] created database ' + $TargetDatabase)

    # --- 13. Import backup (streamed via stdin, no password on command line) ---
    Write-Step 'Import backup into temporary instance'
    $importArgs = 'exec -i ' + $containerName + ' sh -c "export MYSQL_PWD=$(cat /run/secrets/mysql_root_password); exec mysql --protocol=tcp --host=127.0.0.1 --user=root --default-character-set=utf8mb4 ' + $TargetDatabase + '"'
    Write-Output ('command = docker ' + $importArgs)

    $process = New-Object System.Diagnostics.Process
    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = 'docker'
    $psi.Arguments = $importArgs
    $psi.UseShellExecute = $false
    $psi.RedirectStandardInput = $true
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true
    $psi.CreateNoWindow = $true
    $process.StartInfo = $psi

    if (-not $process.Start()) {
        throw 'Unable to start restore import process'
    }
    $stderrTask = $process.StandardError.ReadToEndAsync()
    $stdoutTask = $process.StandardOutput.ReadToEndAsync()
    $restoreStream = [System.IO.File]::OpenRead($backupPath)
    $restoreStream.CopyTo($process.StandardInput.BaseStream)
    $process.StandardInput.BaseStream.Flush()
    $process.StandardInput.Close()
    $restoreStream.Dispose()
    $process.WaitForExit()
    $importExit = $process.ExitCode
    $importStderr = $stderrTask.GetAwaiter().GetResult()
    $null = $stdoutTask.GetAwaiter().GetResult()
    $process.Dispose()

    if ($importExit -ne 0) {
        throw ("restore import failed with exit code {0}: {1}" -f $importExit, $importStderr)
    }
    Write-Output ('[exit=0] import completed (' + (Get-Item -LiteralPath $backupPath).Length + ' bytes streamed)')

    # --- 14. Verification queries ---
    Write-Step 'Verification: SHOW DATABASES'
    & docker exec $containerName sh -c "export MYSQL_PWD=`$(cat /run/secrets/mysql_root_password); mysql --protocol=tcp --host=127.0.0.1 --user=root --batch --skip-column-names --execute='SHOW DATABASES;'"
    Assert-LastExit $LASTEXITCODE 'SHOW DATABASES'

    Write-Step 'Verification: SHOW FULL TABLES'
    & docker exec $containerName sh -c "export MYSQL_PWD=`$(cat /run/secrets/mysql_root_password); mysql --protocol=tcp --host=127.0.0.1 --user=root --batch --skip-column-names --execute='USE $TargetDatabase; SHOW FULL TABLES;'"
    Assert-LastExit $LASTEXITCODE 'SHOW FULL TABLES'

    Write-Step 'Verification: table count'
    & docker exec $containerName sh -c "export MYSQL_PWD=`$(cat /run/secrets/mysql_root_password); mysql --protocol=tcp --host=127.0.0.1 --user=root --batch --skip-column-names --execute='USE $TargetDatabase; SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE();'"
    Assert-LastExit $LASTEXITCODE 'table count'

    Write-Step 'Verification: table list'
    & docker exec $containerName sh -c "export MYSQL_PWD=`$(cat /run/secrets/mysql_root_password); mysql --protocol=tcp --host=127.0.0.1 --user=root --batch --skip-column-names --execute='USE $TargetDatabase; SELECT table_name FROM information_schema.tables WHERE table_schema = DATABASE() ORDER BY table_name;'"
    Assert-LastExit $LASTEXITCODE 'table list'

    Write-Step 'Verification: column count'
    & docker exec $containerName sh -c "export MYSQL_PWD=`$(cat /run/secrets/mysql_root_password); mysql --protocol=tcp --host=127.0.0.1 --user=root --batch --skip-column-names --execute='USE $TargetDatabase; SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE();'"
    Assert-LastExit $LASTEXITCODE 'column count'

    Write-Step 'Verification: SHOW CREATE TABLE flyway_schema_history'
    & docker exec $containerName sh -c "export MYSQL_PWD=`$(cat /run/secrets/mysql_root_password); mysql --protocol=tcp --host=127.0.0.1 --user=root --batch --skip-column-names --execute='USE $TargetDatabase; SHOW CREATE TABLE flyway_schema_history;'"
    Assert-LastExit $LASTEXITCODE 'SHOW CREATE TABLE'

    Write-Step 'Verification: flyway record count'
    & docker exec $containerName sh -c "export MYSQL_PWD=`$(cat /run/secrets/mysql_root_password); mysql --protocol=tcp --host=127.0.0.1 --user=root --batch --skip-column-names --execute='USE $TargetDatabase; SELECT COUNT(*) FROM flyway_schema_history;'"
    Assert-LastExit $LASTEXITCODE 'flyway record count'

    Write-Step 'Verification: flyway_schema_history records'
    & docker exec $containerName sh -c "export MYSQL_PWD=`$(cat /run/secrets/mysql_root_password); mysql --protocol=tcp --host=127.0.0.1 --user=root --batch --skip-column-names --execute='USE $TargetDatabase; SELECT version, description, type, script, checksum, installed_by, installed_on, execution_time, success FROM flyway_schema_history;'"
    Assert-LastExit $LASTEXITCODE 'flyway records'

    Write-Step 'Verification: unexpected objects (views/triggers/routines/events, in order)'
    & docker exec $containerName sh -c "export MYSQL_PWD=`$(cat /run/secrets/mysql_root_password); mysql --protocol=tcp --host=127.0.0.1 --user=root --batch --skip-column-names --execute='USE $TargetDatabase; SELECT COUNT(*) FROM information_schema.views WHERE table_schema = DATABASE(); SELECT COUNT(*) FROM information_schema.triggers WHERE trigger_schema = DATABASE(); SELECT COUNT(*) FROM information_schema.routines WHERE routine_schema = DATABASE(); SELECT COUNT(*) FROM information_schema.events WHERE event_schema = DATABASE();'"
    Assert-LastExit $LASTEXITCODE 'object counts'

    $success = $true
    Write-Step 'RESULT: PASS'
    Write-Output 'Restore into isolated temporary instance verified successfully.'
}
catch {
    $failureMessage = $_.Exception.Message
    Write-Step 'RESULT: FAIL'
    Write-Output ('ERROR: ' + $failureMessage)
}
finally {
    # --- 15. Cleanup: only resources created by this run ---
    Write-Step 'Cleanup (this run resources only)'
    try {
        if ($createdContainer -and $containerName) {
            $curId = $null
            try { $curId = (& docker inspect $containerName --format '{{.Id}}' 2>$null | Out-String).Trim() } catch { $curId = '' }
            if ($curId -and ($curId -eq $containerId)) {
                & docker rm -f $containerName | Out-Null
                Write-Output ('[cleanup] container removed: ' + $containerName)
            }
            elseif ($curId) {
                Write-Warning ('[cleanup] container ID changed, skipping removal: ' + $containerName)
            }
            else {
                Write-Output ('[cleanup] container already absent: ' + $containerName)
            }
        }
    }
    catch {
        Write-Warning ('[cleanup] container removal error: ' + $_.Exception.Message)
    }

    try {
        if ($createdVolume -and $volumeName) {
            $v = (& docker volume ls --filter "name=$volumeName" --format '{{.Name}}' | Out-String).Trim()
            if ($v -eq $volumeName) {
                & docker volume rm $volumeName | Out-Null
                Write-Output ('[cleanup] volume removed: ' + $volumeName)
            }
            else {
                Write-Output ('[cleanup] volume already absent: ' + $volumeName)
            }
        }
    }
    catch {
        Write-Warning ('[cleanup] volume removal error: ' + $_.Exception.Message)
    }

    try {
        if ($createdNetwork -and $networkName) {
            $curNet = $null
            try { $curNet = (& docker network inspect $networkName --format '{{.Id}}' 2>$null | Out-String).Trim() } catch { $curNet = '' }
            if ($curNet -and ($curNet -eq $networkId)) {
                & docker network rm $networkName | Out-Null
                Write-Output ('[cleanup] network removed: ' + $networkName)
            }
            elseif ($curNet) {
                Write-Warning ('[cleanup] network ID changed, skipping removal: ' + $networkName)
            }
            else {
                Write-Output ('[cleanup] network already absent: ' + $networkName)
            }
        }
    }
    catch {
        Write-Warning ('[cleanup] network removal error: ' + $_.Exception.Message)
    }

    try {
        if ($secretDir -and (Test-Path -LiteralPath $secretDir)) {
            Remove-Item -LiteralPath $secretDir -Recurse -Force
            Write-Output '[cleanup] temporary secret directory removed'
        }
    }
    catch {
        Write-Warning ('[cleanup] secret directory removal error: ' + $_.Exception.Message)
    }
}

if ($success) {
    exit 0
}
else {
    exit 1
}
