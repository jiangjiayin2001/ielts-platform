#Requires -Version 5.1
<#
.SYNOPSIS
    在本地 compose 环境里创建一个管理员或运维账号（注册 + 提权 + 校验）。

.DESCRIPTION
    产品有三个角色：STUDENT / ADMIN / OPS。后两个都不通过注册接口开放，也不写进迁移里的种子数据
    （docs/04 §6）。本脚本是**受控运维脚本**：先用公开注册接口建号（拿到同样的 BCrypt cost 12 哈希），
    再用 root 连接把角色改成 ADMIN 或 OPS，最后回读确认。

    OPS（运维）账号只能由这个脚本或 DBA 变更单创建，任何 Web 界面都不提供创建入口——这是职责分离的
    底线：能看全站日志的账号不能由业务侧的管理员给自己开。

    只允许在 APP_ENV=development 的本地 compose 环境执行；生产环境请走 DBA 审批后的变更单。

.PARAMETER Email
    账号邮箱。

.PARAMETER Password
    初始密码（至少 12 位，含大小写、数字与符号，满足注册校验）。

.PARAMETER DisplayName
    显示名，默认「平台管理员」（-Role OPS 时默认「平台运维」）。

.PARAMETER Role
    ADMIN 或 OPS，默认 ADMIN。

.PARAMETER BaseUrl
    对外入口，默认 http://localhost:5173（Nginx -> 网关 -> business-api）。

.EXAMPLE
    pwsh scripts/dev/create-admin.ps1 -Email admin@ielts.local -Password 'AdminDemo!2026'

.EXAMPLE
    pwsh scripts/dev/create-admin.ps1 -Email ops@ielts.local -Password 'OpsDemo!2026' -Role OPS -DisplayName '平台运维'
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)][string] $Email,
    [Parameter(Mandatory = $true)][string] $Password,
    [string] $DisplayName,
    [ValidateSet('ADMIN', 'OPS')][string] $Role = 'ADMIN',
    [string] $BaseUrl = 'http://localhost:5173'
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

if ([string]::IsNullOrWhiteSpace($DisplayName)) {
    $DisplayName = if ($Role -eq 'OPS') { '平台运维' } else { '平台管理员' }
}

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$api = ($BaseUrl.TrimEnd('/')) + '/api/v1'

# 1. 注册（幂等：已存在则跳过）
$body = @{ email = $Email; password = $Password; displayName = $DisplayName } | ConvertTo-Json -Compress
try {
    Invoke-RestMethod -Method Post -Uri "$api/auth/register" -ContentType 'application/json; charset=utf-8' `
        -Body ([System.Text.Encoding]::UTF8.GetBytes($body)) | Out-Null
    Write-Host "已注册：$Email"
}
catch {
    $code = [int] $_.Exception.Response.StatusCode
    if ($code -eq 409) { Write-Host "账号已存在，直接提权：$Email" }
    else { throw "注册失败 HTTP $code" }
}

# 2. 提权（只改角色，不动密码与状态）
$rootPassword = (Get-Content -LiteralPath (Join-Path $repoRoot 'secrets\mysql_root_password') -Raw).Trim()
$sql = "UPDATE users SET role='$Role' WHERE email='$Email'; SELECT email, role, status FROM users WHERE email='$Email';"
$sql | docker compose -f (Join-Path $repoRoot 'compose.yaml') exec -T -e "MYSQL_PWD=$rootPassword" `
    mysql mysql --protocol=tcp -h 127.0.0.1 -uroot -D ielts_platform --default-character-set=utf8mb4

# 3. 回读校验：能用这个密码登进去，且角色正确
$login = Invoke-RestMethod -Method Post -Uri "$api/auth/login" -ContentType 'application/json; charset=utf-8' `
    -Body ([System.Text.Encoding]::UTF8.GetBytes((@{ email = $Email; password = $Password } | ConvertTo-Json -Compress)))
if ($login.data.user.role -ne $Role) { throw "提权后角色仍是 $($login.data.user.role)，请检查数据库" }

Write-Host "$Role 账号就绪：$Email（登录入口 $BaseUrl）" -ForegroundColor Green
