#Requires -Version 5.1
<#
.SYNOPSIS
  为 main / develop 配置 GitHub 服务端分支保护。

.DESCRIPTION
  GitHub Free 的私有仓库不支持分支保护，调用会返回 403：
  "Upgrade to GitHub Pro or make this repository public to enable this feature."
  升级 Pro（或把仓库改为 public）后，设置 GITHUB_TOKEN 再运行本脚本即可。

.EXAMPLE
  $env:GITHUB_TOKEN = "ghp_xxx"
  .\scripts\github\apply-branch-protection.ps1
#>
[CmdletBinding()]
param(
    [string]$Owner = 'jiangjiayin2001',
    [string]$Repo = 'ielts-platform',
    [int]$RequiredApprovals = 0
)

$ErrorActionPreference = 'Stop'

if ([string]::IsNullOrWhiteSpace($env:GITHUB_TOKEN)) {
    throw "请先设置环境变量 GITHUB_TOKEN（需要 repo 权限）"
}

$headers = @{
    Authorization          = "Bearer $env:GITHUB_TOKEN"
    Accept                 = 'application/vnd.github+json'
    'X-GitHub-Api-Version' = '2022-11-28'
}

$base = "https://api.github.com/repos/$Owner/$Repo"

$protection = @{
    required_status_checks           = @{
        strict   = $true
        contexts = @('Web', 'Java', 'Python', 'OpenAPI')
    }
    enforce_admins                   = $false
    required_pull_request_reviews    = @{
        dismiss_stale_reviews           = $true
        require_code_owner_reviews      = $false
        required_approving_review_count = $RequiredApprovals
    }
    restrictions                     = $null
    required_linear_history          = $true
    allow_force_pushes               = $false
    allow_deletions                  = $false
    required_conversation_resolution = $true
}

$json = $protection | ConvertTo-Json -Depth 8 -Compress

foreach ($branch in 'main', 'develop') {
    try {
        Invoke-RestMethod -Uri "$base/branches/$branch/protection" -Headers $headers -Method Put `
            -Body $json -ContentType 'application/json' | Out-Null
        Write-Host "OK   protection $branch" -ForegroundColor Green
    } catch {
        Write-Host "FAIL protection $branch -> $($_.Exception.Message)" -ForegroundColor Red
        if ($_.ErrorDetails.Message) {
            Write-Host "     $($_.ErrorDetails.Message)"
        }
    }
}

try {
    Invoke-RestMethod -Uri $base -Headers $headers -Method Patch `
        -Body (@{ default_branch = 'develop' } | ConvertTo-Json -Compress) `
        -ContentType 'application/json' | Out-Null
    Write-Host "OK   default_branch=develop" -ForegroundColor Green
} catch {
    Write-Host "FAIL default_branch -> $($_.Exception.Message)" -ForegroundColor Red
}
