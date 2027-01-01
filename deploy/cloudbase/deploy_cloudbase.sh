#!/usr/bin/env bash
# M32：CloudBase 国内主后端可复跑部署脚本（凭据只走环境变量，不写入仓库）
# 前置：开通 CloudBase 免费个人版环境，安装 @cloudbase/cli（npm i -g @cloudbase/cli）
# 用法：CLOUDBASE_ENV_ID=xxx TENCENTCLOUD_SECRET_ID=xxx TENCENTCLOUD_SECRET_KEY=xxx bash deploy/cloudbase/deploy_cloudbase.sh
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"

: "${CLOUDBASE_ENV_ID:?请先开通 CloudBase 环境并设置 CLOUDBASE_ENV_ID}"
: "${TENCENTCLOUD_SECRET_ID:?请设置 TENCENTCLOUD_SECRET_ID}"
: "${TENCENTCLOUD_SECRET_KEY:?请设置 TENCENTCLOUD_SECRET_KEY}"

if ! command -v tcb >/dev/null 2>&1; then
  echo "未安装 @cloudbase/cli：npm i -g @cloudbase/cli" >&2
  exit 2
fi

echo "[1/5] 校验 CloudBase 鉴权（凭据走 TENCENTCLOUD_SECRET_ID/KEY 环境变量；也可用 deploy/cloudbase/mcp_config.template.json 经 MCP OAuth 授权）"
export TENCENTCLOUD_SECRET_ID TENCENTCLOUD_SECRET_KEY
tcb env list --envId "$CLOUDBASE_ENV_ID"

echo "[2/5] 生成含环境 ID 的临时 cloudbaserc"
RC="$(mktemp)"
trap 'rm -f "$RC"' EXIT
sed "s/{{CLOUDBASE_ENV_ID}}/${CLOUDBASE_ENV_ID}/g" deploy/cloudbase/cloudbaserc.json > "$RC"
cp "$RC" cloudbaserc.json
trap 'rm -f "$ROOT/cloudbaserc.json"' EXIT

echo "[3/5] 部署数据库表结构与集合权限（手动/MCP 执行 SQL；此处仅校验文件存在）"
test -f deploy/cloudbase/schema/m32_schema.sql
test -f deploy/cloudbase/schema/collections.json

echo "[4/5] 部署云函数（auth-login / save-sync / room-chat / quota-guard）"
for fn in auth-login save-sync room-chat quota-guard; do
  tcb fn deploy "$fn" --envId "$CLOUDBASE_ENV_ID" --force
done

echo "[5/5] 部署 Cloud Run 联机容器（无名杀 v1.11.7 官方 Node 联机服务端）"
tcb run deploy geweisha-noname-server \
  --envId "$CLOUDBASE_ENV_ID" \
  --dockerfile deploy/cloudbase/container/Dockerfile \
  --port 8080 --force

echo "完成。国内默认后端：CloudBase；Supabase 保留为海外备用源。"
