#Requires -Version 5.1
<#
.SYNOPSIS
  克隆仓库后的一次性 Git 配置：启用本地钩子、检查身份。

.EXAMPLE
  .\scripts\dev\setup-git.ps1
#>
[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'

$repo = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
Set-Location -LiteralPath $repo

if (-not (Test-Path -LiteralPath (Join-Path $repo '.git'))) {
    throw "不是 Git 仓库：$repo"
}

git config core.hooksPath .githooks
Write-Host "已启用本地钩子：core.hooksPath=.githooks" -ForegroundColor Green
Write-Host "  pre-push 会阻止直接推送 main / develop"

$name = git config user.name
$email = git config user.email
if ([string]::IsNullOrWhiteSpace($name) -or [string]::IsNullOrWhiteSpace($email)) {
    Write-Host "警告：未配置 user.name / user.email" -ForegroundColor Yellow
} else {
    Write-Host "提交身份：$name <$email>"
}

$remote = git remote get-url origin 2>$null
if ([string]::IsNullOrWhiteSpace($remote)) {
    Write-Host "提示：尚未配置 origin，可按需执行：" -ForegroundColor Yellow
    Write-Host "  git remote add origin https://github.com/jiangjiayin2001/ielts-platform.git"
} else {
    Write-Host "远端：$remote"
}
