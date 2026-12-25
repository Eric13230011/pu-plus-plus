param(
    [switch]$SkipVersionCheck
)

# 原生构建工具会把提示写到 stderr（例如 javac 的过时 API 提示），
# 这里用 Continue 防止 PowerShell 把提示当成致命错误；每步仍检查退出码。
$ErrorActionPreference = 'Continue'

$root = $PSScriptRoot
$projectRoot = Split-Path $root -Parent
$buildRoot = Join-Path $projectRoot '.build'
$sdk = Join-Path $buildRoot 'sdk'
$jdk = Join-Path $buildRoot 'jdk-17.0.2'
$buildTools = Join-Path $sdk 'build-tools\34.0.0'
$androidJar = Join-Path $sdk 'platforms\android-34\android.jar'
$appDir = Join-Path $root 'app'
$manifest = Join-Path $appDir 'AndroidManifest.xml'
$resDir = Join-Path $appDir 'res'
$srcDir = Join-Path $appDir 'src'

foreach ($need in @($jdk, $buildTools, $androidJar, $manifest, $resDir, $srcDir)) {
    if (-not (Test-Path $need)) { throw "缺少构建依赖：$need" }
}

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
$versionCode = [int]$ver['VERSION_CODE']
$versionName = $ver['VERSION_NAME']
if (-not $versionName) { throw 'version.properties 缺少 VERSION_NAME' }

$ksPath = Join-Path $root 'keystore.properties'
if (-not (Test-Path $ksPath)) { throw '缺少 keystore.properties（签名配置）' }
$ks = Read-Props $ksPath
$storeFile = Join-Path $root $ks['storeFile']
$storePassword = $ks['storePassword']
$keyAlias = $ks['keyAlias']
$keyPassword = $ks['keyPassword']
foreach ($need in @($storeFile)) {
    if (-not (Test-Path $need)) { throw "缺少签名文件：$need" }
}

$env:JAVA_HOME = $jdk
$env:PATH = (Join-Path $jdk 'bin') + ';' + $env:PATH

$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$work = Join-Path $root "build\v$versionName-$stamp"
New-Item -ItemType Directory -Force $work | Out-Null
New-Item -ItemType Directory -Force (Join-Path $root 'dist') | Out-Null

Write-Output "== PU++ Android v$versionName ($versionCode) =="

# 1. 资源编译
$resZip = Join-Path $work 'res.zip'
$aapt2 = Join-Path $buildTools 'aapt2.exe'
& $aapt2 @('compile', '--dir', $resDir, '-o', $resZip)
if ($LASTEXITCODE -ne 0) { throw 'aapt2 compile 失败' }

# 2. 资源链接 + 生成基础 APK（含二进制清单和资源）
[System.IO.File]::WriteAllText("$root\build\diag-before.txt", "work=[$work]`r`nres=[$resZip]`r`n")
$baseApkFile = [System.IO.Path]::Combine($work, 'base.apk')
[System.IO.File]::WriteAllText("$root\build\diag-after.txt", "base=[$baseApkFile]`r`n")
$linkArgs = @('link', '-o', $baseApkFile, '-I', $androidJar, '--manifest', $manifest,
    '--auto-add-overlay', '--replace-version',
    '--version-code', "$versionCode", '--version-name', $versionName, $resZip)
& $aapt2 @linkArgs
if ($LASTEXITCODE -ne 0) { throw 'aapt2 link 失败' }

# 3. 编译 Java
$classesDir = Join-Path $work 'classes'
New-Item -ItemType Directory -Force $classesDir | Out-Null
$sources = Get-ChildItem $srcDir -Recurse -Filter *.java | ForEach-Object { $_.FullName }
$javac = Join-Path $jdk 'bin\javac.exe'
$javacArgs = @('-encoding', 'UTF-8', '-source', '8', '-target', '8', '-Xlint:-options',
    '-bootclasspath', $androidJar, '-d', $classesDir) + $sources
& $javac @javacArgs
if ($LASTEXITCODE -ne 0) { throw 'javac 失败' }

# 4. 转 DEX（R8：混淆 + 压缩 + 去符号）
$dexDir = Join-Path $work 'dex'
New-Item -ItemType Directory -Force $dexDir | Out-Null
$classFiles = Get-ChildItem $classesDir -Recurse -Filter *.class | ForEach-Object { $_.FullName }
$r8Jar = Join-Path $buildTools 'lib\d8.jar'
$pgFile = Join-Path $root 'proguard-rules.pro'
if (-not (Test-Path $pgFile)) { throw '缺少 proguard-rules.pro' }
$javaExe = Join-Path $jdk 'bin\java.exe'
$r8Args = @('-cp', $r8Jar, 'com.android.tools.r8.R8', '--release', '--min-api', '24',
    '--lib', $androidJar, '--pg-conf', $pgFile, '--output', $dexDir) + $classFiles
& $javaExe @r8Args
if ($LASTEXITCODE -ne 0) { throw 'R8 失败' }
if (-not (Test-Path (Join-Path $dexDir 'classes.dex'))) { throw 'R8 未生成 classes.dex' }

# 5. DEX 打进 APK
$unsignedApk = Join-Path $work 'unsigned.apk'
Copy-Item $baseApkFile $unsignedApk
$jar = Join-Path $jdk 'bin\jar.exe'
Get-ChildItem $dexDir -Filter *.dex | ForEach-Object {
    & $jar @('uf', $unsignedApk, '-C', $dexDir, $_.Name)
    if ($LASTEXITCODE -ne 0) { throw "jar 写入 $($_.Name) 失败" }
}

# 6. 对齐 + 签名
$alignedApk = Join-Path $work 'aligned.apk'
$zipalign = Join-Path $buildTools 'zipalign.exe'
& $zipalign @('-f', '-p', '4', $unsignedApk, $alignedApk)
if ($LASTEXITCODE -ne 0) { throw 'zipalign 失败' }

$outName = "pufinder-v$versionName.apk"
$finalApkFile = [System.IO.Path]::Combine($root, 'dist', $outName)
$apksigner = Join-Path $buildTools 'apksigner.bat'
$signArgs = @('sign', '--ks', $storeFile, '--ks-key-alias', $keyAlias,
    '--ks-pass', "pass:$storePassword", '--key-pass', "pass:$keyPassword",
    '--v1-signing-enabled', 'true', '--v2-signing-enabled', 'true', '--v3-signing-enabled', 'true',
    '--out', $finalApkFile, $alignedApk)
& $apksigner @signArgs
if ($LASTEXITCODE -ne 0) { throw 'apksigner 失败' }

& $apksigner @('verify', '--print-certs', $finalApkFile)
if ($LASTEXITCODE -ne 0) { throw 'APK 签名校验失败' }

# 7. 生成更新清单
$hash = (Get-FileHash $finalApkFile -Algorithm SHA256).Hash.ToLower()
$size = (Get-Item $finalApkFile).Length
$notes = @()
$notesFile = Join-Path $root 'release-notes.txt'
if (Test-Path $notesFile) {
    $notes = @([System.IO.File]::ReadAllLines($notesFile, [System.Text.Encoding]::UTF8) |
        Where-Object { $_.Trim() -ne '' })
}
$latest = [ordered]@{
    versionCode = $versionCode
    versionName = $versionName
    apkUrl      = "/app/$outName"
    sha256      = $hash
    size        = $size
    notes       = $notes
    publishedAt = (Get-Date -Format 'yyyy-MM-dd')
}
$latestPath = [System.IO.Path]::Combine($root, 'dist', 'latest.json')
$latestJson = $latest | ConvertTo-Json -Depth 4
[System.IO.File]::WriteAllText($latestPath, $latestJson,
    (New-Object System.Text.UTF8Encoding($false)))

Write-Output ''
Write-Output "APK: $finalApkFile"
Write-Output ("大小: {0:N2} MB" -f ($size / 1MB))
Write-Output "SHA256: $hash"
Write-Output "清单: $latestPath"
