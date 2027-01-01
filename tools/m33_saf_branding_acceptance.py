#!/usr/bin/env python3
"""M33 离线契约验收：SAF 根目录授权修复 + 官网独立品牌/上游内核口径。"""
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
LAU = (ROOT / "src/android/src/main/java/com/sgsreplica/game/AndroidLauncher.java").read_text(encoding="utf-8")
BRG = (ROOT / "src/android/src/main/java/com/sgsreplica/game/GeweishaBridge.java").read_text(encoding="utf-8")
UI = (ROOT / "src/android-build/hall_assets/m26_import/index.html").read_text(encoding="utf-8")
SITE = (ROOT / "m15_site/index.html").read_text(encoding="utf-8")

checks = {}
def ck(name, cond, **info):
    checks[name] = {"pass": bool(cond), **info}

ck("tree_initial_uri_download",
   "Intent.ACTION_OPEN_DOCUMENT_TREE" in LAU
   and "DocumentsContract.EXTRA_INITIAL_URI" in LAU
   and '"primary:Download"' in LAU)
ck("tree_persistable_permission",
   "FLAG_GRANT_PERSISTABLE_URI_PERMISSION" in LAU
   and "takePersistableUriPermission" in LAU
   and "getPersistedUriPermissions" in LAU
   and "isReadPermission()" in LAU)
ck("direct_probe_saved_dir",
   "void extProbeSavedDir()" in LAU
   and "probeTree(savedSafTree)" in LAU
   and r'\"savedTree\"' in LAU)
ck("multi_file_fallback",
   "REQ_EXT_FILES" in LAU
   and "Intent.ACTION_OPEN_DOCUMENT" in LAU
   and "EXTRA_ALLOW_MULTIPLE" in LAU
   and "probeSingleFile(pack)" in LAU)
ck("root_reject_guidance",
   "系统不允许授权手机根目录" in LAU
   and "SLY-AL00" in LAU
   and "Download / 迁移2" in LAU)
ck("bridge_exposed",
   "public void extProbeSavedDir()" in BRG and "public void extPickFiles()" in BRG)
ck("ui_direct_entry",
   all(k in UI for k in ("pickSavedDir", "pickFiles", "extProbeSavedDir()", "extPickFiles()",
                          "SLY-AL00", "直接进")))
ck("site_independent_brand",
   "「戈帷杀」是本项目独立名称" in SITE
   and "并非上游官方客户端" in SITE
   and "文中出现的「无名杀」仅指上游项目" in SITE)
ck("site_based_on_upstream",
   "libnoname/noname v1.11.7" in SITE
   and "GPL-3.0" in SITE
   and "上游内核 libnoname/noname v1.11.7 原生本体" in SITE
   and "专项壳子只补五件实事" in SITE)
ck("site_three_lines_and_free",
   all(k in SITE for k in ("三个独立客户端并存、互不替换", "免费非商业", "无充值入口", "逐仓署名")))

passed = sum(1 for v in checks.values() if v["pass"])
out = {
    "PASS": passed == len(checks),
    "passed": passed,
    "total": len(checks),
    "checks": checks,
    "unexecuted": ["HarmonyOS 7 / Android 真机点选 Download 子目录与「直接进」实测（需真机）"],
}
print(json.dumps(out, ensure_ascii=False, indent=2))
if not out["PASS"]:
    raise SystemExit(1)
