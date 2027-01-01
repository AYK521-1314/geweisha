#!/usr/bin/env bash
# M27：把官方无名杀联机服务端部署到 Render 免费实例（0 元档）
# 需要环境变量 RENDER_API_KEY（不要在仓库或聊天中明文保存）。
# 也可直接在 Render Dashboard -> New -> Blueprint 选择仓库根目录 render.yaml（含本服务与 M10 服务）。
set -euo pipefail
cd "$(dirname "$0")/../.."

SERVICE_NAME="${SERVICE_NAME:-geweisha-noname-server}"
REPO_URL="${REPO_URL:-https://github.com/AYK521-1314/geweisha.git}"
BRANCH="${BRANCH:-main}"

if [ -z "${RENDER_API_KEY:-}" ]; then
  echo "未设置 RENDER_API_KEY；请在 Render Dashboard 通过 render.yaml Blueprint 部署，或先 export RENDER_API_KEY 后重跑。"
  echo "预期公网地址：wss://${SERVICE_NAME}.onrender.com"
  exit 2
fi

payload=$(python3 - "$SERVICE_NAME" "$REPO_URL" "$BRANCH" <<'PY'
import json,sys
name,repo,branch=sys.argv[1:4]
print(json.dumps({
  "type":"web","name":name,"runtime":"docker","plan":"free",
  "repo":repo,"branch":branch,
  "dockerfilePath":"deploy/noname-server/Dockerfile",
  "dockerContext":"deploy/noname-server",
  "healthCheckPath":"/api/health",
  "envVars":[
    {"key":"PORT","value":"8080"},
    {"key":"MAX_CLIENTS","value":"160"},
    {"key":"MAX_ROOMS","value":"48"},
    {"key":"MAX_ROOM_MEMBERS","value":"8"},
    {"key":"MAX_PER_IP","value":"6"},
  ],
}))
PY
)

curl -fsS -X POST "https://api.render.com/v1/services" \
  -H "Authorization: Bearer ${RENDER_API_KEY}" \
  -H "Content-Type: application/json" \
  -d "$payload" | python3 -c 'import sys,json; d=json.load(sys.stdin); print("created:",d.get("name"),d.get("id"),"url: wss://"+(d.get("name") or "")+".onrender.com")'
