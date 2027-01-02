#!/usr/bin/env bash
# 戈帷杀 M44 纯鸿蒙版 · 一键签名构建 + 安装（Linux / macOS）
# 前置：在 .sign/sign-config.json5 填好 AGC 调试签名材料（可由 DevEco Studio 自动签名生成）
set -e

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

echo "== 戈帷杀 M44 纯鸿蒙版 =="
echo "工程目录: $ROOT"

# 1) 检查签名材料
if [ ! -f "$ROOT/.sign/sign-config.json5" ]; then
  echo "[提示] 未找到 .sign/sign-config.json5"
  if [ -f "$ROOT/.sign/sign-config.json5.example" ]; then
    echo "请复制并填写：cp .sign/sign-config.json5.example .sign/sign-config.json5"
    echo "或直接用 DevEco Studio 打开本工程 → File > Project Structure > Signing Configs > Automatically generate signature"
  fi
  echo "[回退] 本次仅构建无签名 HAP 供检查，不能直接安装到真机。"
fi

# 2) 定位 hvigorw
HVIGORW=""
if command -v hvigorw >/dev/null 2>&1; then
  HVIGORW="$(command -v hvigorw)"
elif [ -n "$DEVECO_HOME" ] && [ -f "$DEVECO_HOME/tools/ohpm/bin/hvigorw" ]; then
  HVIGORW="$DEVECO_HOME/tools/ohpm/bin/hvigorw"
elif [ -f "/tmp/hos-clt/command-line-tools/bin/hvigorw" ]; then
  HVIGORW="/tmp/hos-clt/command-line-tools/bin/hvigorw"
fi
if [ -z "$HVIGORW" ]; then
  echo "[错误] 未找到 hvigorw，请将 HarmonyOS Command Line Tools 的 bin 加入 PATH，或用 DevEco Studio 打开工程点 Run。"
  exit 1
fi
export PATH="$(dirname "$HVIGORW"):$PATH"
echo "工具链: $HVIGORW"

# 3) 构建
"$HVIGORW" assembleHap --mode module -p product=default -p buildMode=debug --no-daemon

OUT="$ROOT/entry/build/default/outputs/default"
HAP="$(ls -t "$OUT"/*.hap 2>/dev/null | head -1 || true)"
if [ -z "$HAP" ]; then
  echo "[错误] 未找到构建产物 HAP"
  exit 1
fi
echo "产物: $HAP"
sha256sum "$HAP" 2>/dev/null || shasum -a 256 "$HAP" 2>/dev/null || true

# 4) 安装（若有真机接入）
if command -v hdc >/dev/null 2>&1; then
  echo "已连接设备:"
  hdc list targets
  if hdc list targets | grep -qEv '^(\[Empty\]|Empty|$)'; then
    echo "正在安装: hdc install $HAP"
    hdc install "$HAP"
    echo "[完成] 首次启动请按引导页选择已解压的无名杀本体或夜雨 30G 目录，仅导入一次。"
  else
    echo "[提示] 未检测到已连接设备；接上手机并开启 USB 调试后，执行: hdc install \"$HAP\""
  fi
else
  echo "[提示] 未找到 hdc；请安装 DevEco Studio / Command Line Tools 后执行: hdc install \"$HAP\""
fi
