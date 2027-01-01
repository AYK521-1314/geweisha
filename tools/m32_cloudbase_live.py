#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""M32 CloudBase 真连验收与执行端对接校验（只读，不写入任何线上数据）。

用法：python3 tools/m32_cloudbase_live.py [--check-only]
- 真连项：CloudRun WSS 握手（调用真实 CloudBaseAdapter.probe，含 2s 内 key 命令）+ HTTP 网关可达性
- 一致性：cloudbase_env.json / cloudbaserc.json / Android PresetConfig / 导入页 / PG 6 表
- 不执行登录与存档写入：需用户在控制台启用邮箱登录并提供真实账号 token，绝不伪造或入库密钥
"""

from __future__ import annotations

import json
import subprocess
import sys
import urllib.error
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ENV = ROOT / "deploy" / "cloudbase" / "cloudbase_env.json"


def run(cmd, cwd=None, timeout=120):
    p = subprocess.run(cmd, cwd=cwd or ROOT, capture_output=True, text=True, timeout=timeout)
    return p.returncode, p.stdout, p.stderr


def check_config(dest):
    cfg = json.loads(ENV.read_text(encoding="utf-8"))
    rc = json.loads((ROOT / "deploy" / "cloudbase" / "cloudbaserc.json").read_text(encoding="utf-8"))
    coll = json.loads((ROOT / "deploy" / "cloudbase" / "schema" / "collections.json").read_text(encoding="utf-8"))
    preset = (ROOT / "src" / "core" / "src" / "main" / "java" / "com" / "sgsreplica" / "core" / "extslot" / "PresetConfig.java").read_text(encoding="utf-8")
    page = (ROOT / "src" / "android-build" / "hall_assets" / "m26_import" / "index.html").read_text(encoding="utf-8")
    wss = cfg["gameServer"]["wssUrl"]
    api = cfg["endpoints"]["httpApiBase"]
    import re
    env_text = ENV.read_text(encoding="utf-8")
    no_secret = not re.search(r'AKID[A-Za-z0-9]{10,}|"(?:SecretKey|secret_key|access_token)"\s*:\s*"[^"]+"', env_text)
    ok = (
        cfg["envId"] == "relative-catshark-d8d9pidcf8c875"
        and cfg["rls"]["enabled"] is True
        and cfg["rls"]["migration"] == "20270101171000"
        and set(cfg["rls"]["policies"]) == set(cfg["tables"])
        and cfg["gameServerMaxNum"] == 5
        and rc["envId"] == cfg["envId"]
        and rc["cloudrun"][0]["wssUrl"] == wss
        and cfg["tables"] == ["profiles", "saves", "matches", "rooms", "room_messages", "friends"]
        and [c["name"] for c in coll["collections"]] == cfg["tables"]
        and wss in preset and wss in page
        and api.startswith("https://") and cfg["envId"] in api
        and no_secret
    )
    dest["config_consistency"] = {"pass": ok, "envId": cfg["envId"], "region": cfg["region"],
                                  "runtimeMode": cfg["runtimeMode"], "migration": cfg["migration"],
                                  "tables": cfg["tables"], "wssUrl": wss, "httpApiBase": api,
                                  "no_secret_in_repo": no_secret}
    return cfg


def check_live_wss(dest, cfg):
    js = (
        'import("./src/CloudBaseAdapter.mjs").then(async ({CloudBaseAdapter})=>{'
        'const r=await new CloudBaseAdapter({}).probe();'
        'console.log(JSON.stringify(r));'
        'process.exit(r.ok?0:1)}).catch(e=>{console.error(String(e));process.exit(1)})'
    )
    rc, out, err = run(["node", "-e", js], cwd=ROOT / "deploy" / "backend-adapter", timeout=25)
    try:
        probe = json.loads(out.strip().splitlines()[-1])
    except Exception:
        probe = {"ok": False, "reason": (err or out).strip()[:300]}
    dest["wss_live_probe"] = {"pass": rc == 0 and probe.get("ok") is True, **probe}
    return probe


def check_live_gateway(dest, cfg):
    url = cfg["endpoints"]["rdbRest"] + "/profiles?select=id&limit=1"
    try:
        req = urllib.request.Request(url, headers={"Accept": "application/json"})
        with urllib.request.urlopen(req, timeout=10) as r:
            status, body = r.status, r.read(200).decode("utf-8", "replace")
    except urllib.error.HTTPError as e:
        status, body = e.code, e.read(200).decode("utf-8", "replace")
    except Exception as e:
        status, body = 0, str(e)
    # 401 = 网关解析/TLS/路由均正常，仅缺登录 AccessToken；200 = 表可匿名读（异常开放）
    ok = status in (401, 403)
    dest["http_gateway_probe"] = {"pass": ok, "url": url, "http_status": status,
                                  "meaning": "网关可达，需用户登录 AccessToken（未注入凭据）" if ok else "网关未返回预期鉴权状态",
                                  "body_excerpt": body[:140]}


def check_adapter(dest):
    rc, out, err = run(["npm", "test"], cwd=ROOT / "deploy" / "backend-adapter", timeout=60)
    import re
    m = re.search(r"# pass (\d+)\n# fail (\d+)", out)
    passed = int(m.group(1)) if m else -1
    failed = int(m.group(2)) if m else -1
    dest["adapter_unit_tests"] = {"pass": rc == 0 and failed == 0, "passed": passed, "failed": failed}


def main():
    dest = {}
    cfg = check_config(dest)
    check_live_wss(dest, cfg)
    check_live_gateway(dest, cfg)
    check_adapter(dest)
    rc, out, _ = run(["python3", "tools/check_banned_assets.py"])
    dest["compliance"] = {"pass": rc == 0, "tail": (out.strip().splitlines() or [""])[-1]}
    report = {
        "PASS": all(v.get("pass") for v in dest.values()),
        "checks": dest,
        "unexecuted": [
            "管理员清理早期 E2E 写测残留的 2 条 room_messages（id=1,2；RLS 无 DELETE 策略）",
            "双设备 Android / HarmonyOS 真机 CloudBase WSS 联机全链路与换设备云存档恢复",
            "邮箱验证码注册/登录全链路（发信已实测通过，未在 App 内接 OTP UI）",
        ],
    }
    p = ROOT / "内测产物" / "M32" / "m32_cloudbase_对接报告.json"
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False, indent=2))
    return 0 if report["PASS"] else 1


if __name__ == "__main__":
    sys.exit(main())
