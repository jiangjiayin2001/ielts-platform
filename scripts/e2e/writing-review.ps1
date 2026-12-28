#Requires -Version 5.1
<#
.SYNOPSIS
    写作批改链路端到端验收（T85 / T88）：提交 -> 轮询 -> 报告结构 -> 引擎来源 -> 幂等。

.DESCRIPTION
    走真实 HTTP（默认 web 的 5173），只用学员账号，不需要管理员。

    覆盖：
      1. 学员登录
      2. 提交作文（唯一正文，避免命中同文去重）-> 202 PENDING
      3. 轮询状态直到 COMPLETED（默认最多 40 秒）
      4. 报告结构：overallEstimate / wordCount / 4 个 criteria / confidenceOrLimitations 非空
      5. 同文重复提交 -> 返回同一个 reviewId（幂等，不产生新记录）
      5. 改写（revise）-> 新 reviewId、version=2、同一 rootId -> 轮询完成 -> 两版对比 deltas
      6. 引擎来源（可选，需 docker + mysql 容器）：读 writing_reviews.model_id，
         断言属于 rule-based-v1 / ai-service-heuristic-v1 / rule-based-v1-fallback；
         并在开关为 false 时断言必须是 rule-based-v1

    脚本产生的记录默认会删掉（按 reviewId 精确删除），加 -KeepData 可保留。

.PARAMETER BaseUrl
    对外入口，默认 http://localhost:5173。

.PARAMETER StudentEmail
    已存在的学员账号。

.PARAMETER StudentPassword
    学员密码。

.PARAMETER KeepData
    保留本次产生的 writing_reviews 记录（默认删除）。

.PARAMETER SkipDbCheck
    跳过 model_id 校验（没有 docker 或没有 mysql 容器时用）。

.EXAMPLE
    pwsh scripts/e2e/writing-review.ps1 -StudentEmail ui.check.1225@example.com -StudentPassword 'UiCheck!2026Pass'
#>
[CmdletBinding()]
param(
    [string] $BaseUrl = 'http://localhost:5173',
    [Parameter(Mandatory = $true)][string] $StudentEmail,
    [Parameter(Mandatory = $true)][string] $StudentPassword,
    [switch] $KeepData,
    [switch] $SkipDbCheck
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

$script:Failures = 0
$script:Checks = 0
$script:CreatedIds = New-Object System.Collections.Generic.List[string]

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
Write-Host "写作批改 e2e：$script:Api" -ForegroundColor Cyan

# ---------- 1. 学员登录 ----------
$login = Invoke-Json -Method Post -Path '/auth/login' -Body @{ email = $StudentEmail; password = $StudentPassword }
$token = $login.data.accessToken
Write-Check '学员登录' ([bool] $token) "role=$($login.data.user.role)"
$headers = @{ Authorization = "Bearer $token" }

# ---------- 2. 提交作文 ----------
$sentences = @(
    'It is often argued that university education should be funded by the state rather than by students.',
    'In my opinion, free tuition produces social benefits that justify its cost, provided that spending is audited.',
    'Supporters point out that fees discourage talented applicants from low-income families.',
    'Moreover, a better educated workforce raises productivity and therefore tax revenue.',
    'Critics reply that the burden falls on taxpayers who never attend university.',
    'However, progressive taxation can address that objection more fairly than upfront fees.',
    'In conclusion, state funding is a sensible investment when admission is merit-based.'
)
$unique = [Guid]::NewGuid().ToString('N').Substring(0, 8)
$essay = ($sentences -join "`n`n") + "`n`nProbe marker $unique."
$expectedWords = @($essay -split '\s+' | Where-Object { $_ -ne '' }).Count
$payload = @{
    taskType   = 'TASK2'
    promptText = 'Some people think university education should be free. Discuss both views and give your opinion.'
    essayText  = $essay
}

$submit = Invoke-Json -Method Post -Path '/writing/reviews' -Headers $headers -Body $payload
$reviewId = $submit.data.reviewId
$script:CreatedIds.Add($reviewId)
Write-Check '提交作文返回 reviewId' ([bool] $reviewId) "status=$($submit.data.status)"

# ---------- 3. 轮询到 COMPLETED ----------
$finalStatus = ''
$statusData = $null
for ($i = 0; $i -lt 20; $i++) {
    Start-Sleep -Milliseconds 2000
    $statusData = (Invoke-Json -Method Get -Path "/writing/reviews/$reviewId" -Headers $headers).data
    $finalStatus = [string] $statusData.status
    if ($finalStatus -eq 'COMPLETED' -or $finalStatus -eq 'FAILED') { break }
}
Write-Check '批改在 40 秒内完成' ($finalStatus -eq 'COMPLETED') "status=$finalStatus"

$report = $statusData.report
Write-Check '报告非空' ($null -ne $report)
if ($null -ne $report) {
    $criteria = @($report.criteria)
    Write-Check 'report 含 4 个评分维度' ($criteria.Count -eq 4) "维度=$($criteria.Count)"
    Write-Check 'overallEstimate 在 0-9 之间' (($report.overallEstimate -ge 0) -and ($report.overallEstimate -le 9)) "overall=$($report.overallEstimate)"
    Write-Check 'wordCount 与提交正文一致' (($report.wordCount -ge [math]::Floor($expectedWords * 0.9)) -and ($report.wordCount -le [math]::Ceiling($expectedWords * 1.1))) "wordCount=$($report.wordCount) 期望≈$expectedWords"
    Write-Check 'confidenceOrLimitations 非空（必须声明非官方分数）' ([bool] $report.confidenceOrLimitations)
    $criteriaNames = @($criteria | ForEach-Object { $_.criterion })
    $expected = @('TASK_ACHIEVEMENT', 'COHERENCE_COHESION', 'LEXICAL_RESOURCE', 'GRAMMATICAL_RANGE_ACCURACY')
    $missing = @($expected | Where-Object { $criteriaNames -notcontains $_ })
    Write-Check '评分维度名称齐全' ($missing.Count -eq 0) "缺=$($missing -join ',')"
}

# ---------- 4. 同文幂等 ----------
$again = Invoke-Json -Method Post -Path '/writing/reviews' -Headers $headers -Body $payload
$againId = $again.data.reviewId
Write-Check '同文重复提交复用同一 reviewId（幂等）' ($againId -eq $reviewId) "again=$againId"

# ---------- 5. 改写版本与两版对比 ----------
$revisedEssay = ($sentences[0..2] -join "`n`n") + "`n`nIn addition, transparent budgeting would let voters see exactly where the money goes.`n`nRevised marker $unique."
$revisedWords = @($revisedEssay -split '\s+' | Where-Object { $_ -ne '' }).Count
$revise = Invoke-Json -Method Post -Path "/writing/reviews/$reviewId/revise" -Headers $headers -Body @{ essayText = $revisedEssay }
$revisedId = [string] $revise.data.reviewId
if ($revisedId) { $script:CreatedIds.Add($revisedId) }
Write-Check '改写返回新的 reviewId' (([bool] $revisedId) -and ($revisedId -ne $reviewId)) "status=$($revise.data.status)"

$revisedStatus = ''
$revisedData = $null
for ($i = 0; $i -lt 20; $i++) {
    $revisedData = (Invoke-Json -Method Get -Path "/writing/reviews/$revisedId" -Headers $headers).data
    $revisedStatus = [string] $revisedData.status
    if ($revisedStatus -eq 'COMPLETED' -or $revisedStatus -eq 'FAILED') { break }
    Start-Sleep -Milliseconds 2000
}
Write-Check '改写版本号递增到 2' ([int] $revisedData.version -eq 2) "version=$($revisedData.version)"
Write-Check '改写挂到原记录的版本链（root_id 指向首版）' ([string] $revisedData.rootId -eq [string] $reviewId) "rootId=$($revisedData.rootId) 首版=$reviewId"
Write-Check '改写批改在 40 秒内完成' ($revisedStatus -eq 'COMPLETED') "status=$revisedStatus"
if ($null -ne $revisedData.report) {
    $rw = [int] $revisedData.report.wordCount
    Write-Check '改写报告 wordCount 跟新正文一致' (($rw -ge [math]::Floor($revisedWords * 0.9)) -and ($rw -le [math]::Ceiling($revisedWords * 1.1))) "wordCount=$rw 期望≈$revisedWords"
}

$cmp = $null
try { $cmp = (Invoke-Json -Method Get -Path "/writing/reviews/$revisedId/comparison" -Headers $headers).data }
catch { $cmp = $null }
if ($null -eq $cmp) {
    Write-Check '对比接口可用' $false 'GET /reviews/{id}/comparison 调用失败'
}
else {
    $curVersion = if ($null -ne $cmp.current) { $cmp.current.version } else { 'null' }
    $prevVersion = if ($null -ne $cmp.previous) { $cmp.previous.version } else { 'null' }
    Write-Check '对比接口返回当前版与上一版' (($null -ne $cmp.current) -and ($null -ne $cmp.previous)) "currentVersion=$curVersion previousVersion=$prevVersion"
    $deltaCount = if ($null -ne $cmp.deltas) { @($cmp.deltas.criteria).Count } else { 0 }
    $wordDelta = if ($null -ne $cmp.deltas) { $cmp.deltas.wordCount } else { 'null' }
    Write-Check '对比差值含 overall 与 4 个维度' (($null -ne $cmp.deltas) -and ($deltaCount -eq 4)) "维度=$deltaCount wordCountDelta=$wordDelta"
}

# ---------- 6. 引擎来源（可选） ----------
if (-not $SkipDbCheck) {
    $modelId = ''
    try {
        $repoRoot = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
        $secretPath = Join-Path $repoRoot 'secrets\mysql_root_password'
        if (Test-Path $secretPath) {
            $pwd = (Get-Content $secretPath -Raw).Trim()
            $sql = "SELECT model_id FROM writing_reviews WHERE id = '$reviewId';"
            $out = & docker exec -e "MYSQL_PWD=$pwd" ielts-platform-mysql-1 mysql -uroot -N -e "USE ielts_platform; $sql" 2>$null
            if ($LASTEXITCODE -eq 0 -and $out) { $modelId = ([string] $out).Trim() }
        }
    }
    catch {
        $modelId = ''
    }

    if (-not $modelId) {
        Write-Host '  [SKIP] 无法读取 model_id（docker/mysql 不可用），跳过引擎来源校验' -ForegroundColor DarkGray
    }
    else {
        $allowed = @('rule-based-v1', 'ai-service-heuristic-v1', 'rule-based-v1-fallback')
        Write-Check 'model_id 属于已知引擎' ($allowed -contains $modelId) "model_id=$modelId"
        $flag = ''
        try {
            $flag = (& docker exec ielts-platform-business-api-1 printenv APP_WRITING_AI_ENABLED 2>$null)
            if ($null -eq $flag) { $flag = '' }
            $flag = ([string] $flag).Trim()
        }
        catch { $flag = '' }
        if ($flag -eq 'true') {
            Write-Check '开关开启时由 ai-service 或降级链产出' ($modelId -ne 'rule-based-v1') "model_id=$modelId"
        }
        elseif ($flag -eq 'false') {
            Write-Check '开关关闭时必须是规则引擎' ($modelId -eq 'rule-based-v1') "model_id=$modelId"
        }
        else {
            Write-Host '  [SKIP] 读不到容器开关，跳过「开关/引擎一致性」校验' -ForegroundColor DarkGray
        }
    }
}

# ---------- 7. 清理 ----------
if (-not $KeepData) {
    try {
        $repoRoot = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
        $secretPath = Join-Path $repoRoot 'secrets\mysql_root_password'
        if (Test-Path $secretPath) {
            $pwd = (Get-Content $secretPath -Raw).Trim()
            $ids = @($script:CreatedIds | ForEach-Object { "'$_'" }) -join ','
            & docker exec -e "MYSQL_PWD=$pwd" ielts-platform-mysql-1 mysql -uroot -e "USE ielts_platform; DELETE FROM writing_reviews WHERE id IN ($ids);" 2>$null | Out-Null
            if ($LASTEXITCODE -eq 0) {
                Write-Host ("  已清理 {0} 条验证记录" -f $script:CreatedIds.Count) -ForegroundColor DarkGray
            }
        }
    }
    catch {
        Write-Host '  [WARN] 清理验证记录失败，请手工删 writing_reviews 中本次 reviewId' -ForegroundColor Yellow
    }
}

# ---------- 汇总 ----------
$passed = $script:Checks - $script:Failures
if ($script:Failures -eq 0) {
    Write-Host ("写作批改 e2e：{0}/{0} 全部通过" -f $script:Checks) -ForegroundColor Green
    exit 0
}
Write-Host ("写作批改 e2e：通过 {0}，失败 {1}" -f $passed, $script:Failures) -ForegroundColor Red
exit 1
