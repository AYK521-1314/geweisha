#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""M32 离线验收：BackendAdapter 契约/回落/限流、schema 平移、云函数语法、部署件与合规门禁。"""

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
    sql = (CB / "schema" / "m32_schema.sql").read_text(encoding="utf-8")
    cols = json.loads((CB / "schema" / "collections.json").read_text(encoding="utf-8"))
    supa = (ROOT / "deploy" / "supabase" / "m10_schema.sql").read_text(encoding="utf-8")
    supa += (ROOT / "deploy" / "supabase" / "m27_room_ext_roster.sql").read_text(encoding="utf-8")
    supa_tables = set(re.findall(r"create table if not exists public\.([a-z_]+)", supa))
    cb_tables = set(re.findall(r"create table if not exists public\.([a-z_]+)", sql))
    missing = sorted(supa_tables - cb_tables)
    coll_names = {c["name"] for c in cols["collections"]}
    return {"pass": not missing and cb_tables <= coll_names and set(cols["realtime"]) <= coll_names,
            "supabase_tables": sorted(supa_tables), "cloudbase_tables": sorted(cb_tables),
            "missing": missing, "realtime": cols["realtime"]}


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
    rc_rc = json.loads((CB / "cloudbaserc.json").read_text(encoding="utf-8"))
    no_secret = ("YOUR_SECRET_ID" in rc_mcp["headers"]["X-TencentCloud-SecretId"]
                 and "YOUR_SECRET_KEY" in rc_mcp["headers"]["X-TencentCloud-SecretKey"]
                 and "{{CLOUDBASE_ENV_ID}}" == rc_rc["envId"])
    return {"pass": all(x["ok"] for x in syntax) and rc_bash == 0 and rc_srv == 0 and rc_docker and no_secret,
            "functions": syntax, "bash_ok": rc_bash == 0, "server_ok": rc_srv == 0,
            "dockerfile": rc_docker, "no_secret_in_repo": no_secret,
            "errors": [err_bash.strip()[:200], err_srv.strip()[:200]]}


def check_config_and_docs():
    render = (ROOT / "render.yaml").read_text(encoding="utf-8")
    upstream = (CB / "UPSTREAM.txt").read_text(encoding="utf-8")
    guide = (ROOT / "docs" / "m32_cloudbase_backend.md").read_text(encoding="utf-8")
    ignore = (ROOT / ".gitignore").read_text(encoding="utf-8")
    sel = (ADAPTER / "src" / "selector.mjs").read_text(encoding="utf-8")
    return {"pass": ("海外备用源" in render and "CloudBase" in upstream and "未实际开通" in guide
                     and ".mcp.json" in ignore and "GEWEISHA_BACKEND_FALLBACK" in sel),
            "render_marked_backup": "海外备用源" in render,
            "upstream_signed": "CloudBase-MCP" in upstream,
            "unexecuted_declared": "未实际开通" in guide,
            "credentials_ignored": ".mcp.json" in ignore and "cloudbaserc.json" in ignore}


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
              "unexecuted": ["CloudBase 环境开通与 MCP 实连", "国内/鸿蒙真机登录 ≤2s 与云存档 E2E",
                             "双设备 CloudBase 云托管联机全链路", "Supabase 备用源云端回落实测"]}
    p = ROOT / "内测产物" / "M32" / "m32_验收报告.json"
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False, indent=2))
    return 0 if report["PASS"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
