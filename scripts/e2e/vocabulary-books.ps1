#Requires -Version 5.1
<#
.SYNOPSIS
    词汇模块「词书选择」端到端验收脚本（V36）。

.DESCRIPTION
    走真实 HTTP（Web 入口 5173 → 网关 → business-api），只做接口级验收，不碰数据库。
    覆盖需求里的边界 A–H 与两条硬约束（用户隔离、刷新恢复）：

      A 没有选词书        -> /entry=NO_BOOK，/study/queue 409 VOCABULARY_BOOK_REQUIRED
      B 选了空词书        -> /entry=BOOK_EMPTY，/study/queue 409 VOCABULARY_BOOK_EMPTY
      C 词书全部学完      -> /entry=ALL_DONE（学完最后一词后自动能到）
      D 只有到期复习      -> mode=REVIEW 可用；没有到期复习时返回 200 + 空列表，不报错、不硬造词
      E 只有新词          -> mode=NEW 只出新词，source=NEW
      F 多本词书          -> 任务范围是所选书并集
      G 切换词书          -> 原书进度不丢、不串
      H 退出再进入        -> 重复读 /entry 不新增学习记录（同一单词只有一行状态）
      用户隔离            -> 另一个学员看不到别人的选择与进度
      计划保存            -> PUT /books/{bookId}/settings 后 /entry 的 plan 跟着变

    脚本会临时新建一本词书 + 一个单词（名字带 e2e 前缀）用于「空词书 / 学完」两个场景，
    结束时按 id 删掉；临时学员邮箱用 e2e+ 前缀，可用 scripts/dev/clean-e2e-data.ps1 清理。

.PARAMETER BaseUrl
    对外入口，默认 http://localhost:5173。

.PARAMETER AdminEmail
    管理员邮箱（必须已存在且为 ADMIN）。

.PARAMETER AdminPassword
    管理员密码。

.EXAMPLE
    pwsh scripts/e2e/vocabulary-books.ps1 -AdminEmail admin@ielts.local -AdminPassword 'AdminDemo!2026'
#>
[CmdletBinding()]
param(
    [string] $BaseUrl = 'http://localhost:5173',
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
        $request['Body'] = [System.Text.Encoding]::UTF8.GetBytes(($Body | ConvertTo-Json -Compress -Depth 8))
    }
    $response = Invoke-WebRequest @request
    if ([string]::IsNullOrWhiteSpace($response.Content)) { return $null }
    return ($response.Content | ConvertFrom-Json)
}

# 返回 HTTP 状态码 + 错误码，用来断言 409/400 这类业务拒绝。
function Invoke-ExpectError {
    param([string] $Method, [string] $Path, [hashtable] $Headers, $Body)
    try {
        Invoke-Json -Method $Method -Path $Path -Headers $Headers -Body $Body | Out-Null
        return @{ Status = 200; Code = '' }
    }
    catch {
        $status = 0
        if ($null -ne $_.Exception.Response) { $status = [int] $_.Exception.Response.StatusCode }
        # PowerShell 7 把错误响应体放在 ErrorDetails.Message；5.1 需要自己读 Stream。
        $raw = ''
        if ($null -ne $_.ErrorDetails -and -not [string]::IsNullOrWhiteSpace($_.ErrorDetails.Message)) {
            $raw = $_.ErrorDetails.Message
        }
        elseif ($null -ne $_.Exception.Response) {
            try {
                $reader = New-Object System.IO.StreamReader($_.Exception.Response.GetResponseStream())
                $raw = $reader.ReadToEnd()
            }
            catch {
                $raw = ''
            }
        }
        $code = ''
        if (-not [string]::IsNullOrWhiteSpace($raw)) {
            try { $code = ($raw | ConvertFrom-Json).error.code } catch { $code = '' }
        }
        return @{ Status = $status; Code = $code }
    }
}

$script:Api = ($BaseUrl.TrimEnd('/')) + '/api/v1'
Write-Host "词汇词书验收：$script:Api" -ForegroundColor Cyan

# ---------- 0. 准备：管理员登录 + 临时词书 ----------
$adminLogin = Invoke-Json -Method Post -Path '/auth/login' -Body @{ email = $AdminEmail; password = $AdminPassword }
$adminHeaders = @{ Authorization = "Bearer $($adminLogin.data.accessToken)" }
Write-Check '管理员登录' ($adminLogin.data.user.role -eq 'ADMIN') "role=$($adminLogin.data.user.role)"

$suffix = [Guid]::NewGuid().ToString('N').Substring(0, 6)
$bookName = "e2e 验收词书 $suffix"
$createdBook = Invoke-Json -Method Post -Path '/admin/vocabulary/books' -Headers $adminHeaders -Body @{
    name        = $bookName
    description = '端到端验收用词书，脚本结束会删掉'
    level       = 'A1'
}
$tempBookId = $createdBook.data.bookId
Write-Check '管理员建空词书' ([bool] $tempBookId) "bookId=$tempBookId"
Write-Check '建书默认适用考试 IELTS' ($createdBook.data.examType -eq 'IELTS') "examType=$($createdBook.data.examType)"

# 适用考试可以显式指定，且学员端按考试筛选能筛到（题库分类不是硬编码在前端的）
$toeflBook = Invoke-Json -Method Post -Path '/admin/vocabulary/books' -Headers $adminHeaders -Body @{
    name        = "e2e TOEFL 词书 $suffix"
    description = '端到端验收用：适用考试筛选'
    examType    = 'TOEFL'
    level       = 'B1'
}
$toeflBookId = $toeflBook.data.bookId
Write-Check '建书可指定适用考试 TOEFL' ($toeflBook.data.examType -eq 'TOEFL') "examType=$($toeflBook.data.examType)"

# ---------- 1. 注册学员 A ----------
$emailA = "e2e+booksa$suffix@example.com"
$passwordA = 'E2eBooks!2026Pass'
Invoke-Json -Method Post -Path '/auth/register' -Body @{ email = $emailA; password = $passwordA; displayName = 'E2E Books A' } | Out-Null
$loginA = Invoke-Json -Method Post -Path '/auth/login' -Body @{ email = $emailA; password = $passwordA }
$headersA = @{ Authorization = "Bearer $($loginA.data.accessToken)" }
Write-Check '学员 A 登录' ([bool] $loginA.data.accessToken) "role=$($loginA.data.user.role)"

# 按适用考试筛选词书：分类来自 vocab_books.exam_type，不是前端硬编码
$toeflCatalog = Invoke-Json -Method Get -Path '/vocabulary/books?examType=TOEFL' -Headers $headersA
Write-Check 'TOEFL 筛选能筛到 TOEFL 词书' (@($toeflCatalog.data.items.bookId) -contains $toeflBookId) "items=$(@($toeflCatalog.data.items).Count)"
Write-Check 'TOEFL 筛选里没有别的考试词书' (@($toeflCatalog.data.items | Where-Object { $_.examType -ne 'TOEFL' }).Count -eq 0)
$ieltsCatalog = Invoke-Json -Method Get -Path '/vocabulary/books?examType=IELTS' -Headers $headersA
Write-Check 'IELTS 筛选不含 TOEFL 词书' (-not (@($ieltsCatalog.data.items.bookId) -contains $toeflBookId)) "items=$(@($ieltsCatalog.data.items).Count)"

# ---------- 2. 情况 A：没有选词书 ----------
$entry = Invoke-Json -Method Get -Path '/vocabulary/entry' -Headers $headersA
Write-Check 'A 未选书 entry=NO_BOOK' ($entry.data.state -eq 'NO_BOOK') "state=$($entry.data.state)"
Write-Check 'A 未选书没有 plan' ($null -eq $entry.data.plan)

$denied = Invoke-ExpectError -Method Get -Path '/vocabulary/study/queue?limit=20' -Headers $headersA
Write-Check 'A 未选书取队列被拒 409' ($denied.Status -eq 409) "HTTP $($denied.Status)"
Write-Check 'A 错误码 VOCABULARY_BOOK_REQUIRED' ($denied.Code -eq 'VOCABULARY_BOOK_REQUIRED') "code=$($denied.Code)"

# ---------- 3. 情况 B：选了空词书 ----------
$selectEmpty = Invoke-Json -Method Put -Path '/vocabulary/books' -Headers $headersA -Body @{
    bookIds      = @($tempBookId)
    activeBookId = $tempBookId
}
Write-Check 'B 选空词书成功' (@($selectEmpty.data.selectedBookIds) -contains $tempBookId) "selected=$(@($selectEmpty.data.selectedBookIds).Count)"

$entry = Invoke-Json -Method Get -Path '/vocabulary/entry' -Headers $headersA
Write-Check 'B entry=BOOK_EMPTY' ($entry.data.state -eq 'BOOK_EMPTY') "state=$($entry.data.state)"

$denied = Invoke-ExpectError -Method Get -Path '/vocabulary/study/queue?limit=20' -Headers $headersA
Write-Check 'B 空词书取队列被拒 409' ($denied.Status -eq 409) "HTTP $($denied.Status)"
Write-Check 'B 错误码 VOCABULARY_BOOK_EMPTY' ($denied.Code -eq 'VOCABULARY_BOOK_EMPTY') "code=$($denied.Code)"

# ---------- 4. 给临时词书加一个词，情况 E：只有新词 ----------
$createdWord = Invoke-Json -Method Post -Path '/admin/vocabulary' -Headers $adminHeaders -Body @{
    word           = "e2etoken$suffix"
    phonetic       = '/ˈiːtəʊ/'
    partOfSpeech   = 'n.'
    meaningCn      = '验收占位词'
    meaningEn      = 'a placeholder word for acceptance'
    exampleSentence = 'This is an e2etoken for acceptance.'
    exampleTranslation = '这是一个验收占位词。'
    level          = 'A1'
    bookIds        = @($tempBookId)
}
$tempWordId = $createdWord.data.wordId
Write-Check '管理员建词并入书' ([bool] $tempWordId) "wordId=$tempWordId"

$entry = Invoke-Json -Method Get -Path '/vocabulary/entry' -Headers $headersA
Write-Check 'E 有词后 entry=READY' ($entry.data.state -eq 'READY') "state=$($entry.data.state) newWords=$($entry.data.available.newWords)"
Write-Check 'E 可用新词=1' ($entry.data.available.newWords -eq 1) "newWords=$($entry.data.available.newWords)"
Write-Check 'E 今日没有到期复习' ($entry.data.available.dueReviews -eq 0) "dueReviews=$($entry.data.available.dueReviews)"

# 计划保存：新词上限改 30（合法区间 5–200），重新读 entry 必须变。
$plan = Invoke-Json -Method Put -Path "/vocabulary/books/$tempBookId/settings" -Headers $headersA -Body @{ newPerDay = 30 }
Write-Check '学习计划保存成功' ($plan.data.newPerDay -eq 30) "newPerDay=$($plan.data.newPerDay)"
$entry = Invoke-Json -Method Get -Path '/vocabulary/entry' -Headers $headersA
Write-Check 'H 计划在重新进入后仍生效' ($entry.data.plan.newPerDay -eq 30) "newPerDay=$($entry.data.plan.newPerDay)"

# 非法计划必须被后端拒绝（前端校验不能替代后端校验）。
$badPlan = Invoke-ExpectError -Method Put -Path "/vocabulary/books/$tempBookId/settings" -Headers $headersA -Body @{ newPerDay = 500 }
Write-Check '计划越界被拒 400' ($badPlan.Status -eq 400) "HTTP $($badPlan.Status)"
Write-Check '计划越界错误码 PLAN_INVALID' ($badPlan.Code -eq 'VOCABULARY_PLAN_INVALID') "code=$($badPlan.Code)"

$queueNew = Invoke-Json -Method Get -Path '/vocabulary/study/queue?limit=20&mode=NEW' -Headers $headersA
Write-Check 'E mode=NEW 只出新词' ($queueNew.data.source -eq 'NEW' -and @($queueNew.data.items).Count -eq 1) "source=$($queueNew.data.source) items=$(@($queueNew.data.items).Count)"
Write-Check 'E 配额字段齐全' ($null -ne $queueNew.data.dailyNewLimit -and $null -ne $queueNew.data.dailyReviewLimit -and $null -ne $queueNew.data.newDoneToday) "new=$($queueNew.data.newDoneToday)/$($queueNew.data.dailyNewLimit) review=$($queueNew.data.reviewDoneToday)/$($queueNew.data.dailyReviewLimit)"

# ---------- 5. 情况 D：没有到期复习时，复习入口不报错也不硬造词 ----------
$queueReview = Invoke-Json -Method Get -Path '/vocabulary/study/queue?limit=20&mode=REVIEW' -Headers $headersA
Write-Check 'D mode=REVIEW 可用且不混新词' ($queueReview.data.source -eq 'REVIEW' -and @($queueReview.data.items).Count -eq 0) "source=$($queueReview.data.source) items=$(@($queueReview.data.items).Count)"

# ---------- 6. 作答一次，情况 C：学完这本书 ----------
$answer = Invoke-Json -Method Post -Path '/vocabulary/study/answer' -Headers $headersA -Body @{
    wordId = $tempWordId
    rating = 'GOOD'
    mode   = 'MEANING_CHOICE'
}
Write-Check '作答成功' ([bool] $answer.data.state) "state=$($answer.data.state)"

$entry = Invoke-Json -Method Get -Path '/vocabulary/entry' -Headers $headersA
Write-Check 'C 学完后 entry=ALL_DONE' ($entry.data.state -eq 'ALL_DONE') "state=$($entry.data.state) new=$($entry.data.available.newWords) due=$($entry.data.available.dueReviews)"
Write-Check 'C 已学数量=1' ($entry.data.totals.learned -eq 1) "learned=$($entry.data.totals.learned)"

# ---------- 7. 情况 F：多本词书 ----------
$catalog = Invoke-Json -Method Get -Path '/vocabulary/books' -Headers $headersA
$presetBook = @($catalog.data.items | Where-Object { $_.preset -and $_.totalWords -gt 1000 } | Select-Object -First 1)
Write-Check '词书目录可读' (@($catalog.data.items).Count -ge 2) "返回 $(@($catalog.data.items).Count) 本"

if ($presetBook.Count -eq 1) {
    $presetId = $presetBook[0].bookId
    $multi = Invoke-Json -Method Put -Path '/vocabulary/books' -Headers $headersA -Body @{
        bookIds      = @($presetId, $tempBookId)
        activeBookId = $presetId
    }
    Write-Check 'F 多选两本书成功' (@($multi.data.selectedBookIds).Count -eq 2) "selected=$(@($multi.data.selectedBookIds).Count)"
    $entry = Invoke-Json -Method Get -Path '/vocabulary/entry' -Headers $headersA
    Write-Check 'F 任务范围是并集（大书还有新词）' ($entry.data.state -eq 'READY' -and $entry.data.available.newWords -gt 1) "state=$($entry.data.state) newWords=$($entry.data.available.newWords)"

    # ---------- 8. 情况 G：切换/取消词书不污染历史 ----------
    $onlyTemp = Invoke-Json -Method Put -Path '/vocabulary/books' -Headers $headersA -Body @{
        bookIds      = @($tempBookId)
        activeBookId = $tempBookId
    }
    $tempItems = @($onlyTemp.data.items | Where-Object { $_.bookId -eq $tempBookId })
    Write-Host ("  [info] G 词书目录共 {0} 本，其中本书 {1} 本" -f @($onlyTemp.data.items).Count, $tempItems.Count) -ForegroundColor DarkGray
    Write-Check 'G 取消另一本书后原书进度保留' ($tempItems.Count -eq 1 -and $tempItems[0].learned -eq 1) "learned=$(if ($tempItems.Count -eq 1) { $tempItems[0].learned } else { 'n/a' })"
    Write-Check 'G 取消后只剩一本书' (@($onlyTemp.data.selectedBookIds).Count -eq 1) "selected=$(@($onlyTemp.data.selectedBookIds).Count)"

    # ---------- 9. 情况 H：退出再进入，不重复建学习记录 ----------
    $first = Invoke-Json -Method Get -Path '/vocabulary/entry' -Headers $headersA
    Start-Sleep -Milliseconds 300
    $again = Invoke-Json -Method Get -Path '/vocabulary/entry' -Headers $headersA
    Write-Check 'H 重复进入状态一致' ($first.data.state -eq $again.data.state -and $first.data.totals.learned -eq $again.data.totals.learned) "state=$($again.data.state) learned=$($again.data.totals.learned)"

    # ---------- 10. 用户隔离：学员 B 看不到 A 的选择与进度 ----------
    $emailB = "e2e+booksb$suffix@example.com"
    $passwordB = 'E2eBooks!2026Pass'
    Invoke-Json -Method Post -Path '/auth/register' -Body @{ email = $emailB; password = $passwordB; displayName = 'E2E Books B' } | Out-Null
    $loginB = Invoke-Json -Method Post -Path '/auth/login' -Body @{ email = $emailB; password = $passwordB }
    $headersB = @{ Authorization = "Bearer $($loginB.data.accessToken)" }

    $entryB = Invoke-Json -Method Get -Path '/vocabulary/entry' -Headers $headersB
    Write-Check '隔离 B 没有继承 A 的词书' ($entryB.data.state -eq 'NO_BOOK' -and @($entryB.data.selectedBookIds).Count -eq 0) "state=$($entryB.data.state)"
    Write-Check '隔离 B 已学数为 0' ($entryB.data.totals.learned -eq 0) "learned=$($entryB.data.totals.learned)"

    $deniedB = Invoke-ExpectError -Method Get -Path '/vocabulary/study/queue?limit=20' -Headers $headersB
    Write-Check '隔离 B 取队列同样 409' ($deniedB.Status -eq 409 -and $deniedB.Code -eq 'VOCABULARY_BOOK_REQUIRED') "HTTP $($deniedB.Status) code=$($deniedB.Code)"

    $statsB = Invoke-Json -Method Get -Path '/vocabulary/stats' -Headers $headersB
    Write-Check '隔离 B 统计为 0' ($statsB.data.learned -eq 0) "learned=$($statsB.data.learned)"

    # B 选同一本书，看得到书但不该看到 A 的进度。
    $selectB = Invoke-Json -Method Put -Path '/vocabulary/books' -Headers $headersB -Body @{
        bookIds      = @($tempBookId)
        activeBookId = $tempBookId
    }
    $itemsB = @($selectB.data.items | Where-Object { $_.bookId -eq $tempBookId })
    Write-Check '隔离 B 看到同一本书但进度是 0' ($itemsB.Count -eq 1 -and $itemsB[0].learned -eq 0) "learned=$(if ($itemsB.Count -eq 1) { $itemsB[0].learned } else { 'n/a' })"
    Invoke-Json -Method Put -Path '/vocabulary/books' -Headers $headersB -Body @{ bookIds = @() } | Out-Null
}

# ---------- 11. T71 学员自建词书 ----------
# 自建书是学员私有资产：只有 owner 能改名/加词/删除，别人的目录里根本不出现。
$myBookName = "e2e 我的词书 $suffix"
$myBook = Invoke-Json -Method Post -Path '/vocabulary/custom-books' -Headers $headersA -Body @{
    name        = $myBookName
    description = 'e2e 自建词书'
    level       = 'A1'
    examType    = 'IELTS'
}
$myBookItem = @($myBook.data.items | Where-Object { $_.name -eq $myBookName })
$myBookId = if ($myBookItem.Count -eq 1) { $myBookItem[0].bookId } else { $null }
Write-Check 'T71 建自建词书成功' ([bool] $myBookId) "bookId=$myBookId"
Write-Check 'T71 自建书 editable=true' ($myBookItem.Count -eq 1 -and $myBookItem[0].editable -eq $true) "editable=$(if ($myBookItem.Count -eq 1) { $myBookItem[0].editable } else { 'n/a' })"
Write-Check 'T71 自建书初始词数 0' ($myBookItem.Count -eq 1 -and $myBookItem[0].totalWords -eq 0) "totalWords=$(if ($myBookItem.Count -eq 1) { $myBookItem[0].totalWords } else { 'n/a' })"

$platformItem = @($myBook.data.items | Where-Object { $_.preset -eq $true } | Select-Object -First 1)
Write-Check 'T71 平台词书 editable=false' ($platformItem.Count -eq 1 -and $platformItem[0].editable -eq $false) "editable=$(if ($platformItem.Count -eq 1) { $platformItem[0].editable } else { 'n/a' })"

$dupName = Invoke-ExpectError -Method Post -Path '/vocabulary/custom-books' -Headers $headersA -Body @{ name = $myBookName }
Write-Check 'T71 重名 409' ($dupName.Status -eq 409) "HTTP $($dupName.Status)"
Write-Check 'T71 重名错误码 NAME_TAKEN' ($dupName.Code -eq 'VOCABULARY_CUSTOM_BOOK_NAME_TAKEN') "code=$($dupName.Code)"

$emptyName = Invoke-ExpectError -Method Post -Path '/vocabulary/custom-books' -Headers $headersA -Body @{ name = '   ' }
Write-Check 'T71 空名 400' ($emptyName.Status -eq 400) "HTTP $($emptyName.Status)"
Write-Check 'T71 空名错误码 INVALID' ($emptyName.Code -eq 'VOCABULARY_CUSTOM_BOOK_INVALID') "code=$($emptyName.Code)"

# 从平台词库挑词加进自建书（加词只能来自真实存在的 wordId）。
$library = Invoke-Json -Method Get -Path "/vocabulary/library?keyword=e2etoken$suffix&page=0&size=20" -Headers $headersA
$pickedWordIds = @($library.data.items | ForEach-Object { $_.wordId })
Write-Check 'T71 词库能搜到待挑的词' ($pickedWordIds.Count -ge 1) "found=$($pickedWordIds.Count)"

$added = Invoke-Json -Method Post -Path "/vocabulary/custom-books/$myBookId/words" -Headers $headersA -Body @{ wordIds = $pickedWordIds }
$addedItem = @($added.data.items | Where-Object { $_.bookId -eq $myBookId })
Write-Check 'T71 加词后 totalWords=1' ($addedItem.Count -eq 1 -and $addedItem[0].totalWords -eq 1) "totalWords=$(if ($addedItem.Count -eq 1) { $addedItem[0].totalWords } else { 'n/a' })"

$badWords = Invoke-ExpectError -Method Post -Path "/vocabulary/custom-books/$myBookId/words" -Headers $headersA -Body @{ wordIds = @('00000000-0000-4000-8000-0000000000ff') }
Write-Check 'T71 全是无效词 400' ($badWords.Status -eq 400) "HTTP $($badWords.Status)"
Write-Check 'T71 无效词错误码 INVALID' ($badWords.Code -eq 'VOCABULARY_CUSTOM_BOOK_INVALID') "code=$($badWords.Code)"

$wordList = Invoke-Json -Method Get -Path "/vocabulary/custom-books/$myBookId/words?limit=50" -Headers $headersA
Write-Check 'T71 书内词表返回 1 条' (@($wordList.data.items).Count -eq 1 -and $wordList.data.total -eq 1) "items=$(@($wordList.data.items).Count) total=$($wordList.data.total)"
Write-Check 'T71 词表字段可直接渲染' (@($wordList.data.items)[0].word -and @($wordList.data.items)[0].meaningCn) "word=$(@($wordList.data.items)[0].word)"

$noHit = Invoke-Json -Method Get -Path "/vocabulary/custom-books/$myBookId/words?keyword=zzzznotfound" -Headers $headersA
Write-Check 'T71 词表关键词过滤生效' (@($noHit.data.items).Count -eq 0) "items=$(@($noHit.data.items).Count)"

$renamedName = "e2e 改名后 $suffix"
$renamed = Invoke-Json -Method Patch -Path "/vocabulary/custom-books/$myBookId" -Headers $headersA -Body @{ name = $renamedName }
$renamedItem = @($renamed.data.items | Where-Object { $_.bookId -eq $myBookId })
Write-Check 'T71 改名成功' ($renamedItem.Count -eq 1 -and $renamedItem[0].name -eq $renamedName) "name=$(if ($renamedItem.Count -eq 1) { $renamedItem[0].name } else { 'n/a' })"
Write-Check 'T71 改名后词数不变' ($renamedItem.Count -eq 1 -and $renamedItem[0].totalWords -eq 1) "totalWords=$(if ($renamedItem.Count -eq 1) { $renamedItem[0].totalWords } else { 'n/a' })"

$removed = Invoke-Json -Method Delete -Path "/vocabulary/custom-books/$myBookId/words/$($pickedWordIds[0])" -Headers $headersA
$removedItem = @($removed.data.items | Where-Object { $_.bookId -eq $myBookId })
Write-Check 'T71 移词后 totalWords=0' ($removedItem.Count -eq 1 -and $removedItem[0].totalWords -eq 0) "totalWords=$(if ($removedItem.Count -eq 1) { $removedItem[0].totalWords } else { 'n/a' })"

# 自建书是私有的：别的学员目录里看不到，也删不掉。
$emailC = "e2e+booksc$suffix@example.com"
$passwordC = 'E2eBooks!2026Pass'
Invoke-Json -Method Post -Path '/auth/register' -Body @{ email = $emailC; password = $passwordC; displayName = 'E2E Books C' } | Out-Null
$loginC = Invoke-Json -Method Post -Path '/auth/login' -Body @{ email = $emailC; password = $passwordC }
$headersC = @{ Authorization = "Bearer $($loginC.data.accessToken)" }
$catalogC = Invoke-Json -Method Get -Path '/vocabulary/books' -Headers $headersC
Write-Check 'T71 隔离 C 看不到 A 的自建书' (-not (@($catalogC.data.items.bookId) -contains $myBookId)) "items=$(@($catalogC.data.items).Count)"

$deniedDel = Invoke-ExpectError -Method Delete -Path "/vocabulary/custom-books/$myBookId" -Headers $headersC
Write-Check 'T71 隔离 C 删 A 的书 404' ($deniedDel.Status -eq 404 -and $deniedDel.Code -eq 'VOCABULARY_CUSTOM_BOOK_NOT_FOUND') "HTTP $($deniedDel.Status) code=$($deniedDel.Code)"

$deniedWords = Invoke-ExpectError -Method Get -Path "/vocabulary/custom-books/$myBookId/words" -Headers $headersC
Write-Check 'T71 隔离 C 读 A 的书词表 404' ($deniedWords.Status -eq 404) "HTTP $($deniedWords.Status)"

# 角色边界：管理员/非 owner 走不了学员自建书接口。
$adminDenied = Invoke-ExpectError -Method Post -Path '/vocabulary/custom-books' -Headers $adminHeaders -Body @{ name = "e2e 管理员不该建 $suffix" }
Write-Check 'T71 管理员建自建书 403' ($adminDenied.Status -eq 403) "HTTP $($adminDenied.Status)"

# 平台词书不能通过自建书接口改删（不是自己建的）。
$deniedPlatform = Invoke-ExpectError -Method Delete -Path "/vocabulary/custom-books/$tempBookId" -Headers $headersA
Write-Check 'T71 平台词书不可被删除 404' ($deniedPlatform.Status -eq 404) "HTTP $($deniedPlatform.Status)"

$deleted = Invoke-Json -Method Delete -Path "/vocabulary/custom-books/$myBookId" -Headers $headersA
Write-Check 'T71 删除自建书后目录里消失' (-not (@($deleted.data.items.bookId) -contains $myBookId)) "items=$(@($deleted.data.items).Count)"

# ---------- 11.5 T72：取消选择是软删除，重选后计划数字不回落 ----------
$beforeCancel = Invoke-Json -Method Get -Path '/vocabulary/books' -Headers $headersA
$tempItemBefore = @($beforeCancel.data.items | Where-Object { $_.bookId -eq $tempBookId })
Write-Check 'T72 取消前这本书计划是 30' ($tempItemBefore.Count -eq 1 -and $tempItemBefore[0].newPerDay -eq 30) "newPerDay=$(if ($tempItemBefore.Count -eq 1) { $tempItemBefore[0].newPerDay } else { 'n/a' })"

# 单本取消（走 DELETE /vocabulary/books/{id}）
$afterCancel = Invoke-Json -Method Delete -Path "/vocabulary/books/$tempBookId" -Headers $headersA
$tempItemAfter = @($afterCancel.data.items | Where-Object { $_.bookId -eq $tempBookId })
Write-Check 'T72 取消后这本书不再算已选' ($tempItemAfter.Count -eq 1 -and $tempItemAfter[0].selected -eq $false) "selected=$(if ($tempItemAfter.Count -eq 1) { $tempItemAfter[0].selected } else { 'n/a' })"

# 重选：计划行仍在，只是 deselected_at 非空，必须复用 30 而不是回落 15
$reselect = Invoke-Json -Method Put -Path '/vocabulary/books' -Headers $headersA -Body @{ bookIds = @($tempBookId) } | Out-Null
$entryReselect = Invoke-Json -Method Get -Path '/vocabulary/entry' -Headers $headersA
Write-Check 'T72 重选后计划数字保持 30（不回落默认 15）' ($entryReselect.data.plan.newPerDay -eq 30) "newPerDay=$($entryReselect.data.plan.newPerDay)"

# ---------- 12. 清理 ----------
Invoke-Json -Method Put -Path '/vocabulary/books' -Headers $headersA -Body @{ bookIds = @() } | Out-Null
$entry = Invoke-Json -Method Get -Path '/vocabulary/entry' -Headers $headersA
Write-Check '取消全部词书回到 NO_BOOK' ($entry.data.state -eq 'NO_BOOK') "state=$($entry.data.state)"

if ($tempWordId) { Invoke-Json -Method Delete -Path "/admin/vocabulary/$tempWordId" -Headers $adminHeaders | Out-Null }
if ($tempBookId) { Invoke-Json -Method Delete -Path "/admin/vocabulary/books/$tempBookId" -Headers $adminHeaders | Out-Null }
if ($toeflBookId) { Invoke-Json -Method Delete -Path "/admin/vocabulary/books/$toeflBookId" -Headers $adminHeaders | Out-Null }
Write-Check '临时词书与单词已删除' $true "book=$tempBookId toeflBook=$toeflBookId"

Write-Host ''
if ($script:Failures -eq 0) {
    Write-Host ("全部通过：{0} 项检查" -f $script:Checks) -ForegroundColor Green
    exit 0
}
Write-Host ("失败 {0} / {1} 项" -f $script:Failures, $script:Checks) -ForegroundColor Red
exit 1
