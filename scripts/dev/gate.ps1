#Requires -Version 5.1
<#
.SYNOPSIS
  ielts-platform 合并门禁。任何分支合并到 develop / main 前必须通过。

.EXAMPLE
  .\scripts\dev\gate.ps1
  .\scripts\dev\gate.ps1 -Scope web
#>
[CmdletBinding()]
param(
    [ValidateSet('all', 'web', 'java', 'python', 'openapi')]
    [string]$Scope = 'all'
)

$ErrorActionPreference = 'Stop'

$repo = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
Set-Location -LiteralPath $repo

function Write-Section {
    param([string]$Text)
    Write-Host ""
    Write-Host "=== $Text ===" -ForegroundColor Cyan
}

function Invoke-Check {
    param(
        [string]$Name,
        [scriptblock]$Command
    )

    Write-Section $Name
    & $Command
    $code = $LASTEXITCODE
    if ($code -ne 0) {
        Write-Host "[FAIL] $Name (exit $code)" -ForegroundColor Red
        return $false
    }
    Write-Host "[PASS] $Name" -ForegroundColor Green
    return $true
}

Write-Section "环境"
foreach ($tool in 'node', 'corepack', 'uv', 'git') {
    $cmd = Get-Command $tool -ErrorAction SilentlyContinue
    if (-not $cmd) {
        throw "缺少命令：$tool"
    }
    Write-Host ("  {0,-10} {1}" -f $tool, $cmd.Source)
}

$nodeVersion = (& node --version).Trim()
Write-Host "  node 版本  $nodeVersion（项目要求 v24.19.0，偏离时仅告警）"

if (-not $env:JAVA_HOME) {
    Write-Host "  JAVA_HOME 未设置；Maven Wrapper 可能用到错误 JDK" -ForegroundColor Yellow
} else {
    Write-Host "  JAVA_HOME  $env:JAVA_HOME"
}

Write-Section "工作区状态"
$status = git status --porcelain
if ($status) {
    Write-Host "存在未提交改动：" -ForegroundColor Yellow
    $status | Select-Object -First 20 | ForEach-Object { Write-Host "  $_" }
} else {
    Write-Host "  干净"
}

$results = @{}

switch ($Scope) {
    'web' {
        $results['Web'] = Invoke-Check 'Web (typecheck / lint / format / test / build)' {
            corepack pnpm check:web
        }
    }
    'java' {
        $results['Java'] = Invoke-Check 'Java (mvnw verify)' {
            & .\services\java\mvnw.cmd -B -f services\java\pom.xml verify
        }
    }
    'python' {
        $results['Python'] = Invoke-Check 'Python (ruff / mypy / pytest)' {
            corepack pnpm check:python
        }
    }
    'openapi' {
        $results['OpenAPI'] = Invoke-Check 'OpenAPI (redocly lint)' {
            corepack pnpm check:openapi
        }
    }
    'all' {
        $results['Web'] = Invoke-Check 'Web (typecheck / lint / format / test / build)' {
            corepack pnpm check:web
        }
        $results['Java'] = Invoke-Check 'Java (mvnw verify)' {
            & .\services\java\mvnw.cmd -B -f services\java\pom.xml verify
        }
        $results['Python'] = Invoke-Check 'Python (ruff / mypy / pytest)' {
            corepack pnpm check:python
        }
        $results['OpenAPI'] = Invoke-Check 'OpenAPI (redocly lint)' {
            corepack pnpm check:openapi
        }
    }
}

Write-Section "结果"
$failed = @($results.Keys | Where-Object { -not $results[$_] })

foreach ($key in $results.Keys) {
    $label = if ($results[$key]) { 'PASS' } else { 'FAIL' }
    $color = if ($results[$key]) { 'Green' } else { 'Red' }
    Write-Host ("  {0,-8} {1}" -f $key, $label) -ForegroundColor $color
}

if ($failed.Count -gt 0) {
    Write-Host ""
    Write-Host "门禁未通过：$($failed -join ', ')" -ForegroundColor Red
    exit 1
}

Write-Host ""
Write-Host "门禁通过。" -ForegroundColor Green
exit 0
