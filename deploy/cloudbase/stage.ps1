# 生成 CloudBase 云托管源码构建所需的上下文目录。
#
# 云托管源码构建只会读取 --source 目录根部的 Dockerfile，且构建上下文不能越出该目录；
# 因此不能直接指向 backend/（那里放的是应用镜像的 Dockerfile），需要先拼装一份：
#   <各阶段>/pom.xml、src/  ← backend/
#   Dockerfile              ← deploy/cloudbase/Dockerfile.allinone
#   allinone-entrypoint.sh  ← deploy/cloudbase/allinone-entrypoint.sh
#   nginx-front.conf        ← deploy/cloudbase/nginx-front.conf
#
# 用法： powershell -NoProfile -File deploy/cloudbase/stage.ps1 [-StageDir <目录>]
# 输出： 构建上下文绝对路径（供 tcb cloudrun deploy --source 使用）

[CmdletBinding()]
param(
    [string]$StageDir
)

$ErrorActionPreference = 'Stop'

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$backendDir = Join-Path $repoRoot 'backend'

if (-not $StageDir) {
    $StageDir = Join-Path $env:TEMP 'lingxi-cloudbase-allinone'
}

foreach ($required in @('pom.xml', 'src')) {
    $path = Join-Path $backendDir $required
    if (-not (Test-Path $path)) { throw "缺少构建输入：$path" }
}

if (Test-Path $StageDir) { Remove-Item -Recurse -Force $StageDir }
New-Item -ItemType Directory -Path $StageDir -Force | Out-Null

Copy-Item (Join-Path $backendDir 'pom.xml') -Destination $StageDir
Copy-Item (Join-Path $backendDir 'src') -Destination $StageDir -Recurse

Copy-Item (Join-Path $PSScriptRoot 'Dockerfile.allinone') -Destination (Join-Path $StageDir 'Dockerfile')
Copy-Item (Join-Path $PSScriptRoot 'nginx-front.conf') -Destination $StageDir
Copy-Item (Join-Path $PSScriptRoot 'maven-settings.xml') -Destination $StageDir

# 容器内以 bash 执行，必须是 LF 换行，否则会报 bad interpreter。
# 注意：不能用 Get-Content -Raw —— Windows PowerShell 5.1 会按 ANSI(GBK) 解码无 BOM 的
# UTF-8 文件，中文字符被打乱时会连带吃掉行尾的引号，容器里直接报 unexpected EOF。
$utf8NoBom = New-Object System.Text.UTF8Encoding($false)
$entrySource = [System.IO.File]::ReadAllText((Join-Path $PSScriptRoot 'allinone-entrypoint.sh'), [System.Text.Encoding]::UTF8)
$entryTarget = Join-Path $StageDir 'allinone-entrypoint.sh'
[System.IO.File]::WriteAllText($entryTarget, ($entrySource -replace "`r`n", "`n"), $utf8NoBom)

# 引号必须成对，否则 bash 解析到文件尾才报错，错误信息还会指向无关行号
$quoteCount = ($entrySource.ToCharArray() | Where-Object { $_ -eq '"' }).Count
if ($quoteCount % 2 -ne 0) { throw "启动脚本双引号不成对（共 $quoteCount 个），拼装结果不可用" }

$sizeMb = [math]::Round(((Get-ChildItem $StageDir -Recurse -File | Measure-Object Length -Sum).Sum / 1MB), 1)
Write-Output $StageDir
Write-Output "构建上下文大小：$sizeMb MB"
