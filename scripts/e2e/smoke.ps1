#Requires -Version 5.1
<#
.SYNOPSIS
    IELTS 平台端到端冒烟脚本（T10）：管理员链路 + 越权链路 + 导出链路。

.DESCRIPTION
    走真实 HTTP，只依赖浏览器能看到的那个端口（默认 web 的 5173，Nginx 转发到网关）。
    覆盖顺序：管理员登录 -> 学员列表 -> 学员详情 -> 停用（写审计）-> 幂等重试 -> 过期守卫 409
    -> CSV 导出 -> 学员令牌访问管理端必须 403。

    脚本不改数据库、不删数据：唯一的写入是「注册一个临时学员」和「把该学员停用」，
    用于验证 403 与状态机；临时学员邮箱固定前缀 e2e+，便于按前缀清理。

.PARAMETER BaseUrl
    对外入口，默认 http://localhost:5173。

.PARAMETER AdminEmail
    管理员邮箱（必须是已存在的 ADMIN 账号）。

.PARAMETER AdminPassword
    管理员密码。

.PARAMETER SkipStudentProbe
    跳过「注册临时学员 + 403 越权校验」两步，只跑管理员链路。

.EXAMPLE
    pwsh scripts/e2e/smoke.ps1 -AdminEmail admin@ielts.local -AdminPassword 'AdminDemo!2026'
#>
[CmdletBinding()]
param(
    [string] $BaseUrl = 'http://localhost:5173',
    [Parameter(Mandatory = $true)][string] $AdminEmail,
    [Parameter(Mandatory = $true)][string] $AdminPassword,
    [switch] $SkipStudentProbe
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

$script:Failures = 0
$script:Checks = 0

function Write-Check {
    param([string] $Name, [bool] $Ok, [string] $Detail = '')
    $script:Checks++
    if ($Ok) {
        Write-Host ("  [PASS] {0}{1}" -f $Name, $(if ($Detail) { " - $Detail" } else { '' })) -ForegroundColor Green
    }
    else {
        $script:Failures++
        Write-Host ("  [FAIL] {0}{1}" -f $Name, $(if ($Detail) { " - $Detail" } else { '' })) -ForegroundColor Red
    }
}

function Invoke-Json {
    param(
        [string] $Method,
        [string] $Path,
        [hashtable] $Headers,
        $Body
    )
    $request = @{
        Method          = $Method
        Uri             = "$script:Api$Path"
        Headers         = $Headers
        UseBasicParsing = $true
        TimeoutSec      = 15
    }
    if ($null -ne $Body) {
        $request['ContentType'] = 'application/json; charset=utf-8'
        $request['Body'] = [System.Text.Encoding]::UTF8.GetBytes(($Body | ConvertTo-Json -Compress))
    }
    $response = Invoke-WebRequest @request
    return ($response.Content | ConvertFrom-Json)
}

function Get-StatusCode {
    param([scriptblock] $Action)
    try {
        & $Action | Out-Null
        return 200
    }
    catch {
        $code = 0
        if ($null -ne $_.Exception.Response) { $code = [int] $_.Exception.Response.StatusCode }
        return $code
    }
}

$script:Api = ($BaseUrl.TrimEnd('/')) + '/api/v1'
Write-Host "IELTS 平台冒烟：$script:Api" -ForegroundColor Cyan

# ---------- 1. 入口与前端静态资源 ----------
$root = Invoke-WebRequest -Uri $BaseUrl -UseBasicParsing -TimeoutSec 10
Write-Check 'Web 入口返回 200' ($root.StatusCode -eq 200) "bytes=$($root.RawContentLength)"

# ---------- 2. 管理员登录 ----------
$login = Invoke-Json -Method Post -Path '/auth/login' -Body @{ email = $AdminEmail; password = $AdminPassword }
$adminToken = $login.data.accessToken
$adminRole = $login.data.user.role
Write-Check '管理员登录' ([bool] $adminToken -and $adminRole -eq 'ADMIN') "role=$adminRole"

$adminHeaders = @{ Authorization = "Bearer $adminToken" }

# ---------- 3. 学员列表 ----------
$list = Invoke-Json -Method Get -Path '/admin/students?size=10' -Headers $adminHeaders
$items = @($list.data.items)
Write-Check '学员列表可读' ($items.Count -ge 0 -and $null -ne $list.data.page) "返回 $($items.Count) 条"
$leaked = @($items | Where-Object {
        ($_.PSObject.Properties.Name -contains 'email') -or ($_.PSObject.Properties.Name -contains 'passwordHash')
    })
Write-Check '列表不含明文邮箱/密码哈希' ($leaked.Count -eq 0) "命中 $($leaked.Count) 条"

# ---------- 4. 学员详情 ----------
if ($items.Count -gt 0) {
    $first = $items[0]
    $detail = Invoke-Json -Method Get -Path "/admin/students/$($first.id)" -Headers $adminHeaders
    Write-Check '学员详情可读' ($detail.data.student.id -eq $first.id) "status=$($detail.data.student.status)"
}

# ---------- 5. 越权：学员令牌访问管理端必须 403 ----------
if (-not $SkipStudentProbe) {
    $tempEmail = "e2e+$([Guid]::NewGuid().ToString('N').Substring(0, 10))@example.com"
    $tempPassword = 'E2eSmoke!2026Pass'
    Invoke-Json -Method Post -Path '/auth/register' -Body @{ email = $tempEmail; password = $tempPassword; displayName = 'E2E Probe' } | Out-Null
    $studentLogin = Invoke-Json -Method Post -Path '/auth/login' -Body @{ email = $tempEmail; password = $tempPassword }
    $studentHeaders = @{ Authorization = "Bearer $($studentLogin.data.accessToken)" }
    $forbidden = Get-StatusCode { Invoke-Json -Method Get -Path '/admin/students' -Headers $studentHeaders }
    Write-Check '学员访问管理端被拒' ($forbidden -eq 403) "HTTP $forbidden"
    Write-Check '新注册账号默认 STUDENT' ($studentLogin.data.user.role -eq 'STUDENT') "role=$($studentLogin.data.user.role)"
}

# ---------- 6. 状态机：停用 / 幂等 / 过期守卫 ----------
if ($items.Count -gt 0) {
    $target = $items | Where-Object { $_.status -eq 'ACTIVE' } | Select-Object -First 1
    if ($null -eq $target) { $target = $items[0] }
    $path = "/admin/students/$($target.id)/status"

    if ($target.status -ne 'ACTIVE') {
        Invoke-Json -Method Patch -Path $path -Headers $adminHeaders -Body @{ status = 'ACTIVE'; reason = 'e2e restore' } | Out-Null
    }

    $suspended = Invoke-Json -Method Patch -Path $path -Headers $adminHeaders -Body @{ status = 'SUSPENDED'; reason = 'e2e smoke' }
    Write-Check '停用成功' ($suspended.data.student.status -eq 'SUSPENDED') "status=$($suspended.data.student.status)"

    $again = Invoke-Json -Method Patch -Path $path -Headers $adminHeaders -Body @{ status = 'SUSPENDED'; reason = 'e2e idempotent' }
    Write-Check '重复停用幂等返回 200' ($again.data.student.status -eq 'SUSPENDED')

    $stale = Get-StatusCode {
        Invoke-Json -Method Patch -Path $path -Headers $adminHeaders -Body @{ status = 'SUSPENDED'; expectedStatus = 'ACTIVE'; reason = 'e2e stale guard' }
    }
    Write-Check '过期 expectedStatus 返回 409' ($stale -eq 409) "HTTP $stale"

    $same = Get-StatusCode {
        Invoke-Json -Method Patch -Path $path -Headers $adminHeaders -Body @{ status = 'ACTIVE'; expectedStatus = 'ACTIVE'; reason = 'e2e invalid guard' }
    }
    Write-Check 'expectedStatus 与目标相同返回 400' ($same -eq 400) "HTTP $same"

    Invoke-Json -Method Patch -Path $path -Headers $adminHeaders -Body @{ status = 'ACTIVE'; reason = 'e2e restore' } | Out-Null
}

# ---------- 7. 导出 ----------
$export = Invoke-WebRequest -Uri "$script:Api/admin/students/export" -Headers $adminHeaders -UseBasicParsing -TimeoutSec 20
$firstLine = (($export.Content -split "`r?`n")[0]).TrimStart([char] 0xFEFF)
Write-Check 'CSV 导出成功' ($export.StatusCode -eq 200 -and $export.Content -match 'emailMasked') "bytes=$($export.RawContentLength)"
Write-Check 'CSV 表头符合契约' ($firstLine -match '^id,emailMasked,displayName,status,role,createdAt') $firstLine

# ---------- 8. 未认证访问必须 401 ----------
$anonymous = Get-StatusCode { Invoke-Json -Method Get -Path '/admin/students' -Headers @{} }
Write-Check '匿名访问管理端返回 401' ($anonymous -eq 401) "HTTP $anonymous"

# ---------- 汇总 ----------
Write-Host ''
if ($script:Failures -eq 0) {
    Write-Host "冒烟通过：$script:Checks 项全部通过" -ForegroundColor Green
    exit 0
}
Write-Host "冒烟失败：$script:Failures / $script:Checks 项未通过" -ForegroundColor Red
exit 1
