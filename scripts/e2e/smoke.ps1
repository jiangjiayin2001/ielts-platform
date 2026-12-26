#Requires -Version 5.1
<#
.SYNOPSIS
    IELTS 平台端到端冒烟脚本（T10）：管理员链路 + 越权链路 + 导出链路。

.DESCRIPTION
    走真实 HTTP，只依赖浏览器能看到的那个端口（默认 web 的 5173，Nginx 转发到网关）。
    覆盖顺序：管理员登录 -> 学员列表 -> 学员详情 -> 停用（写审计）-> 幂等重试 -> 过期守卫 409
    -> CSV 导出 -> 学员练习链路（题库/开练/交卷/结果/历史/重复交卷 409）
    -> 管理员题库链路（建集/追加题目/详情含答案/搜索/非法入参 400）-> 匿名 401。

    脚本不删数据：会注册两个临时学员（邮箱前缀 e2e+）并新建一个「E2E 冒烟题库」题目集。
    演示前清理：`pwsh scripts/dev/clean-e2e-data.ps1`（按邮箱前缀与标题前缀删，先加 `-DryRun` 看条数）。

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
        $request['Body'] = [System.Text.Encoding]::UTF8.GetBytes(($Body | ConvertTo-Json -Depth 8 -Compress))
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

# ---------- 8. 学员练习链路（题库 -> 开练 -> 交卷 -> 结果 -> 历史） ----------
$practiceEmail = "e2e+practice$([Guid]::NewGuid().ToString('N').Substring(0, 8))@example.com"
$practicePassword = 'E2eSmoke!2026Pass'
Invoke-Json -Method Post -Path '/auth/register' -Body @{ email = $practiceEmail; password = $practicePassword; displayName = 'E2E Practice' } | Out-Null
$practiceLogin = Invoke-Json -Method Post -Path '/auth/login' -Body @{ email = $practiceEmail; password = $practicePassword }
$practiceHeaders = @{ Authorization = "Bearer $($practiceLogin.data.accessToken)" }
Write-Check '练习学员登录' ([bool] $practiceLogin.data.accessToken) "role=$($practiceLogin.data.user.role)"

$sets = Invoke-Json -Method Get -Path '/practice/question-sets' -Headers $practiceHeaders
$setItems = @($sets.data.items)
Write-Check '学员题库可读' ($setItems.Count -ge 1) "返回 $($setItems.Count) 套"

if ($setItems.Count -ge 1) {
    # 优先挑能自动判分的技能（听力/阅读），否则写作/口语套题会让 scorePercent 为 null，
    # 冒烟里就看不到具体的得分数字了。
    $setId = ($setItems | Where-Object { $_.questionCount -ge 1 -and $_.skill -in @('READING', 'LISTENING') } | Select-Object -First 1).id
    if ($null -eq $setId) { $setId = ($setItems | Where-Object { $_.questionCount -ge 1 } | Select-Object -First 1).id }
    if ($null -eq $setId) { $setId = $setItems[0].id }

    $session = Invoke-Json -Method Post -Path '/practice/sessions' -Headers $practiceHeaders -Body @{ questionSetId = $setId }
    $sessionId = $session.data.session.id
    $questions = @($session.data.questions)
    Write-Check '开练返回题目且不含答案' ($questions.Count -ge 1 -and ($questions[0].PSObject.Properties.Name -notcontains 'answer')) "题数=$($questions.Count)"

    $answers = @($questions | ForEach-Object { @{ questionId = $_.id; answer = 'TRUE' } })
    $submit = Invoke-Json -Method Post -Path "/practice/sessions/$sessionId/submit" -Headers $practiceHeaders -Body @{ answers = $answers; elapsedSeconds = 42 }
    $total = $submit.data.result.totalQuestions
    $scoreText = if ($null -eq $submit.data.result.scorePercent) { '待评分' } else { "$($submit.data.result.scorePercent)%" }
    Write-Check '交卷成功' ($submit.data.result.status -eq 'SUBMITTED' -and $total -ge 1) "题数=$total 得分=$scoreText"

    $result = Invoke-Json -Method Get -Path "/practice/sessions/$sessionId/result" -Headers $practiceHeaders
    Write-Check '交卷后可看结果与解析' (@($result.data.items).Count -eq $total) "逐题=$(@($result.data.items).Count)"

    $history = Invoke-Json -Method Get -Path '/practice/history?limit=20' -Headers $practiceHeaders
    $hit = @($history.data.items | Where-Object { $_.sessionId -eq $sessionId })
    Write-Check '历史记录包含本次交卷' ($hit.Count -eq 1) "共 $(@($history.data.items).Count) 条"

    $repeat = Get-StatusCode { Invoke-Json -Method Post -Path "/practice/sessions/$sessionId/submit" -Headers $practiceHeaders -Body @{ answers = $answers; elapsedSeconds = 42 } }
    Write-Check '重复交卷返回 409' ($repeat -eq 409) "HTTP $repeat"

    $second = Invoke-Json -Method Post -Path '/practice/sessions' -Headers $practiceHeaders -Body @{ questionSetId = $setId }
    $notSubmitted = Get-StatusCode { Invoke-Json -Method Get -Path "/practice/sessions/$($second.data.session.id)/result" -Headers $practiceHeaders }
    Write-Check '未交卷看结果返回 409' ($notSubmitted -eq 409) "HTTP $notSubmitted"

    $adminOnPractice = Get-StatusCode { Invoke-Json -Method Get -Path '/practice/question-sets' -Headers $adminHeaders }
    Write-Check '管理员令牌访问学员练习返回 403' ($adminOnPractice -eq 403) "HTTP $adminOnPractice"
}

# ---------- 9. 管理员题库链路（建集 -> 追加题目 -> 题目列表含答案 -> 搜索） ----------
# T84：统一走 /admin/question-sets（旧 /admin/practice/question-sets 已下线）。
$setTitle = "E2E 冒烟题库 $([Guid]::NewGuid().ToString('N').Substring(0, 8))"
$created = Invoke-Json -Method Post -Path '/admin/question-sets' -Headers $adminHeaders -Body @{ title = $setTitle; skill = 'READING'; level = 'B1' }
$createdId = $created.data.id
Write-Check '管理员新建题目集' ([bool] $createdId -and $created.data.questionCount -eq 0) "level=$($created.data.level)"

$badLevel = Get-StatusCode { Invoke-Json -Method Post -Path '/admin/question-sets' -Headers $adminHeaders -Body @{ title = "$setTitle 非法"; skill = 'READING'; level = 'Z9' } }
Write-Check '非法等级返回 400' ($badLevel -eq 400) "HTTP $badLevel"

$question = Invoke-Json -Method Post -Path "/admin/question-sets/$createdId/questions" -Headers $adminHeaders -Body @{
    type    = 'TRUE_FALSE_NOT_GIVEN'
    content = @{ prompt = 'E2E 冒烟：题干' }
    answer  = @{ value = 'TRUE' }
}
Write-Check '追加题目成功' ($question.data.seq -eq 1 -and $question.data.type -eq 'TRUE_FALSE_NOT_GIVEN') "seq=$($question.data.seq)"

$badPayload = Get-StatusCode {
    Invoke-Json -Method Post -Path "/admin/question-sets/$createdId/questions" -Headers $adminHeaders -Body @{ type = 'TRUE_FALSE_NOT_GIVEN'; content = @{ prompt = '' }; answer = @{ value = 'TRUE' } }
}
Write-Check '题干为空返回 400' ($badPayload -eq 400) "HTTP $badPayload"

$adminQuestions = Invoke-Json -Method Get -Path "/admin/question-sets/$createdId/questions" -Headers $adminHeaders
$firstQuestion = @($adminQuestions.data.items)[0]
Write-Check '管理员题目列表含结构化答案' (@($adminQuestions.data.items).Count -eq 1 -and $firstQuestion.answer.value -eq 'TRUE' -and $firstQuestion.content.prompt -match 'E2E') "题数=$(@($adminQuestions.data.items).Count)"

$search = Invoke-Json -Method Get -Path ("/admin/question-sets?keyword=" + [uri]::EscapeDataString($setTitle)) -Headers $adminHeaders
$searchHit = @($search.data.items | Where-Object { $_.id -eq $createdId })
Write-Check '按标题搜索命中新题目集' ($searchHit.Count -eq 1) "返回 $(@($search.data.items).Count) 条"

# ---------- 10. 未认证访问必须 401 ----------
$anonymous = Get-StatusCode { Invoke-Json -Method Get -Path '/admin/students' -Headers @{} }
Write-Check '匿名访问管理端返回 401' ($anonymous -eq 401) "HTTP $anonymous"

$anonymousPractice = Get-StatusCode { Invoke-Json -Method Get -Path '/practice/question-sets' -Headers @{} }
Write-Check '匿名访问练习返回 401' ($anonymousPractice -eq 401) "HTTP $anonymousPractice"

# ---------- 汇总 ----------
Write-Host ''
if ($script:Failures -eq 0) {
    Write-Host "冒烟通过：$script:Checks 项全部通过" -ForegroundColor Green
    exit 0
}
Write-Host "冒烟失败：$script:Failures / $script:Checks 项未通过" -ForegroundColor Red
exit 1
