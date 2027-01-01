#!/usr/bin/env python3
"""M30 只读官方端点探测：无凭据、无登录、不读取任何用户网盘数据。"""
import json
import urllib.error
import urllib.request
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "内测产物/M30/m30_官方端点探测.json"
UA = "pan.baidu.com"

URLS = [
    ("oauth_device_code", "https://openapi.baidu.com/oauth/2.0/device/code?response_type=device_code&client_id=&scope=basic%2Cnetdisk"),
    ("xpan_file_list", "https://pan.baidu.com/rest/2.0/xpan/file?method=list&dir=/&access_token=invalid"),
]

checks = {}
for name, url in URLS:
    req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept": "application/json"})
    try:
        with urllib.request.urlopen(req, timeout=10) as r:
            body = r.read().decode("utf-8", "replace")
            status = r.status
    except urllib.error.HTTPError as e:
        body = e.read().decode("utf-8", "replace")
        status = e.code
    except Exception as e:
        checks[name] = {"pass": False, "error": f"{type(e).__name__}: {e}"}
        continue
    parsed = None
    try:
        parsed = json.loads(body)
    except Exception:
        pass
    if name == "oauth_device_code":
        ok = status == 400 and isinstance(parsed, dict) and parsed.get("error") == "invalid_request"
    else:
        ok = status == 200 and isinstance(parsed, dict) and "errno" in parsed
    checks[name] = {"pass": ok, "http": status, "host": url.split("/")[2], "response": body[:200]}

# 本地白名单在 Java 单测中已验证；此处记录只读探测不做任何授权与下载
report = {
    "milestone": "M30 官方端点只读探测",
    "at": datetime.now(timezone.utc).astimezone().isoformat(timespec="seconds"),
    "PASS": all(v["pass"] for v in checks.values()),
    "no_credentials_used": True,
    "no_user_data_read": True,
    "checks": checks,
    "unexecuted": [
        "真实用户百度网盘扫码授权 / 文件列表读取 / 会员速度下载与导入（需开放平台 AppKey/SecretKey 与真机）",
    ],
}
OUT.parent.mkdir(parents=True, exist_ok=True)
OUT.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
print(json.dumps(report, ensure_ascii=False, indent=2))
raise SystemExit(0 if report["PASS"] else 1)
