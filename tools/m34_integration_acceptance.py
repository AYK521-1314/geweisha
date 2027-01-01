#!/usr/bin/env python3
"""M34 离线契约验收：主入口直进本体 + 首启致谢 + 设置内三合一 + 上游一体包补丁。"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
LAU = (ROOT / "src/android/src/main/java/com/sgsreplica/game/AndroidLauncher.java").read_text(encoding="utf-8")
UI = (ROOT / "src/android-build/hall_assets/m26_import/index.html").read_text(encoding="utf-8")
PATCH = (ROOT / "deploy/geweisha-integration/patch_upstream.mjs").read_text(encoding="utf-8")
CREDITS = (ROOT / "deploy/geweisha-integration/credits.js").read_text(encoding="utf-8")
MANIFEST = (ROOT / "src/android/src/main/AndroidManifest.xml").read_text(encoding="utf-8")
GUIDE = (ROOT / "docs/m34_integration_settings.md").read_text(encoding="utf-8")

checks = {}
def ck(name, cond):
    checks[name] = bool(cond)

ck("main_entry_launches_body_directly",
   "Intent body = bodyLaunchIntent();" in LAU
   and "showCreditsThen(body);" in LAU
   and "getLaunchIntentForPackage(\"com.libnoname.noname\")" in LAU
   and "class=\"settings-bar\"" not in LAU)
ck("credits_before_first_entry",
   "showCreditsThen" in LAU
   and "致谢与开源义务" in LAU
   and "credits_seen" in LAU
   and "GPL-3.0" in LAU)
ck("console_is_optional_entry",
   '<activity\n            android:name=".ExtConsoleLauncher"' in MANIFEST
   and "戈帷杀 · 扩展中心" in MANIFEST
   and "this instanceof ExtConsoleLauncher" in LAU)
ck("settings_three_in_one",
   'class="settings-bar"' in UI
   and '设置 › 戈帷杀扩展中心' in UI
   and all(f'data-go="{k}"' in UI for k in ("import", "hub", "netdisk")))
ck("upstream_menu_patch",
   'ui.create.div(".menubutton.large", "戈帷杀 · 扩展中心", start.firstChild, clickMode)' in PATCH
   and 'frame.src = "./geweisha_settings.html"' in PATCH
   and 'node.mode === "geweisha"' in PATCH)
ck("upstream_identity_patch",
   'appId: "com.geweisha.game"' in PATCH
   and 'appName: "戈帷杀"' in PATCH
   and "<title>戈帷杀</title>" in PATCH
   and "credits.js" in PATCH)
ck("credits_license_and_credits_link",
   "GPL-3.0" in CREDITS
   and "libnoname/noname v1.11.7" in CREDITS
   and "geweisha_credits_seen_v1" in CREDITS
   and "#credits" in CREDITS
   and "不是上游官方客户端" in CREDITS)
ck("guide_distinguishes_done_and_untested",
   "已验证" in GUIDE and "未执行" in GUIDE and "私有产区" in GUIDE)

passed = sum(1 for v in checks.values() if v)
out = {
    "PASS": passed == len(checks),
    "passed": passed,
    "total": len(checks),
    "checks": checks,
    "unexecuted": [
        "Android 原生桥接向 Capacitor 上游工程移植与 1.25 GB 一体包完整构建/签名",
        "真机首启致谢弹窗与游戏设置内三合一面板全链路实测",
    ],
}
print(json.dumps(out, ensure_ascii=False, indent=2))
if not out["PASS"]:
    raise SystemExit(1)
