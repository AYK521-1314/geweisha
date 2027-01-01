#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""M32 离线验收：BackendAdapter 契约/回落/限流、已部署 PG 表映射、云函数语法、部署件与合规门禁。"""

from __future__ import annotations

import json
import re
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ADAPTER = ROOT / "deploy" / "backend-adapter"
CB = ROOT / "deploy" / "cloudbase"


def run(cmd, cwd=None, timeout=120):
    p = subprocess.run(cmd, cwd=cwd or ROOT, capture_output=True, text=True, timeout=timeout)
    return p.returncode, p.stdout, p.stderr


def check_adapter():
    rc, out, err = run(["npm", "test"], cwd=ADAPTER)
    m = re.search(r"# pass (\d+)\n# fail (\d+)", out)
    return {"pass": rc == 0 and bool(m and int(m.group(2)) == 0),
            "passed": int(m.group(1)) if m else 0, "failed": int(m.group(2)) if m else -1,
            "error": err.strip()[:300] if rc != 0 else ""}


def check_schema():
    env = json.loads((CB / "cloudbase_env.json").read_text(encoding="utf-8"))
    sql = (CB / "schema" / "m32_schema.sql").read_text(encoding="utf-8")
    cols = json.loads((CB / "schema" / "collections.json").read_text(encoding="utf-8"))
    deployed = env["tables"]
    mapped = [c["name"] for c in cols["collections"]]
    mentioned = [t for t in deployed if t in sql]
    return {"pass": (deployed == mapped == mentioned
                     and env["runtimeMode"] == "postgresql"
                     and env["migration"] == "20270101163000"
                     and "create table" not in sql.lower()
                     and cols["websocket"]["url"] == env["gameServer"]["wssUrl"]),
            "runtimeMode": env["runtimeMode"], "migration": env["migration"],
            "deployed_tables": deployed, "mapped_tables": mapped, "contract_tables": mentioned,
            "websocket": cols["websocket"]["url"]}


def check_scripts():
    files = list((CB / "functions").glob("*/index.js"))
    syntax = []
    for f in files:
        rc, _, err = run(["node", "--check", str(f)])
        syntax.append({"file": str(f.relative_to(ROOT)), "ok": rc == 0, "err": err.strip()[:200]})
    rc_bash, _, err_bash = run(["bash", "-n", str(CB / "deploy_cloudbase.sh")])
    rc_srv, _, err_srv = run(["node", "--check", str(ROOT / "deploy" / "noname-server" / "src" / "entry.mjs")])
    rc_docker = (CB / "container" / "Dockerfile").exists()
    rc_mcp = json.loads((CB / "mcp_config.template.json").read_text(encoding="utf-8"))["mcpServers"]["cloudbase"]
    env_file = CB / "cloudbase_env.json"
    env_text = env_file.read_text(encoding="utf-8")
    rc_path = CB / "cloudbaserc.json"  # 被 .gitignore 忽略，仅在本地存在时做一致性校验
    rc_json = rc_path.read_text(encoding="utf-8") if rc_path.is_file() else ""
    rc_ok = (not rc_json or json.loads(rc_json)["envId"] == json.loads(env_text)["envId"])
    no_secret = ("YOUR_SECRET_ID" in rc_mcp["headers"]["X-TencentCloud-SecretId"]
                 and "YOUR_SECRET_KEY" in rc_mcp["headers"]["X-TencentCloud-SecretKey"]
                 and rc_ok
                 and not re.search(r'AKID[A-Za-z0-9]{10,}|"(?:SecretKey|secret_key|access_token)"\s*:\s*"[^"]+"',
                                   env_text + rc_json))
    return {"pass": all(x["ok"] for x in syntax) and rc_bash == 0 and rc_srv == 0 and rc_docker and no_secret,
            "functions_draft_syntax": syntax, "bash_ok": rc_bash == 0, "server_ok": rc_srv == 0,
            "dockerfile": rc_docker, "no_secret_in_repo": no_secret,
            "errors": [err_bash.strip()[:200], err_srv.strip()[:200]]}


def check_config_and_docs():
    render = (ROOT / "render.yaml").read_text(encoding="utf-8")
    upstream = (CB / "UPSTREAM.txt").read_text(encoding="utf-8")
    guide = (ROOT / "docs" / "m32_cloudbase_backend.md").read_text(encoding="utf-8")
    ignore = (ROOT / ".gitignore").read_text(encoding="utf-8")
    sel = (ADAPTER / "src" / "selector.mjs").read_text(encoding="utf-8")
    live = ROOT / "内测产物" / "M32" / "m32_cloudbase_对接报告.json"
    live_pass = live.is_file() and json.loads(live.read_text(encoding="utf-8")).get("PASS") is True
    e2e = ROOT / "内测产物" / "M32" / "m32_cloudbase_E2E报告.json"
    e2e_pass = e2e.is_file() and json.loads(e2e.read_text(encoding="utf-8")).get("PASS") is True
    return {"pass": ("海外备用源" in render and "CloudBase-MCP" in upstream
                     and "已部署环境" in guide and "未实测" in guide
                     and ".mcp.json" in ignore and "GEWEISHA_BACKEND_FALLBACK" in sel
                     and live_pass and e2e_pass),
            "render_marked_backup": "海外备用源" in render,
            "upstream_signed": "CloudBase-MCP" in upstream,
            "deployed_env_declared": "已部署环境" in guide,
            "credentials_ignored": ".mcp.json" in ignore and "cloudbaserc.json" in ignore,
            "live_report_pass": live_pass, "e2e_report_pass": e2e_pass}


def main():
    checks = {
        "adapter": check_adapter(),
        "schema_mapping": check_schema(),
        "deploy_scripts": check_scripts(),
        "config_and_docs": check_config_and_docs(),
    }
    rc, out, err = run(["python3", "tools/check_banned_assets.py"])
    checks["compliance"] = {"pass": rc == 0, "tail": (out.strip().splitlines() or [err.strip()])[-1]}
    report = {"PASS": all(v.get("pass") for v in checks.values()), "checks": checks,
              "unexecuted": ["管理员清理早期 E2E 写测残留的 2 条 room_messages（id=1,2）",
                             "双设备 Android/HarmonyOS 真机 CloudBase WSS 联机全链路与换设备恢复",
                             "邮箱验证码注册/登录全链路（发信已实测通过，App 未接 OTP UI）",
                             "Supabase 备用源云端回落实测（默认不部署）"]}
    p = ROOT / "内测产物" / "M32" / "m32_验收报告.json"
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False, indent=2))
    return 0 if report["PASS"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
