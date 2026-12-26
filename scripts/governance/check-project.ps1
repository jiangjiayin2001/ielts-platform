#Requires -Version 5.1
<#
.SYNOPSIS
  项目治理自检：只报告疑似问题，不做任何删除或修改。

.DESCRIPTION
  检查项：
    1. Git 工作区状态（未提交 / 未跟踪）
    2. 仓库内临时文件与日志残留
    3. 文件命名违规（final/new/tmp/副本/空格/代码目录中文名）
    4. 内容完全相同的重复文件
    5. Helm chart files/ 与 infra/ 下同名脚本的漂移
    6. 正式文档缺少状态头
    7. 镜像 tag 漂移（compose / helm values / docs）
    8. 迁移版本与 PROJECT_STATUS 不一致
    9. 前端 api/ 层未被引用的导出
   10. 契约中已弃用的 operation（提示，不判错）
   11. 前端 components/ 下未被任何文件引用的组件（需人工确认动态引用）
   12. 后端零引用类（已排除 @RestController/@Configuration/@Mapper 等 Spring 装配类型）
   13. 构建产物残留（target/classes 里有、src/main/resources 里已没有的资源；反过来的陈旧 class）

  输出：ERROR（必须修）/ WARN（应确认）/ INFO（知会）。
  退出码：有 ERROR 为 1，否则 0。

.EXAMPLE
  pwsh -NoProfile -File scripts/governance/check-project.ps1
  pwsh -NoProfile -File scripts/governance/check-project.ps1 -SkipHash
#>
[CmdletBinding()]
param(
    [switch]$SkipHash,
    [switch]$SkipGit
)

$ErrorActionPreference = 'Stop'
$OutputEncoding = [Text.UTF8Encoding]::new($false)

$script:errors = New-Object System.Collections.ArrayList
$script:warns = New-Object System.Collections.ArrayList
$script:infos = New-Object System.Collections.ArrayList

function Add-Finding {
    param([string]$Level, [string]$Message)
    switch ($Level) {
        'ERROR' { [void]$script:errors.Add($Message) }
        'WARN' { [void]$script:warns.Add($Message) }
        default { [void]$script:infos.Add($Message) }
    }
}

$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
if (-not (Test-Path (Join-Path $root '.git'))) {
    Write-Host "找不到仓库根（$root）" -ForegroundColor Red
    exit 1
}
Set-Location $root
Write-Host "== 项目自检：$root ==" -ForegroundColor Cyan

function Get-TrackedFiles {
    git -c core.quotepath=false ls-files | Where-Object { $_ -and $_ -notmatch '^(data|backups)/' }
}

$tracked = Get-TrackedFiles
Write-Host ("跟踪文件 " + $tracked.Count + " 个")

# ---------- 1. Git 状态 ----------
if (-not $SkipGit) {
    $dirty = @(git status --porcelain)
    if ($dirty.Count -gt 0) {
        Add-Finding 'WARN' ("工作区有 " + $dirty.Count + " 项未提交改动（交付前应提交或说明）")
    }
    $branch = git branch --show-current
    Add-Finding 'INFO' ("当前分支：$branch")
}

# ---------- 2. 临时文件与日志 ----------
$tempPatterns = @('_tmp*', '*.log', '*.bak', '*.orig', '*.rej', 'thumbs.db', '.ds_store', '*.swp', '*.tmp')
foreach ($p in $tempPatterns) {
    $hits = @(Get-ChildItem -Recurse -Force -File -Filter $p -ErrorAction SilentlyContinue |
        Where-Object { $_.FullName -notmatch '\\(node_modules|\.git|target|dist|\.venv|__pycache__|\.mypy_cache|\.pytest_cache|\.ruff_cache)\\' })
    foreach ($h in $hits) {
        Add-Finding 'ERROR' ("临时文件残留：" + $h.FullName.Replace($root + '\', ''))
    }
}

# ---------- 3. 命名违规 ----------
$badName = '(?i)(^|[_\-. ])(final\d*|new\d*|old\d*|copy\d*|tmp\d*|temp\d*|bak\d*|最新版?|修改版|副本\d*)([_\-. ]|$)'
foreach ($f in $tracked) {
    $name = [IO.Path]::GetFileName($f)
    if ($name -match $badName) {
        Add-Finding 'ERROR' ("命名违规（模糊后缀）：$f")
    }
    if ($name -match '\s') {
        Add-Finding 'ERROR' ("命名违规（含空格）：$f")
    }
    # 代码与配置目录不允许中文文件名（docs/、collab/、.github/ 除外）
    if ($f -notmatch '^(docs|collab)/' -and $name -match '[^\x00-\x7F]') {
        Add-Finding 'ERROR' ("命名违规（代码/配置使用中文名）：$f")
    }
}

# ---------- 4. 重复文件（内容一致） ----------
if (-not $SkipHash) {
    $hashes = @{}
    foreach ($f in $tracked) {
        if (-not (Test-Path -LiteralPath $f)) { continue }
        $len = (Get-Item -LiteralPath $f).Length
        if ($len -eq 0 -or $len -gt 5MB) { continue }
        try { $h = (Get-FileHash -LiteralPath $f -Algorithm MD5).Hash } catch { continue }
        if ($hashes.ContainsKey($h)) { $hashes[$h] += $f } else { $hashes[$h] = @($f) }
    }
    foreach ($k in $hashes.Keys) {
        $group = @($hashes[$k])
        if ($group.Count -lt 2) { continue }
        $known = @($group | Where-Object { $_ -notmatch '^infra/helm/ielts-platform/files/' })
        if ($known.Count -eq 0) {
            Add-Finding 'INFO' ("Helm files/ 副本（预期成对）：" + ($group -join ' | '))
            continue
        }
        # 已知成对副本：Helm chart 必须自带脚本副本才能独立部署，漂移由第 5 项校验，
        # 因此内容相同时不算 WARN，只记 INFO，避免淹没真正的重复。
        $expectedCopy = $false
        foreach ($p in @(
                @{ Helm = 'mysql-init.sh'; Infra = 'infra/mysql/init/01-create-database-and-accounts.sh' },
                @{ Helm = 'redis-start-secure.sh'; Infra = 'infra/redis/redis-start-secure.sh' }
            )) {
            $helmCopy = "infra/helm/ielts-platform/files/" + $p.Helm
            if (($group -contains $helmCopy) -and ($group -contains $p.Infra) -and $group.Count -eq 2) {
                $expectedCopy = $true
            }
        }
        if ($expectedCopy) {
            Add-Finding 'INFO' ("已知副本（Helm files/ 与 infra 源一致，漂移由第 5 项守护）：" + ($group -join ' | '))
        } else {
            Add-Finding 'WARN' ("内容完全相同的文件：" + ($group -join ' | '))
        }
    }
}

# ---------- 5. Helm files/ 与 infra 脚本漂移 ----------
$helmFiles = Join-Path $root 'infra\helm\ielts-platform\files'
$driftPairs = @(
    @{ Helm = 'mysql-init.sh'; Infra = 'infra\mysql\init\01-create-database-and-accounts.sh' },
    @{ Helm = 'redis-start-secure.sh'; Infra = 'infra\redis\redis-start-secure.sh' }
)
foreach ($pair in $driftPairs) {
    $helmPath = Join-Path $helmFiles $pair.Helm
    $infraPath = Join-Path $root $pair.Infra
    if ((Test-Path $helmPath) -and (Test-Path $infraPath)) {
        $a = (Get-FileHash $helmPath -Algorithm MD5).Hash
        $b = (Get-FileHash $infraPath -Algorithm MD5).Hash
        if ($a -ne $b) {
            Add-Finding 'ERROR' ("Helm 脚本与 infra 源不一致（会部署出旧逻辑）：" + $pair.Helm + " vs " + $pair.Infra)
        }
    }
}

# ---------- 6. 文档状态头 ----------
$docFiles = @(Get-ChildItem (Join-Path $root 'docs') -Recurse -File -Filter '*.md' |
    Where-Object { $_.FullName -notmatch '\\(archive|milestones|adr|backlog)\\' })
foreach ($d in $docFiles) {
    $head = (Get-Content $d.FullName -TotalCount 12 -Encoding UTF8) -join "`n"
    if ($head -notmatch '状态[：:]') {
        Add-Finding 'WARN' ("文档缺状态头：" + $d.FullName.Replace($root + '\', ''))
    }
}

# ---------- 7. 镜像 tag 一致性 ----------
$compose = Get-Content (Join-Path $root 'compose.yaml') -Raw -Encoding UTF8
$composeTags = @{}
foreach ($m in [regex]::Matches($compose, 'image:\s*ielts-([a-z0-9\-]+):([A-Za-z0-9\.\-]+)')) {
    $composeTags[$m.Groups[1].Value] = $m.Groups[2].Value
}
$valuesPath = Join-Path $root 'infra\helm\ielts-platform\values.yaml'
if (Test-Path $valuesPath) {
    $values = Get-Content $valuesPath -Raw -Encoding UTF8
    foreach ($k in $composeTags.Keys) {
        $tag = $composeTags[$k]
        if ($values -notmatch [regex]::Escape($tag)) {
            Add-Finding 'ERROR' ("helm values 缺少 compose 的镜像 tag：$k=$tag")
        }
    }
}
$devDoc = Join-Path $root 'docs\07-DEV-ENVIRONMENT.md'
if (Test-Path $devDoc) {
    $devText = Get-Content $devDoc -Raw -Encoding UTF8
    foreach ($k in $composeTags.Keys) {
        $tag = $composeTags[$k]
        if ($devText -notmatch [regex]::Escape($tag)) {
            Add-Finding 'WARN' ("docs/07 未提到当前镜像 tag：$k=$tag")
        }
    }
}

# ---------- 8. 迁移版本 vs PROJECT_STATUS ----------
$migDir = Join-Path $root 'services\java\business-api\src\main\resources\db\migration'
if (Test-Path $migDir) {
    $versions = @(Get-ChildItem $migDir -Filter 'V*.sql' | ForEach-Object {
            if ($_.Name -match '^V(\d+)__') { [int]$Matches[1] } })
    if ($versions.Count -gt 0) {
        $maxV = ($versions | Measure-Object -Maximum).Maximum
        $status = Get-Content (Join-Path $root 'docs\project-management\PROJECT_STATUS.md') -Raw -Encoding UTF8
        if ($status -notmatch ("V" + $maxV + "\b")) {
            Add-Finding 'ERROR' ("PROJECT_STATUS 未反映最新迁移 V$maxV")
        }
        # 空号检测：连续区间内缺失的号只提示一次
        $missing = @()
        for ($i = 1; $i -le $maxV; $i++) { if ($versions -notcontains $i) { $missing += $i } }
        if ($missing.Count -gt 0) {
            Add-Finding 'INFO' ("迁移版本空号（历史，不得补占位）：V" + ($missing -join ' V'))
        }
    }
}

# ---------- 9. 前端 api/ 未引用导出 ----------
$webSrc = Join-Path $root 'apps\web\src'
$apiDir = Join-Path $webSrc 'api'
if (Test-Path $apiDir) {
    $allText = (Get-ChildItem $webSrc -Recurse -File -Include '*.ts', '*.vue' |
        ForEach-Object { Get-Content $_.FullName -Raw -Encoding UTF8 }) -join "`n"
    foreach ($apiFile in Get-ChildItem $apiDir -File -Filter '*.ts') {
        $text = Get-Content $apiFile.FullName -Raw -Encoding UTF8
        $names = @([regex]::Matches($text, '(?m)^export\s+(?:async\s+)?function\s+([A-Za-z0-9_]+)') |
            ForEach-Object { $_.Groups[1].Value })
        $names += @([regex]::Matches($text, '(?m)^export\s+const\s+([A-Za-z0-9_]+)') |
            ForEach-Object { $_.Groups[1].Value })
        foreach ($n in ($names | Select-Object -Unique)) {
            $count = ([regex]::Matches($allText, ('\b' + [regex]::Escape($n) + '\b'))).Count
            # 若该函数被同文件的聚合对象（xxxApi = { f, g } / { f: f }）收录，则视为已使用
            $aggregated = [regex]::IsMatch($text, ('(?m)(^\s*' + [regex]::Escape($n) + '\s*,)|(:\s*' + [regex]::Escape($n) + '\s*,)'))
            if ($count -le 1) {
                Add-Finding 'WARN' ("疑似未引用的前端导出：" + $apiFile.Name + " -> " + $n + "（仅定义处出现）")
            } elseif (($count -le 2) -and (-not $aggregated)) {
                Add-Finding 'WARN' ("疑似未引用的前端导出：" + $apiFile.Name + " -> " + $n + "（出现 $count 次，含定义与导出列表）")
            }
        }
    }
}

# ---------- 10. 契约中已弃用的 operation ----------
$contract = Join-Path $root 'contracts\openapi\platform.yaml'
if (Test-Path $contract) {
    $yaml = Get-Content $contract -Raw -Encoding UTF8
    $dep = @([regex]::Matches($yaml, '(?m)^\s+operationId:\s*([A-Za-z0-9_]+)\s*\r?\n(?:\s+deprecated:\s*true)') |
        ForEach-Object { $_.Groups[1].Value })
    $depCount = ([regex]::Matches($yaml, '(?m)^\s+deprecated:\s*true')).Count
    if ($depCount -gt 0) {
        Add-Finding 'INFO' ("契约中已弃用 operation $depCount 个：" + ($dep -join ', ') + "（退役计划见 TASK_REGISTRY）")
    }
}

# ---------- 11. 未被引用的前端组件 ----------
$compDir = Join-Path $webSrc 'components'
if (Test-Path $compDir) {
    $webCorpus = @{}
    foreach ($f in (Get-ChildItem $webSrc -Recurse -File -Include '*.ts', '*.vue', '*.js' | Where-Object { $_.Name -notlike '*.spec.ts' })) {
        $webCorpus[$f.FullName] = Get-Content $f.FullName -Raw -Encoding UTF8
    }
    foreach ($c in (Get-ChildItem $compDir -Recurse -File -Filter '*.vue')) {
        $name = $c.BaseName
        $refs = 0
        foreach ($k in $webCorpus.Keys) {
            if ($k -ne $c.FullName -and $webCorpus[$k].Contains($name)) { $refs++ }
        }
        if ($refs -eq 0) {
            Add-Finding 'WARN' ("疑似未被引用的前端组件（未直接删除，需人工确认动态引用）：" + $c.FullName.Replace($root + '\', ''))
        }
    }
}

# ---------- 12. 后端零引用类（排除 Spring 装配） ----------
$javaMain = Join-Path $root 'services\java'
if (Test-Path $javaMain) {
    $springMarker = '(?m)@(RestController|Controller|RestControllerAdvice|ControllerAdvice|Configuration|ConfigurationProperties|Component|Service|Repository|Mapper|Aspect|SpringBootApplication)\b'
    $javaFiles = @(Get-ChildItem $javaMain -Recurse -File -Filter '*.java' |
        Where-Object { $_.FullName -match '\\src\\main\\java\\' -and $_.FullName -notmatch '\\target\\' })
    $javaCorpus = @{}
    foreach ($f in (Get-ChildItem $javaMain -Recurse -File -Include '*.java', '*.xml', '*.yaml', '*.yml', '*.properties' |
            Where-Object { $_.FullName -notmatch '\\target\\' })) {
        $javaCorpus[$f.FullName] = Get-Content $f.FullName -Raw -Encoding UTF8
    }
    foreach ($j in $javaFiles) {
        $text = $javaCorpus[$j.FullName]
        if ($text -match $springMarker) { continue }   # Spring 按类型装配，文本里看不到容器引用，不算死代码
        $name = $j.BaseName
        $hit = $false
        foreach ($k in $javaCorpus.Keys) {
            if ($k -ne $j.FullName -and $javaCorpus[$k].Contains($name)) { $hit = $true; break }
        }
        if (-not $hit) {
            Add-Finding 'WARN' ("后端疑似零引用类（非 Spring 组件，需人工确认）：" + $j.FullName.Replace($root + '\', ''))
        }
    }
}

# ---------- 13. 构建产物残留 ----------
# 背景：删除 src/main/resources 下的 mapper XML 后，mvn package（非 clean）不会清理
# target/classes，旧 XML 会被打进 jar，启动时 MyBatis 解析报 ClassNotFoundException。
# 这里把「target/classes 有、src 无」的资源直接判 ERROR，把陈旧 class 判 WARN。
foreach ($mod in (Get-ChildItem (Join-Path $root 'services\java') -Directory -ErrorAction SilentlyContinue)) {
    $classes = Join-Path $mod.FullName 'target\classes'
    $res = Join-Path $mod.FullName 'src\main\resources'
    if (-not (Test-Path $classes)) { continue }
    $resFiles = @{}
    if (Test-Path $res) {
        foreach ($f in (Get-ChildItem $res -Recurse -File)) {
            $resFiles[$f.FullName.Substring($res.Length).TrimStart('\')] = $true
        }
    }
    foreach ($f in (Get-ChildItem $classes -Recurse -File | Where-Object { $_.Extension -in '.xml', '.sql', '.yaml', '.yml', '.properties', '.json' })) {
        $rel = $f.FullName.Substring($classes.Length).TrimStart('\')
        if (-not $resFiles.ContainsKey($rel)) {
            Add-Finding 'ERROR' ("构建产物残留（资源已从 src/main/resources 删除，仍留在 target/classes，会被打进 jar）：" + $mod.Name + "/target/classes/" + $rel + " —— 请执行 mvnw clean package")
        }
    }
    $javaNames = @{}
    $srcJava = Join-Path $mod.FullName 'src\main\java'
    if (Test-Path $srcJava) {
        foreach ($j in (Get-ChildItem $srcJava -Recurse -File -Filter '*.java')) { $javaNames[$j.BaseName] = $true }
    }
    foreach ($c in (Get-ChildItem $classes -Recurse -File -Filter '*.class')) {
        $name = $c.BaseName
        if ($name -match '\$') { continue }          # 内部类/匿名类跟随外部类
        if ($name -in 'module-info', 'package-info') { continue }
        if (-not $javaNames.ContainsKey($name)) {
            Add-Finding 'WARN' ("构建产物残留（class 无对应源码，建议 mvnw clean）：" + $mod.Name + "/target/classes/" + $c.FullName.Substring($classes.Length).TrimStart('\'))
        }
    }
}

# ---------- 14. 文档引用的仓库路径是否存在 ----------
# 只检查「现状类」文档（README / AGENTS / docs 顶层 / architecture / modules / standards）。
# 历史记录（archive / milestones / adr / backlog / deliverables / AUDIT-*）会合法地提到已删文件，不参与检查。
$docScope = @(Get-ChildItem (Join-Path $root 'docs') -File -Filter '*.md')
foreach ($sub in 'architecture', 'modules', 'standards') {
    $d = Join-Path $root ('docs\' + $sub)
    if (Test-Path $d) { $docScope += @(Get-ChildItem $d -Recurse -File -Filter '*.md') }
}
$docScope += @((Get-Item (Join-Path $root 'README.md')), (Get-Item (Join-Path $root 'AGENTS.md')))
$docScope = @($docScope | Where-Object { $_ -and $_.Name -notmatch '^(AUDIT-|.*-DELIVERY)' })
$nameIndex = @{}
foreach ($f in $tracked) { $nameIndex[[IO.Path]::GetFileName($f)] = $true }
$pathExt = '\.(md|ts|vue|java|xml|ya?ml|sql|json|ps1|mjs|sh)$'
foreach ($doc in $docScope) {
    $rel0 = $doc.FullName.Replace($root + '\', '')
    $lines = Get-Content $doc.FullName -Encoding UTF8
    for ($i = 0; $i -lt $lines.Count; $i++) {
        foreach ($m in [regex]::Matches($lines[$i], '`([A-Za-z0-9_\-\./\\]+)`')) {
            $token = $m.Groups[1].Value
            if ($token -notmatch $pathExt) { continue }
            if ($token -notmatch '[/\\]') { continue }            # 只查「看起来是路径」的引用
            if ($token -match '(xxx|NN-|\{|\*|<)') { continue }    # 跳过占位符
            $rel = $token.Replace('\', '/')
            if (Test-Path -LiteralPath (Join-Path $root $rel)) { continue }
            $base = [IO.Path]::GetFileName($rel)
            if ($nameIndex.ContainsKey($base)) { continue }
            Add-Finding 'WARN' ("文档引用了不存在的路径（" + $rel0 + " 第 " + ($i + 1) + " 行）：" + $token)
        }
    }
}

# ---------- 汇总 ----------
Write-Host ""
Write-Host ("ERROR " + $script:errors.Count + " / WARN " + $script:warns.Count + " / INFO " + $script:infos.Count) -ForegroundColor Yellow
foreach ($e in $script:errors) { Write-Host ("[ERROR] " + $e) -ForegroundColor Red }
foreach ($w in $script:warns) { Write-Host ("[WARN ] " + $w) -ForegroundColor Yellow }
foreach ($i in $script:infos) { Write-Host ("[INFO ] " + $i) -ForegroundColor DarkGray }
Write-Host ""
Write-Host "说明：本脚本只报告疑似问题，不会删除或修改任何文件。" -ForegroundColor DarkGray

if ($script:errors.Count -gt 0) { exit 1 } else { exit 0 }
