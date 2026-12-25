@echo off
chcp 65001 >nul
cd /d "%~dp0"
where bun >nul 2>nul
if errorlevel 1 (
  echo 未找到 bun，请先安装 Bun: https://bun.sh
  pause
  exit /b 1
)
echo 正在启动，请打开 http://localhost:8787/
echo 关闭本窗口即停止服务。
bun serve.js
pause
