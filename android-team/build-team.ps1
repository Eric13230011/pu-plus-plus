$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent

# 默认使用仓库根目录 .build/jdk-17.0.2（如存在）；也可自行设置 PU_JDK
if (-not $env:PU_JDK) {
    $defaultJdk = Join-Path $root '.build\jdk-17.0.2'
    if (Test-Path $defaultJdk) { $env:PU_JDK = $defaultJdk }
}

$python = $env:PU_PYTHON
if (-not $python) {
    $cmd = Get-Command python -ErrorAction SilentlyContinue
    if (-not $cmd) { throw '找不到 Python 3，请安装 Python 3.9+ 或设置 PU_PYTHON' }
    $python = $cmd.Source
}

& $python (Join-Path $PSScriptRoot 'build.py')
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
