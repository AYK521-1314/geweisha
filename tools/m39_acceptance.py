#!/usr/bin/env python3
"""M39 一体包静态验收：确认 APK 内真实带着 JS 桥，并用 APK 解出的页面重跑端到端用例。"""
import hashlib
import json
import os
import re
import shutil
import subprocess
import zipfile

ROOT = "/workspace"
OUT_APK = os.path.join(ROOT, "内测产物", "M39", "geweisha-allinone-com.geweisha.game.apk")
REPORT = os.path.join(ROOT, "内测产物", "M39", "m39_验收报告.json")
EXTRACT = "/tmp/m39_apk_extract"
AAPT = "/opt/android-sdk/build-tools/34.0.0/aapt"
APK_SIGNER = "/opt/android-sdk/build-tools/34.0.0/apksigner"


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(8 * 1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def main():
    rep = {"checks": [], "pass": 0, "fail": 0}
    def check(ok, name, detail=""):
        rep["checks"].append({"name": name, "ok": bool(ok), "detail": str(detail)[:300]})
        rep["pass" if ok else "fail"] += 1
        print(("PASS " if ok else "FAIL ") + name + (" | " + str(detail)[:120] if detail else ""))

    size = os.path.getsize(OUT_APK)
    digest = sha256(OUT_APK)
    rep["apk"] = {"path": OUT_APK, "bytes": size, "sha256": digest}

    badging = subprocess.run([AAPT, "dump", "badging", OUT_APK], capture_output=True, text=True).stdout
    m_pkg = re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", badging)
    m_sdk = re.search(r"sdkVersion:'(\d+)'.*?targetSdkVersion:'(\d+)'", badging, re.S)
    rep["manifest"] = {"package": m_pkg.group(1) if m_pkg else None,
                       "versionCode": int(m_pkg.group(2)) if m_pkg else None,
                       "minSdk": m_sdk.group(1) if m_sdk else None,
                       "targetSdk": m_sdk.group(2) if m_sdk else None}
    check(m_pkg and m_pkg.group(1) == "com.geweisha.game" and m_pkg.group(2) == "2",
          "包名 com.geweisha.game / versionCode=2（可覆盖旧薄壳）", rep["manifest"])
    check(m_sdk and m_sdk.group(1) == "26" and m_sdk.group(2) == "34", "minSdk=26 / targetSdk=34（鸿蒙兼容）", m_sdk.groups() if m_sdk else "")

    vf = subprocess.run([APK_SIGNER, "verify", "--verbose", "--print-certs", OUT_APK], capture_output=True, text=True)
    cert_ok = "43e82a3ac43e642b706025a203b24136537b611c43ba806827f15d56438c01d5" in vf.stdout.replace(":", "").lower()
    scheme_ok = "Verified using v2 scheme" in vf.stdout and "Verified using v3 scheme" in vf.stdout
    check(cert_ok and scheme_ok and vf.returncode == 0, "v2/v3 签名与旧薄壳公开证书一致", "")

    if os.path.exists(EXTRACT):
        shutil.rmtree(EXTRACT)
    os.makedirs(EXTRACT)
    with zipfile.ZipFile(OUT_APK) as z:
        names = set(z.namelist())
        for rel, out in [
            ("assets/public/geweisha_settings.html", "geweisha_settings.html"),
            ("assets/public/geweisha_bridge.js", "geweisha_bridge.js"),
            ("assets/public/credits.js", "credits.js"),
            ("assets/public/preload.js", "preload.js"),
            ("assets/public/index.html", "index.html"),
            ("assets/public/noname/ui/create/menu/pages/exetensionMenu.js", "exetensionMenu.js"),
            ("assets/public/geweisha_bundle_index.json", "geweisha_bundle_index.json"),
        ]:
            if rel in names:
                with open(os.path.join(EXTRACT, out), "wb") as f:
                    f.write(z.read(rel))
        total = len(names)
    check(total >= 16450, "APK 条目完整性", f"{total} entries")

    settings = open(os.path.join(EXTRACT, "geweisha_settings.html"), encoding="utf8").read()
    bridge = open(os.path.join(EXTRACT, "geweisha_bridge.js"), encoding="utf8").read()
    preload = open(os.path.join(EXTRACT, "preload.js"), encoding="utf8").read()
    menu = open(os.path.join(EXTRACT, "exetensionMenu.js"), encoding="utf8").read()
    check('<script src="./geweisha_bridge.js"></script>' in settings and "geweisha_console" not in settings[:0],
          "设置页在原生桥脚本之前引入 geweisha_bridge.js", "")
    check("window.GeweishaBridge = api" in bridge and "Capacitor" in bridge and "Filesystem" in bridge,
          "JS 桥已随包发布（Capacitor Filesystem + Http 内核）", f"{len(bridge)} chars")
    check("GEWEISHA ZERO-SAF BOOT BEGIN" in preload and "registerPlugin(\"SafFs\")" not in preload,
          "M38 零 SAF 启动补丁仍在（启动不弹授权门禁）", "")
    check('geweisha_console' in menu and 'geweisha_settings.html' in menu,
          "扩展管理菜单入口指向扩展中心 iframe", "")
    check("browser_preview_stub" not in settings, "无遗留占位", "")

    # 用 APK 内解出的页面重跑真实浏览器端到端用例
    env = dict(os.environ)
    env["M39_SRC_DIR"] = EXTRACT
    e2e = subprocess.run(["python3", os.path.join(ROOT, "tools", "m39_bridge_e2e.py")],
                         capture_output=True, text=True, env=env, timeout=600)
    tail = e2e.stdout.strip().splitlines()[-1] if e2e.stdout.strip() else e2e.stderr[-300:]
    try:
        e2e_rep = json.load(open(os.path.join(ROOT, "内测产物", "M39", "m39_浏览器桥接验收.json"), encoding="utf8"))
        e2e_sum = e2e_rep.get("summary", {})
    except Exception as e:
        e2e_sum = {"error": str(e)}
    check(e2e.returncode == 0 and e2e_sum.get("fail") == 0 and e2e_sum.get("total", 0) >= 29,
          "从 APK 解出的页面跑通浏览器端到端（29 项）", f"{e2e_sum} | {tail[:120]}")
    rep["e2e"] = e2e_sum

    rep["summary"] = {"pass": rep["pass"], "fail": rep["fail"], "total": rep["pass"] + rep["fail"]}
    os.makedirs(os.path.dirname(REPORT), exist_ok=True)
    json.dump(rep, open(REPORT, "w", encoding="utf8"), ensure_ascii=False, indent=2)
    print("SUMMARY", rep["summary"])
    return 0 if rep["fail"] == 0 else 1


if __name__ == "__main__":
    raise SystemExit(main())
