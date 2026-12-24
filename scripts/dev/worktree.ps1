#Requires -Version 5.1
<#
.SYNOPSIS
  管理 ielts-platform 的任务 worktree。

.EXAMPLE
  .\scripts\dev\worktree.ps1 -Action new -Task m1-1-t04
  .\scripts\dev\worktree.ps1 -Action new -Task m0-hotfix-1 -Kind hotfix
  .\scripts\dev\worktree.ps1 -Action list
  .\scripts\dev\worktree.ps1 -Action remove -Task m1-1-t04
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [ValidateSet('new', 'list', 'remove')]
    [string]$Action,

    [string]$Task,

    [ValidateSet('feature', 'hotfix', 'release')]
    [string]$Kind = 'feature',

    [string]$Base,

    [string]$Root = 'E:\ielts-platform-worktrees'
)

$ErrorActionPreference = 'Stop'

if ([string]::IsNullOrWhiteSpace($Base)) {
    if ($Kind -eq 'hotfix') {
        $Base = 'main'
    }
    elseif ($Kind -eq 'release') {
        $Base = 'develop'
    }
    else {
        $Base = 'develop'
    }
}

$repo = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)

if (-not (Test-Path -LiteralPath (Join-Path $repo '.git'))) {
    throw "无法定位仓库根目录：$repo"
}

function Assert-TaskId {
    param([string]$Value)
    if ([string]::IsNullOrWhiteSpace($Value)) {
        throw "必须提供 -Task，例如：-Task m1-1-t04"
    }
    if ($Value -notmatch '^[a-z0-9][a-z0-9-]{1,40}$') {
        throw "任务 ID 只允许小写字母、数字和连字符，长度 2-41：$Value"
    }
}

function Test-BranchExists {
    param([string]$Name)
    git -C $repo rev-parse --verify --quiet "refs/heads/$Name" *> $null
    return ($LASTEXITCODE -eq 0)
}

switch ($Action) {
    'list' {
        git -C $repo worktree list
        break
    }

    'new' {
        Assert-TaskId $Task

        $branch = "$Kind/$Task"
        $path = Join-Path $Root $Task

        if (Test-Path -LiteralPath $path) {
            throw "worktree 目录已存在：$path"
        }
        if (Test-BranchExists $branch) {
            throw "分支已存在：$branch（如需复用，请先 remove 或手动处理）"
        }

        if (-not (Test-Path -LiteralPath $Root)) {
            New-Item -ItemType Directory -Path $Root | Out-Null
        }

        git -C $repo worktree add -b $branch $path $Base
        if ($LASTEXITCODE -ne 0) {
            throw "worktree 创建失败"
        }

        Write-Host ""
        Write-Host "已创建：" -ForegroundColor Green
        Write-Host "  目录：$path"
        Write-Host "  分支：$branch（基于 $Base）"
        Write-Host ""
        Write-Host "下一步：把任务卡和目标目录交给对应 agent，禁止它操作主仓库。"
        break
    }

    'remove' {
        Assert-TaskId $Task

        $branch = "$Kind/$Task"
        $path = Join-Path $Root $Task

        if (Test-Path -LiteralPath $path) {
            $dirty = git -C $path status --porcelain
            if ($dirty) {
                throw "worktree 有未提交改动，已拒绝删除：$path`n请先提交、stash 或人工确认后处理。"
            }
            git -C $repo worktree remove $path
            if ($LASTEXITCODE -ne 0) {
                throw "worktree 删除失败：$path"
            }
        }

        if (Test-BranchExists $branch) {
            git -C $repo branch -d $branch
            if ($LASTEXITCODE -ne 0) {
                Write-Host "分支未合并，保留未删除：$branch" -ForegroundColor Yellow
            }
        }

        Write-Host "已处理：$path" -ForegroundColor Green
        break
    }
}
