@echo off
chcp 65001 >nul
rem 戈帷杀 M44 纯鸿蒙版 · 一键签名构建 + 安装（Windows）
setlocal
cd /d "%~dp0.."
echo == 戈帷杀 M44 纯鸿蒙版 ==
echo 工程目录: %CD%

if not exist ".sign\sign-config.json5" (
  echo [提示] 未找到 .sign\sign-config.json5
  echo 推荐：用 DevEco Studio 打开本工程，File ^> Project Structure ^> Signing Configs ^> Automatically generate signature
  echo 命令行：复制 .sign\sign-config.json5.example 为 .sign\sign-config.json5 并填入 AGC 调试签名材料
)

where hvigorw >nul 2>nul
if errorlevel 1 (
  echo [错误] 未找到 hvigorw，请把 HarmonyOS Command Line Tools 的 bin 加入 PATH，或直接用 DevEco Studio 点 Run。
  exit /b 1
)

call hvigorw assembleHap --mode module -p product=default -p buildMode=debug --no-daemon
if errorlevel 1 exit /b 1

set "HAP="
for /f "delims=" %%f in ('dir /b /o:-d "entry\build\default\outputs\default\*.hap" 2^>nul') do (
  if not defined HAP set "HAP=entry\build\default\outputs\default\%%f"
)
if not defined HAP (
  echo [错误] 未找到构建产物 HAP
  exit /b 1
)
echo 产物: %HAP%
certutil -hashfile "%HAP%" SHA256

where hdc >nul 2>nul
if errorlevel 1 (
  echo [提示] 未找到 hdc；安装 DevEco Studio 后执行: hdc install "%HAP%"
) else (
  echo 已连接设备：
  hdc list targets
  echo 正在安装: hdc install "%HAP%"
  hdc install "%HAP%"
  echo [完成] 首次启动请按引导页选择已解压的无名杀本体或夜雨 30G 目录，仅导入一次。
)
endlocal
