#!/usr/bin/env bash
# M32：已部署 CloudBase 环境的执行端对接校验（非重复部署脚本）
# 环境信息来源：CloudBase环境对接文档_20270101.md；所有密钥只走运行时，绝不入库。
# 用法：bash deploy/cloudbase/deploy_cloudbase.sh
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"

ENV_FILE="deploy/cloudbase/cloudbase_env.json"
echo "[1/4] 校验已部署环境配置：${ENV_FILE}"
python3 - <<'PY'
import json, re
p = "deploy/cloudbase/cloudbase_env.json"
raw = open(p, encoding="utf-8").read()
d = json.loads(raw)
assert d["envId"] == "relative-catshark-d8d9pidcf8c875"
assert d["runtimeMode"] == "postgresql"
assert d["gameServer"]["serverName"] == "noname-server"
assert len(d["tables"]) == 6
assert not re.search(r'AKID[A-Za-z0-9]{10,}|"(?:SecretKey|secret_key|access_token)"\s*:\s*"[^"]+"', raw), "发现疑似密钥"
print("环境配置一致：", d["alias"], d["region"], d["migration"], "WSS:", d["gameServer"]["wssUrl"])
PY

echo "[2/4] 校验云存档/登录/容器端点配置"
python3 tools/m32_cloudbase_live.py --check-only

echo "[3/4] 校验 PG 表契约与合规门禁"
test -f deploy/cloudbase/schema/m32_schema.sql
test -f deploy/cloudbase/schema/collections.json
python3 tools/check_banned_assets.py | tail -n 1

echo "[4/4] 完成。线上容器 noname-server-003 已部署；如需调秒连，在控制台将 MinNum 由 0 调为 1。"
