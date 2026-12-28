#Requires -Version 5.1
<#
.SYNOPSIS
    清理 e2e 冒烟留下的临时数据（临时学员 + 「E2E 冒烟题库」题目集）。

.DESCRIPTION
    `scripts/e2e/smoke.ps1` 每次运行都会注册两个 `e2e+...@example.com` 临时学员，并新建一套
    「E2E 冒烟题库 <后缀>」。产品没有删除接口（历史遗留 L14），演示前用本脚本按 SQL 清理。

    只删除两类数据，别的数据一概不动：
      1. 邮箱形如 `e2e+xxx@example.com` 的账号，及其 profile / 令牌 / 相关审计记录 / 练习会话；
      2. 标题以「E2E 冒烟题库」开头的题目集（级联删题目）。

    只允许在本地 compose 环境（APP_ENV=development）执行；生产环境不许跑。

.PARAMETER DryRun
    只统计将被删除的行数，不真正删除。

.EXAMPLE
    pwsh scripts/dev/clean-e2e-data.ps1 -DryRun
    pwsh scripts/dev/clean-e2e-data.ps1
#>
[CmdletBinding()]
param(
    [switch] $DryRun
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$composeFile = Join-Path $repoRoot 'compose.yaml'
$rootPassword = (Get-Content -LiteralPath (Join-Path $repoRoot 'secrets\mysql_root_password') -Raw).Trim()

$e2eUsers = "SELECT id FROM users WHERE email LIKE 'e2e+%@example.com'"
$e2eSets = "SELECT id FROM question_sets WHERE title LIKE 'E2E 冒烟题库%'"

$countSql = @"
SELECT '临时学员' AS item, COUNT(*) AS rows_count FROM users WHERE email LIKE 'e2e+%@example.com'
UNION ALL SELECT '临时学员的练习会话', COUNT(*) FROM practice_sessions WHERE user_id IN ($e2eUsers)
UNION ALL SELECT 'E2E 题目集', COUNT(*) FROM question_sets WHERE title LIKE 'E2E 冒烟题库%'
UNION ALL SELECT 'E2E 题目集里的题目', COUNT(*) FROM questions WHERE question_set_id IN ($e2eSets);
"@

# 删除顺序受外键约束限制：
#   practice_sessions.question_set_id 是 RESTRICT，所以会话先删；
#   practice_answers / questions 是 CASCADE，跟着父行走；
#   MySQL 不允许在 DELETE 的子查询里再读同一张目标表（1093），所以 question_sets 直接用条件删。
#   audit_logs 的 actor / target 不是外键，最后按 id 清。
$deleteSql = @"
START TRANSACTION;
DELETE FROM practice_sessions
 WHERE user_id IN ($e2eUsers)
    OR question_set_id IN ($e2eSets);
DELETE FROM question_sets WHERE title LIKE 'E2E 冒烟题库%';
DELETE FROM refresh_tokens WHERE user_id IN ($e2eUsers);
DELETE FROM audit_logs
 WHERE target_user_id IN ($e2eUsers) OR actor_user_id IN ($e2eUsers);
DELETE FROM user_profiles WHERE user_id IN ($e2eUsers);
DELETE FROM users WHERE email LIKE 'e2e+%@example.com';
COMMIT;
"@

function Invoke-Sql {
    param([string] $Sql)
    $tempFile = Join-Path ([System.IO.Path]::GetTempPath()) ("clean-e2e-" + [Guid]::NewGuid().ToString('N') + ".sql")
    [System.IO.File]::WriteAllText($tempFile, $Sql, (New-Object System.Text.UTF8Encoding($false)))
    try {
        Get-Content -LiteralPath $tempFile -Encoding UTF8 |
            docker compose -f $composeFile exec -T -e "MYSQL_PWD=$rootPassword" `
                mysql mysql --protocol=tcp -h 127.0.0.1 -uroot -D ielts_platform --default-character-set=utf8mb4
    }
    finally {
        Remove-Item -LiteralPath $tempFile -ErrorAction SilentlyContinue
    }
}

Write-Host '清理前统计：'
Invoke-Sql -Sql $countSql

if ($DryRun) {
    Write-Host '（演练模式，未删除任何数据）'
    return
}

Invoke-Sql -Sql $deleteSql
Write-Host '已清理。清理后统计：'
Invoke-Sql -Sql $countSql
