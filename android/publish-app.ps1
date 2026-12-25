# 把 dist 里的 APK 和更新清单放进站点目录，并重新生成拖放上传包。
# 不会自动部署；部署命令见输出末尾。
$ErrorActionPreference = 'Stop'

$root = $PSScriptRoot
$projectRoot = Split-Path $root -Parent
$siteRoot = Join-Path $projectRoot 'pu-tool'
$appDir = Join-Path $siteRoot 'app'
$distDir = Join-Path $root 'dist'

function Read-Props([string]$path) {
    $map = @{}
    Get-Content $path -Encoding UTF8 | ForEach-Object {
        if ($_ -match '^\s*([A-Za-z0-9_.-]+)\s*=\s*(.*)$') {
            $map[$matches[1].Trim()] = $matches[2].Trim()
        }
    }
    return $map
}

$ver = Read-Props (Join-Path $root 'version.properties')
$versionName = $ver['VERSION_NAME']
if (-not $versionName) { throw 'version.properties 缺少 VERSION_NAME' }

$apkName = "pufinder-v$versionName.apk"
$apkSrc = Join-Path $distDir $apkName
$jsonSrc = Join-Path $distDir 'latest.json'
foreach ($f in @($apkSrc, $jsonSrc)) {
    if (-not (Test-Path $f)) { throw "缺少文件：$f（先运行 build-apk.ps1）" }
}

New-Item -ItemType Directory -Force $appDir | Out-Null
Copy-Item $apkSrc (Join-Path $appDir $apkName) -Force
Copy-Item $jsonSrc (Join-Path $appDir 'latest.json') -Force

$zip = Join-Path $projectRoot 'pu-tool-site.zip'
Compress-Archive -Path (Join-Path $siteRoot '*') -DestinationPath $zip -Force

Write-Output "已放入站点：pu-tool\app\$apkName"
Write-Output "已更新清单：pu-tool\app\latest.json"
Write-Output "已重建上传包：$zip"
Write-Output ''
Write-Output '部署到 Cloudflare Pages：'
Write-Output "npx wrangler pages deploy --project-name=YOUR_PROJECT_NAME --branch=main --commit-dirty=true"
