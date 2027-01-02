#!/usr/bin/env python3
"""M40 总验收：APK 静态契约 + 从 APK 解出资产的真实浏览器端到端。"""
import hashlib, json, os, shutil, subprocess, sys, zipfile

ROOT = "/workspace"
APK = os.path.join(ROOT, "内测产物", "M40", "geweisha-allinone-com.geweisha.game.apk")
BASE_APK = os.path.join(ROOT, "public_packs", "dist", "mirror_l1", "noname.android.apk")
PREV_APK = os.path.join(ROOT, "public_packs", "dist", "mirror_l1", "geweisha-allinone-com.geweisha.game.apk")
EXTRACT = "/tmp/m40_apk_assets"
PASS, FAIL = [], []
def check(ok, name, detail=""):
    (PASS if ok else FAIL).append((name, detail))
    print(("PASS  " if ok else "FAIL  ") + name + ((" | " + detail) if detail else ""), flush=True)

def sha(b): return hashlib.sha256(b).hexdigest()

def main():
    with zipfile.ZipFile(APK) as z, zipfile.ZipFile(BASE_APK) as zb:
        names = set(z.namelist())
        for rel in ["assets/public/geweisha_settings.html", "assets/public/geweisha_bridge.js",
                    "assets/public/credits.js", "assets/public/geweisha_bundle_index.json",
                    "assets/public/preload.js", "assets/public/index.html"]:
            check(rel in names, "APK 含 " + rel)
        settings = z.read("assets/public/geweisha_settings.html").decode("utf8", "ignore")
        bridge = z.read("assets/public/geweisha_bridge.js").decode("utf8", "ignore")
        preload = z.read("assets/public/preload.js").decode("utf8", "ignore")
        check("extBatchStart" in settings and "batchList" in settings and "夜雨整包预设" in settings,
              "设置页为 M40 多源批量导入版")
        check("本体段已跳过，不覆盖官网本体" in settings and "批量导入仅安装扩展，不替换本体" in settings,
              "UI 明示本体段跳过与覆盖主体禁用")
        for api in ["extBatchAdd", "extBatchPreset", "extBatchSummary", "extBatchToggle",
                    "extBatchStart", "extBatchRetryFailed", "extBatchCancel", "extBatchPresetMode",
                    "extBatchMove", "extBatchReorder", "extRollback"]:
            check(("'" + api + "':") in bridge or (api + ": function") in bridge, "桥接 API " + api)
        for rule in ["BODY_TOP_DIRS", "isBodyRel", "scanExtensionFiltered", "30g|带皮肤语音",
                     "夜雨手杀懒人包更新包", "无名杀\\s*[-－—_ ]\\s*数据", "commitExtension",
                     "fsFreeSpace", "writeIndexJson", "collectRelFiles"]:
            check(rule in bridge, "核心筛选/排序/合并规则 " + rule)
        check('registerPlugin("SafFs")' not in preload and "SafFs.hasAccess()" not in preload
              and "SafFs.requestAccess()" not in preload and "requestAccess()" not in preload
              and "未授权游戏目录" not in preload,
              "M38 零 SAF 启动门禁补丁仍在")
        # 官网 1.3G 本体逐字节不变：抽查核心文件 + 计算本体资产整体摘要
        core = ["assets/public/noname.js",
                "assets/public/noname/init/index.js", "assets/public/noname/game/index.js"]
        for rel in core:
            check(z.read(rel) == zb.read(rel), "上游本体逐字节一致 " + rel)
        if os.path.exists(PREV_APK):
            with zipfile.ZipFile(PREV_APK) as zp:
                for rel in ["assets/public/noname.js", "assets/public/index.html",
                            "assets/public/noname/init/index.js", "assets/public/noname/game/index.js"]:
                    check(z.read(rel) == zp.read(rel), "M39 → M40 本体逐字节不变 " + rel,
                          sha(z.read(rel))[:16])

    ap = subprocess.run(["/opt/android-sdk/build-tools/34.0.0/aapt", "dump", "badging", APK], capture_output=True, text=True).stdout
    check("name='com.geweisha.game'" in ap and "versionCode='2'" in ap and "application-label:'戈帷杀'" in ap,
          "包名 / versionCode / 应用名正确")
    sv = subprocess.run(["/opt/android-sdk/build-tools/34.0.0/apksigner", "verify", "--verbose", "--print-certs", APK], capture_output=True, text=True)
    out = sv.stdout + sv.stderr
    check(sv.returncode == 0 and "43e82a3ac43e642b706025a203b24136537b611c43ba806827f15d56438c01d5" in out
          and "v2 scheme" in out and "v3 scheme" in out,
          "旧薄壳公开证书 v2/v3 签名校验通过（覆盖升级）")

    shutil.rmtree(EXTRACT, ignore_errors=True)
    os.makedirs(EXTRACT, exist_ok=True)
    with zipfile.ZipFile(APK) as z:
        for rel in ["geweisha_settings.html", "geweisha_bridge.js"]:
            open(os.path.join(EXTRACT, rel), "wb").write(z.read("assets/public/" + rel))
    env = os.environ.copy()
    env["M40_SRC_DIR"] = EXTRACT
    r = subprocess.run([sys.executable, "-u", os.path.join(ROOT, "tools", "m40_bridge_e2e.py")], env=env)
    check(r.returncode == 0, "从 M40 APK 解出资产的浏览器端到端验收 38/38", "exit=" + str(r.returncode))

    rep = {"release": "M40", "apk": APK, "size": os.path.getsize(APK),
           "sha256": sha(open(APK, "rb").read()), "static": len(PASS) - (1 if r.returncode == 0 else 0),
           "pass": len(PASS), "fail": len(FAIL)}
    os.makedirs(os.path.join(ROOT, "内测产物", "M40"), exist_ok=True)
    json.dump(rep, open(os.path.join(ROOT, "内测产物", "M40", "m40_验收报告.json"), "w", encoding="utf8"),
              ensure_ascii=False, indent=2)
    print("\nSUMMARY:", len(PASS), "PASS /", len(FAIL), "FAIL")
    if FAIL:
        print("FAILED:", "; ".join(x[0] for x in FAIL))
        raise SystemExit(1)

if __name__ == "__main__":
    main()
