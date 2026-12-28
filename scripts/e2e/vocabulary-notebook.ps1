#Requires -Version 5.1
<#
.SYNOPSIS
    生词本解析字段端到端验收（T92）：接口必须把词性/音标/发音/CEFR/主题/标签透出来。

.DESCRIPTION
    只读脚本，不写任何数据，可以反复跑。

    覆盖：
      1. 匿名访问 /vocabulary/notebook -> 401
      2. 学员登录 -> 200，且 items/total 结构正确
      3. 每条 item 都带 T92 新增字段的键（值允许为 null，键不能缺）
      4. tags 是数组（不是逗号字符串），topicLabel 是中文标签而不是 EDUCATION 这类原始枚举
      5. 至少一条 item 有 partOfSpeech / cefr / topic / tags，证明不是全空壳
      6. 管理员访问 -> 403（生词本是学员私有数据）

.PARAMETER BaseUrl
    对外入口，默认 http://localhost:5173。

.PARAMETER StudentEmail
    有收藏词的学员账号（默认 ui.check.1225@example.com）。

.PARAMETER StudentPassword
    学员密码。

.PARAMETER AdminEmail
    管理员账号（校验 403 用）。

.PARAMETER AdminPassword
    管理员密码。

.EXAMPLE
    pwsh scripts/e2e/vocabulary-notebook.ps1 -AdminEmail admin@ielts.local -AdminPassword 'AdminDemo!2026'
#>
[CmdletBinding()]
param(
    [string] $BaseUrl = 'http://localhost:5173',
    [string] $StudentEmail = 'ui.check.1225@example.com',
    [string] $StudentPassword = 'UiCheck!2026Pass',
    [Parameter(Mandatory = $true)][string] $AdminEmail,
    [Parameter(Mandatory = $true)][string] $AdminPassword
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
    param([string] $Method, [string] $Path, [hashtable] $Headers, $Body)
    $request = @{
        Method          = $Method
        Uri             = "$script:Api$Path"
        Headers         = $Headers
        UseBasicParsing = $true
        TimeoutSec      = 20
    }
    if ($null -ne $Body) {
        $request['ContentType'] = 'application/json; charset=utf-8'
        $request['Body'] = [System.Text.Encoding]::UTF8.GetBytes(($Body | ConvertTo-Json -Depth 8 -Compress))
    }
    $response = Invoke-WebRequest @request
    return ($response.Content | ConvertFrom-Json)
}

function Get-HttpStatus {
    param([scriptblock] $Action)
    try {
        $r = & $Action
        if ($null -ne $r -and $r.PSObject.Properties.Name -contains 'status') { return [int] $r.status }
        return 200
    }
    catch {
        if ($null -ne $_.Exception.Response) { return [int] $_.Exception.Response.StatusCode }
        return 0
    }
}

$script:Api = ($BaseUrl.TrimEnd('/')) + '/api/v1'
Write-Host "生词本解析字段 e2e：$script:Api" -ForegroundColor Cyan

# ---------- 1. 匿名 401 ----------
$anon = Get-HttpStatus { Invoke-Json -Method Get -Path '/vocabulary/notebook' -Headers @{} }
Write-Check '匿名访问生词本返回 401' ($anon -eq 401) "status=$anon"

# ---------- 2. 学员登录 ----------
$login = Invoke-Json -Method Post -Path '/auth/login' -Body @{ email = $StudentEmail; password = $StudentPassword }
$token = $login.data.accessToken
Write-Check '学员登录' ([bool] $token) "role=$($login.data.user.role)"
$headers = @{ Authorization = "Bearer $token" }

$notebook = Invoke-Json -Method Get -Path '/vocabulary/notebook?limit=20' -Headers $headers
$data = $notebook.data
$items = @($data.items)
Write-Check '生词本返回 items/total' ($items.Count -ge 1 -and $null -ne $data.total) "items=$($items.Count) total=$($data.total)"

# ---------- 3. 每条都带 T92 字段键 ----------
$required = @('partOfSpeech', 'phoneticUk', 'phoneticUs', 'audioUkUrl', 'audioUsUrl', 'cefr', 'topic', 'topicLabel', 'tags')
$missing = New-Object System.Collections.Generic.List[string]
foreach ($item in $items) {
    $names = $item.PSObject.Properties.Name
    foreach ($field in $required) {
        if ($names -notcontains $field) { $missing.Add("$($item.word).$field") }
    }
}
Write-Check '每条生词都带 T92 解析字段的键' ($missing.Count -eq 0) $(if ($missing.Count -eq 0) { "9 个字段 × $($items.Count) 条" } else { "缺：$($missing -join ', ')" })

# ---------- 4. tags 是数组、topicLabel 是中文 ----------
$tagsOk = $true
$labelOk = $true
$labelSamples = New-Object System.Collections.Generic.List[string]
foreach ($item in $items) {
    if ($null -ne $item.tags -and $item.tags -isnot [System.Array]) { $tagsOk = $false }
    if ($null -ne $item.topic) {
        $label = [string] $item.topicLabel
        if ($label -notmatch '[\u4e00-\u9fa5]' -or $label -eq [string] $item.topic) {
            $labelOk = $false
            $labelSamples.Add("$($item.word):$($item.topic)->$label")
        }
    }
}
Write-Check 'tags 是数组而不是逗号字符串' $tagsOk
Write-Check 'topicLabel 是中文标签而不是原始枚举' $labelOk $(if ($labelOk) { 'topic 非空的词都拿到中文标签' } else { $labelSamples -join ', ' })

# ---------- 5. 至少一条有真实解析内容 ----------
$rich = @($items | Where-Object { $_.partOfSpeech -and $_.cefr -and @($_.tags).Count -gt 0 })
$richSample = if ($rich.Count -gt 0) {
    $first = $rich[0]
    "$($first.word): pos=$($first.partOfSpeech) cefr=$($first.cefr) topic=$($first.topicLabel) tags=$(@($first.tags) -join '/')"
}
else { '没有一条同时具备词性/CEFR/标签' }
Write-Check '至少一条生词带完整解析（词性+CEFR+标签）' ($rich.Count -gt 0) $richSample

$pronounced = @($items | Where-Object { $_.phoneticUk -or $_.phonetic -or $_.audioUkUrl })
Write-Check '至少一条生词有音标或英音音频' ($pronounced.Count -gt 0) "count=$($pronounced.Count)/$($items.Count)"

# ---------- 6. 管理员 403 ----------
$adminLogin = Invoke-Json -Method Post -Path '/auth/login' -Body @{ email = $AdminEmail; password = $AdminPassword }
$adminHeaders = @{ Authorization = "Bearer $($adminLogin.data.accessToken)" }
$adminStatus = Get-HttpStatus { Invoke-Json -Method Get -Path '/vocabulary/notebook' -Headers $adminHeaders }
Write-Check '管理员访问生词本返回 403' ($adminStatus -eq 403) "status=$adminStatus"

Write-Host ''
if ($script:Failures -eq 0) {
    Write-Host ("生词本解析字段 e2e：{0}/{0} 全部通过" -f $script:Checks) -ForegroundColor Green
    exit 0
}
else {
    Write-Host ("生词本解析字段 e2e：{0} 项检查，{1} 项失败" -f $script:Checks, $script:Failures) -ForegroundColor Red
    exit 1
}
