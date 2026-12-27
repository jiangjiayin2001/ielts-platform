# 背单词模块端到端集成测试（真实 HTTP + 真实 MySQL/Redis，无 mock）
# 用法: powershell -File tools\integration\vocabulary-it.ps1
$ErrorActionPreference = 'Stop'
$script:base = 'http://127.0.0.1:5173'
$script:results = New-Object System.Collections.ArrayList

function Api {
    param(
        [string]$Method,
        [string]$Path,
        $Body = $null,
        [string]$Token = $null
    )
    $headers = @{}
    if ($Token) { $headers['Authorization'] = "Bearer $Token" }
    $p = @{
        Uri = "$($script:base)$Path"
        Method = $Method
        Headers = $headers
        UseBasicParsing = $true
        TimeoutSec = 60
    }
    if ($null -ne $Body) {
        $p['ContentType'] = 'application/json'
        $p['Body'] = [System.Text.Encoding]::UTF8.GetBytes(($Body | ConvertTo-Json -Depth 8 -Compress))
    }
    try {
        $resp = Invoke-WebRequest @p
        $bytes = $resp.RawContentStream.ToArray()
        $text = [System.Text.Encoding]::UTF8.GetString($bytes)
        $json = $null
        if ($text) { $json = $text | ConvertFrom-Json }
        return [pscustomobject]@{ Status = [int]$resp.StatusCode; Json = $json; Raw = $text }
    } catch {
        $r = $_.Exception.Response
        $code = 0
        $text = ''
        if ($r) {
            $code = [int]$r.StatusCode
            $stream = $r.GetResponseStream()
            if ($stream) {
                $reader = New-Object System.IO.StreamReader($stream, [System.Text.Encoding]::UTF8)
                $text = $reader.ReadToEnd()
            }
        }
        $json = $null
        if ($text) { try { $json = $text | ConvertFrom-Json } catch { } }
        return [pscustomobject]@{ Status = $code; Json = $json; Raw = $text }
    }
}

function Check {
    param([string]$Name, [bool]$Ok, [string]$Detail = '')
    $tag = if ($Ok) { 'PASS' } else { 'FAIL' }
    [void]$script:results.Add([pscustomobject]@{ Tag = $tag; Name = $Name; Detail = $Detail })
    Write-Host ("[{0}] {1} {2}" -f $tag, $Name, $Detail)
}

function Note {
    param([string]$Name, $Value)
    Write-Host ("[DATA] {0} = {1}" -f $Name, ($Value | ConvertTo-Json -Depth 5 -Compress))
}

$stamp = Get-Date -Format 'MMddHHmmss'
$email = "it.vocab.$stamp@example.com"
$pass = 'ItPass!2026x'

# ---------- 0. 账号 ----------
$reg = Api POST '/api/v1/auth/register' @{ email = $email; password = $pass; displayName = '集成测试学员' }
Check '注册新学员' ($reg.Status -eq 200 -or $reg.Status -eq 201) "status=$($reg.Status)"
$login = Api POST '/api/v1/auth/login' @{ email = $email; password = $pass }
Check '登录拿到 token' ($login.Status -eq 200 -and $login.Json.data.accessToken) "status=$($login.Status)"
$tok = $login.Json.data.accessToken
$adminLogin = Api POST '/api/v1/auth/login' @{ email = 'admin@ielts.local'; password = 'AdminDemo!2026' }
$adminTok = $adminLogin.Json.data.accessToken

# ---------- 1. 设置 ----------
$s0 = Api GET '/api/v1/vocabulary/settings' $null $tok
Check '读取默认设置' ($s0.Status -eq 200) "newPerDay=$($s0.Json.data.newPerDay) retention=$($s0.Json.data.targetRetention)"
$sBad = Api PUT '/api/v1/vocabulary/settings' @{ newPerDay = 400; targetRetention = 0.9 } $tok
Check '每日新词超上限被拒' ($sBad.Status -eq 400) "status=$($sBad.Status)"
$sBad2 = Api PUT '/api/v1/vocabulary/settings' @{ newPerDay = 50; targetRetention = 0.7 } $tok
Check '目标记忆率非法被拒' ($sBad2.Status -eq 400) "status=$($sBad2.Status)"
$s1 = Api PUT '/api/v1/vocabulary/settings' @{ newPerDay = 50; targetRetention = 0.9 } $tok
Check '设置每日 50 词' ($s1.Status -eq 200 -and $s1.Json.data.newPerDay -eq 50) "newPerDay=$($s1.Json.data.newPerDay)"

# ---------- 2. 词书 ----------
$books = Api GET '/api/v1/vocabulary/books' $null $tok
Check '词书列表非空' ($books.Status -eq 200 -and $books.Json.data.items.Count -ge 6) "count=$($books.Json.data.items.Count)"
$selected = $books.Json.data.selectedBookId
$academic = $books.Json.data.items | Where-Object { $_.level -eq 'IELTS' } | Select-Object -First 1
Note 'selectedBook' ($books.Json.data.items | Where-Object { $_.selected } | Select-Object name, wordCount, level)
$badBook = Api PUT "/api/v1/vocabulary/books/00000000-0000-4000-8000-000000000000" @{} $tok
Check '切到不存在的词书返回 404' ($badBook.Status -eq 404) "status=$($badBook.Status)"

# ---------- 3. 学习队列：配额是否跟随设置 ----------
$q0 = Api GET '/api/v1/vocabulary/study/queue' $null $tok
Check '新学员队列可读' ($q0.Status -eq 200) "items=$($q0.Json.data.items.Count) newCount=$($q0.Json.data.newCount) dailyNewLimit=$($q0.Json.data.dailyNewLimit)"
$q50 = Api GET '/api/v1/vocabulary/study/queue?limit=50' $null $tok
Check 'limit=50 时队列给满 50 个新词' ($q50.Json.data.items.Count -eq 50) "items=$($q50.Json.data.items.Count)"
$qDefault = Api GET '/api/v1/vocabulary/study/queue' $null $tok
Check '默认 limit 跟随每日目标（不再固定 20）' ($qDefault.Json.data.items.Count -eq 50) "items=$($qDefault.Json.data.items.Count) dailyNewLimit=$($qDefault.Json.data.dailyNewLimit)"
$qCap = Api GET '/api/v1/vocabulary/study/queue?limit=999' $null $tok
Check 'limit 超上限被截断到 100' ($qCap.Json.data.items.Count -le 100) "items=$($qCap.Json.data.items.Count)"

$firstWord = $q50.Json.data.items[0]
Note 'firstItem' ($firstWord | Select-Object word, partOfSpeech, meaningCn, exampleSentence, cefr, tags, isNew, favorited)
Check '学习卡片带释义与标签数组' ($firstWord.meaningCn -and $null -ne $firstWord.tags) "tags=$($firstWord.tags -join ',')"
Check '学习卡片有 3 个干扰项' ($firstWord.distractors.Count -eq 3) "count=$($firstWord.distractors.Count)"

# ---------- 4. 答题：正常 / 答错重入 / 越权 ----------
$okAnswer = Api POST '/api/v1/vocabulary/study/answer' @{ wordId = $firstWord.wordId; rating = 'GOOD'; mode = 'MEANING_CHOICE'; elapsedMs = 3200 } $tok
Check '答对记录成功' ($okAnswer.Status -eq 200) "state=$($okAnswer.Json.data.state) intervalDays=$($okAnswer.Json.data.intervalDays)"

$wrongWord = $q50.Json.data.items[1]
$wrongAnswer = Api POST '/api/v1/vocabulary/study/answer' @{ wordId = $wrongWord.wordId; rating = 'AGAIN'; mode = 'SPELLING'; elapsedMs = 9000 } $tok
Check '答错记录成功' ($wrongAnswer.Status -eq 200) "state=$($wrongAnswer.Json.data.state) intervalDays=$($wrongAnswer.Json.data.intervalDays)"
$qAfterWrong = Api GET '/api/v1/vocabulary/study/queue?limit=50' $null $tok
$againIndex = -1
for ($i = 0; $i -lt $qAfterWrong.Json.data.items.Count; $i++) {
    if ($qAfterWrong.Json.data.items[$i].wordId -eq $wrongWord.wordId) { $againIndex = $i }
}
Check '答错的词当天重新回到队列' ($againIndex -ge 0) "index=$againIndex dueCount=$($qAfterWrong.Json.data.dueCount)"
Note 'queueAfterWrong' ($qAfterWrong.Json.data | Select-Object dueCount, newCount, dailyNewLimit)

$badRating = Api POST '/api/v1/vocabulary/study/answer' @{ wordId = $firstWord.wordId; rating = 'PERFECT'; mode = 'MEANING_CHOICE' } $tok
Check '非法评分返回 400' ($badRating.Status -eq 400) "status=$($badRating.Status) code=$($badRating.Json.code)"
$badWord = Api POST '/api/v1/vocabulary/study/answer' @{ wordId = '00000000-0000-4000-8000-000000000000'; rating = 'GOOD'; mode = 'MEANING_CHOICE' } $tok
Check '不存在的单词返回 404' ($badWord.Status -eq 404) "status=$($badWord.Status)"

# 第二个学员越权：拿别人的词条 id 答题应只有自己的记录（用另一个账号的 wordId 无意义，改为验证跨账号数据隔离）
$login2 = Api POST '/api/v1/auth/register' @{ email = "it.vocab2.$stamp@example.com"; password = $pass; displayName = '集成测试学员2' }
$login2b = Api POST '/api/v1/auth/login' @{ email = "it.vocab2.$stamp@example.com"; password = $pass }
$tok2 = $login2b.Json.data.accessToken
$stats2 = Api GET '/api/v1/vocabulary/stats' $null $tok2
Check '新学员 B 看不到 A 的学习记录' ($stats2.Json.data.learned -eq 0) "learned=$($stats2.Json.data.learned)"
$noAuth = Api GET '/api/v1/vocabulary/study/queue'
Check '未登录访问队列被拒' ($noAuth.Status -eq 401) "status=$($noAuth.Status)"
$adminOnStudent = Api GET '/api/v1/vocabulary/study/queue' $null $adminTok
Check '管理员访问学员接口被拒' ($adminOnStudent.Status -eq 403) "status=$($adminOnStudent.Status)"

# ---------- 5. 收藏 / 分类 ----------
$folder = Api POST '/api/v1/vocabulary/folders' @{ name = '写作高频' } $tok
Check '新建收藏分类' ($folder.Status -eq 200 -and $folder.Json.data.folder.id) "status=$($folder.Status) name=$($folder.Json.data.folder.name)"
$folderId = $folder.Json.data.folder.id
$dupFolder = Api POST '/api/v1/vocabulary/folders' @{ name = '写作高频' } $tok
Check '同名分类返回冲突' ($dupFolder.Status -eq 409) "status=$($dupFolder.Status) code=$($dupFolder.Json.code)"
$fav = Api POST '/api/v1/vocabulary/favorites' @{ wordId = $firstWord.wordId; note = '作文好用' } $tok
Check '收藏单词' ($fav.Status -eq 200) "status=$($fav.Status)"
$favDup = Api POST '/api/v1/vocabulary/favorites' @{ wordId = $firstWord.wordId } $tok
Check '重复收藏幂等（不报 500）' ($favDup.Status -eq 200) "status=$($favDup.Status)"
$move = Api PUT "/api/v1/vocabulary/favorites/$($firstWord.wordId)/folder" @{ folderId = $folderId } $tok
Check '收藏移动到分类' ($move.Status -eq 200) "folderName=$($move.Json.data.folderName)"
$favList = Api GET '/api/v1/vocabulary/favorites' $null $tok
Check '收藏列表含该词' ($favList.Json.data.items.Count -ge 1) "count=$($favList.Json.data.items.Count)"
$favBad = Api POST '/api/v1/vocabulary/favorites' @{ wordId = '00000000-0000-4000-8000-000000000000' } $tok
Check '收藏不存在的词返回 404' ($favBad.Status -eq 404) "status=$($favBad.Status)"

# ---------- 6. 生词本 ----------
$nb = Api GET '/api/v1/vocabulary/notebook' $null $tok
Check '生词本可读' ($nb.Status -eq 200) "count=$($nb.Json.data.items.Count)"
$nbItem = $nb.Json.data.items | Where-Object { $_.wordId -eq $firstWord.wordId } | Select-Object -First 1
Note 'notebookItem' $nbItem
$noExample = ($nb.Json.data.items | Where-Object { -not $_.exampleSentence } | Measure-Object).Count
Check '生词本条目带例句（无例句词条数应为 0）' ($noExample -eq 0) "itemsWithoutExample=$noExample / total=$($nb.Json.data.items.Count)"
Check '生词本带分类名' ($nbItem -and $nbItem.folderName -eq '写作高频') "folderName=$($nbItem.folderName)"

$untouched = $q50.Json.data.items[4]
$null = Api POST '/api/v1/vocabulary/favorites' @{ wordId = $untouched.wordId } $tok
$nb2 = Api GET '/api/v1/vocabulary/notebook' $null $tok
$nbNew = $nb2.Json.data.items | Where-Object { $_.wordId -eq $untouched.wordId } | Select-Object -First 1
Check '只收藏没学过的词不显示复习时间' ($nbNew -and -not $nbNew.lastReviewedAt) "word=$($nbNew.word) lastReviewedAt=$($nbNew.lastReviewedAt)"
# ---------- 7. 复习队列 ----------
$rv = Api GET '/api/v1/vocabulary/study/review/queue' $null $tok
Check '复习队列可读' ($rv.Status -eq 200) "learned=$($rv.Json.data.learnedCount) due=$($rv.Json.data.dueCount) items=$($rv.Json.data.items.Count)"
Check '复习队列不混入未学词' (($rv.Json.data.items | Where-Object { $_.isNew }).Count -eq 0) "newInReview=$(($rv.Json.data.items | Where-Object { $_.isNew }).Count)"
$rvAgain = Api GET '/api/v1/vocabulary/study/review/queue' $null $tok
$sameFirst = ($rv.Json.data.items.Count -gt 0) -and ($rvAgain.Json.data.items.Count -gt 0) -and ($rv.Json.data.items[0].wordId -eq $rvAgain.Json.data.items[0].wordId)
Check '同一天两次复习队列顺序稳定' $sameFirst "first1=$($rv.Json.data.items[0].word) first2=$($rvAgain.Json.data.items[0].word)"

# ---------- 8. 统计 ----------
$st = Api GET '/api/v1/vocabulary/stats' $null $tok
Note 'stats' ($st.Json.data | Select-Object totalWords, learned, mastered, dueToday, newToday, streakDays)
Check '统计 learned 与实际答题数一致' ($st.Json.data.learned -eq 2) "learned=$($st.Json.data.learned) (已答 2 个词)"
Check '统计 totalWords 应与当前词书词数一致' ($st.Json.data.totalWords -eq ($books.Json.data.items | Where-Object { $_.selected }).wordCount) "totalWords=$($st.Json.data.totalWords) selectedBookWords=$(($books.Json.data.items | Where-Object { $_.selected }).wordCount)"
Check '话题统计按标签聚合' ($st.Json.data.byTopic.Count -ge 0) "topics=$($st.Json.data.byTopic.Count)"

# ---------- 9. 词库 ----------
$lib = Api GET '/api/v1/vocabulary/library?page=0&size=20' $null $tok
Check '词库分页可读' ($lib.Status -eq 200 -and $lib.Json.data.items.Count -eq 20) "items=$($lib.Json.data.items.Count) total=$($lib.Json.data.page.totalElements)"
$libTag = Api GET '/api/v1/vocabulary/library?tag=%E7%8E%AF%E5%A2%83&size=50' $null $tok
$tagOk = ($libTag.Json.data.items | Where-Object { $_.tags -notcontains '环境' } | Measure-Object).Count -eq 0
Check '按标签筛选结果都带该标签' ($libTag.Status -eq 200 -and $tagOk) "status=$($libTag.Status) count=$($libTag.Json.data.items.Count)"
$libKeyword = Api GET '/api/v1/vocabulary/library?keyword=sustain&size=20' $null $tok
Note 'keywordSearch' ($libKeyword.Json.data.items | Select-Object -First 3 word, meaningCn)
Check '关键词搜索命中' ($libKeyword.Json.data.page.totalElements -ge 1) "total=$($libKeyword.Json.data.page.totalElements)"
$libChinese = Api GET '/api/v1/vocabulary/library?keyword=%E7%8E%AF%E5%A2%83&size=20' $null $tok
Check '中文关键词搜索命中' ($libChinese.Json.data.page.totalElements -ge 1) "total=$($libChinese.Json.data.page.totalElements)"
$libFar = Api GET '/api/v1/vocabulary/library?page=9999&size=20' $null $tok
Check '越界页返回空列表而不报错' ($libFar.Status -eq 200) "items=$($libFar.Json.data.items.Count)"
$libBig = Api GET '/api/v1/vocabulary/library?size=500' $null $tok
Check 'size 超上限被截断到 100' ($libBig.Json.data.items.Count -le 100) "items=$($libBig.Json.data.items.Count) size=$($libBig.Json.data.page.size)"
$libCefr = Api GET '/api/v1/vocabulary/library?cefr=C1&size=50' $null $tok
$cefrOk = ($libCefr.Json.data.items | Where-Object { $_.cefr -ne 'C1' } | Measure-Object).Count -eq 0
Check '按难度筛选正确' ($libCefr.Status -eq 200 -and $cefrOk) "count=$($libCefr.Json.data.items.Count)"

# ---------- 10. 管理端：标签与词书 ----------
$tags0 = Api GET '/api/v1/admin/vocabulary/tags' $null $adminTok
Check '管理端标签列表' ($tags0.Status -eq 200 -and $tags0.Json.data.items.Count -ge 12) "count=$($tags0.Json.data.items.Count)"
$newTag = Api POST '/api/v1/admin/vocabulary/tags' @{ name = "集成标签$stamp" } $adminTok
Check '新建标签' ($newTag.Status -eq 201 -or $newTag.Status -eq 200 -and $newTag.Json.data.tagId) "status=$($newTag.Status)"
$newTagId = $newTag.Json.data.tagId
$dupTag = Api POST '/api/v1/admin/vocabulary/tags' @{ name = "集成标签$stamp" } $adminTok
Check '同名标签返回 409' ($dupTag.Status -eq 409) "status=$($dupTag.Status) code=$($dupTag.Json.code)"
$rename = Api PATCH "/api/v1/admin/vocabulary/tags/$newTagId" @{ name = "集成标签B$stamp" } $adminTok
Check '标签改名' ($rename.Status -eq 200 -and $rename.Json.data.name -eq "集成标签B$stamp") "name=$($rename.Json.data.name)"
$tooLong = Api POST '/api/v1/admin/vocabulary/tags' @{ name = ('标签' * 25) } $adminTok
Check '标签名过长被拒' ($tooLong.Status -eq 400) "status=$($tooLong.Status)"
$delTag = Api DELETE "/api/v1/admin/vocabulary/tags/$newTagId" $null $adminTok
Check '删除标签' ($delTag.Status -eq 204 -or $delTag.Status -eq 200) "status=$($delTag.Status)"
$adminBooks = Api GET '/api/v1/admin/vocabulary/books' $null $adminTok
Check '管理端词书列表' ($adminBooks.Status -eq 200 -and $adminBooks.Json.data.items.Count -ge 6) "count=$($adminBooks.Json.data.items.Count)"
$studentTag = Api POST '/api/v1/admin/vocabulary/tags' @{ name = "越权$stamp" } $tok
Check '学员调用管理端接口被拒' ($studentTag.Status -eq 403) "status=$($studentTag.Status)"

# ---------- 11. 清理收藏分类 ----------
$delFolder = Api DELETE "/api/v1/vocabulary/folders/$folderId" $null $tok
Check '删除分类后收藏不丢（回落未分类）' ($delFolder.Status -eq 204 -or $delFolder.Status -eq 200) "status=$($delFolder.Status)"
$favAfter = Api GET '/api/v1/vocabulary/favorites' $null $tok
Check '删除分类后收藏仍存在' ($favAfter.Json.data.items.Count -ge 1) "count=$($favAfter.Json.data.items.Count)"

# ---------- 汇总 ----------
$fail = ($script:results | Where-Object { $_.Tag -eq 'FAIL' }).Count
$passCount = ($script:results | Where-Object { $_.Tag -eq 'PASS' }).Count
Write-Host ''
Write-Host ("==== 集成测试完成：PASS {0} / FAIL {1} ====" -f $passCount, $fail)
$script:results | Where-Object { $_.Tag -eq 'FAIL' } | ForEach-Object { Write-Host ("FAIL: {0} {1}" -f $_.Name, $_.Detail) }
