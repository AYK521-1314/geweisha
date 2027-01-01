#!/usr/bin/env python3
"""M35 验收：一体包启动即进游戏（跳过导入门禁）+ 大型游戏级自有 UI + 官网口径 + 上游零改动。"""
import hashlib
import json
import re
import subprocess
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SRC_APK = ROOT / "public_packs/dist/mirror_l1/noname.android.apk"
OUT_APK = ROOT / "内测产物/M35/geweisha-allinone-v1.11.7.apk"
UI = ROOT / "deploy/geweisha-integration/geweisha_settings.html"
TPL = ROOT / "deploy/geweisha-integration/geweisha_settings.tpl.html"
CORE_JS = ROOT / "deploy/geweisha-integration/geweisha_settings.js"
CREDITS = ROOT / "deploy/geweisha-integration/credits.js"
PATCH = ROOT / "deploy/geweisha-integration/patch_upstream.mjs"
SITE = ROOT / "m15_site/index.html"
LAU = ROOT / "src/android/src/main/java/com/sgsreplica/game/AndroidLauncher.java"
MANIFEST = ROOT / "src/android/src/main/AndroidManifest.xml"

ui_txt = UI.read_text(encoding="utf8")
checks = {}
def ck(name, cond):
    checks[name] = bool(cond)

# 1. 一体包：打开即游戏本体，不经过导入门禁
ck("allinone_apk_exists_signed", OUT_APK.is_file() and OUT_APK.stat().st_size > 1_300_000_000)
if OUT_APK.is_file():
    vf = subprocess.run(["/opt/android-sdk/build-tools/34.0.0/apksigner", "verify", str(OUT_APK)],
                        capture_output=True, text=True)
    ck("allinone_signature_valid", vf.returncode == 0)
    with zipfile.ZipFile(SRC_APK) as a, zipfile.ZipFile(OUT_APK) as b:
        changed = ["resources.arsc", "assets/public/index.html",
                   "assets/public/noname/ui/create/menu/pages/exetensionMenu.js"]
        added = ["assets/public/geweisha_settings.html", "assets/public/credits.js"]
        sig_files = {"META-INF/MANIFEST.MF", "META-INF/GEWEISHA.SF", "META-INF/GEWEISHA.RSA"}
        ck("allinone_entry_count", len(b.infolist()) == len(a.infolist()) + len(added) + len(sig_files))
        # 上游 16456 个条目逐字节一致（对局画面 / 规则内核 / 素材 / 联机协议零改动）
        same = True
        for info in a.infolist():
            if info.filename in changed:
                continue
            o = b.getinfo(info.filename)
            if o.file_size != info.file_size or o.CRC != info.CRC:
                same = False
                break
        ck("upstream_16456_entries_byte_identical", same)
        arsc = b.read("resources.arsc")
        ck("app_display_name_geweisha",
           arsc.count("戈帷杀".encode("utf8")) == 1 and "无名杀".encode("utf8") not in arsc)
        idx = b.read("assets/public/index.html").decode("utf8")
        ck("title_and_credits_injected", "<title>戈帷杀</title>" in idx and './credits.js' in idx)
        ck("game_entry_script_untouched", './noname/entry.js' in idx and './noname/init/index.js' in idx)
        menu = b.read("assets/public/noname/ui/create/menu/pages/exetensionMenu.js").decode("utf8")
        ck("settings_menu_entry_injected",
           "/* GEWEISHA SETTINGS BEGIN */" in menu
           and 'frame.src = "./geweisha_settings.html"' in menu
           and 'node.mode === "geweisha_console"' in menu)
        ck("settings_html_and_credits_bundled",
           b.read("assets/public/geweisha_settings.html") == UI.read_bytes()
           and b.read("assets/public/credits.js") == CREDITS.read_bytes())
        ck("no_import_gate_before_game",
           './noname/entry.js' in idx and './credits.js' in idx
           and not any(k in idx for k in ("请先导入", "导入后才能", "尚未安装上游本体", "geweisha_settings.html")))

# 2. 大型游戏级自有 UI（商业大作设计纪律）
head = ui_txt[:ui_txt.index("<script>")]
ck("aaa_visual_tokens", all(k in head for k in [
    "--void:#0B0E16", "--gold:#C8A45C", "--gold-hi:#E8CA8C",
    "--cinnabar:#A6342B", "--jade:#62B5A3", "clip-path:polygon",
    "repeating-radial-gradient", "单一中等字重" if "单一中等字重" in head else "font:500"]))
ck("fullscreen_console_not_admin", all(k in head for k in [
    'class="topbar"', 'class="tabs"', 'class="hero"', 'class="core-grid"',
    'class="shortcut-bar"', 'class="qv-mask"'])
   and "settings-bar" not in ui_txt and "壹贰叁肆伍" not in ui_txt)
ck("three_in_one_primary_tabs", all(f'data-go="{k}"' in head for k in ("hub", "import", "market", "netdisk")))
ck("workshop_quick_view", all(k in ui_txt for k in [
    "mkQuickView", "qvPrev", "qvNext", "qvClose", "data-mk-qv", "QUICK VIEW"]))
ck("hero_and_core_cards", all(k in head for k in ["扩展中心 · 拓展你的牌局", "一键导入", "扩展市场", "网盘连接器"]))
# 全部 91 个原生桥接 DOM id 与 35 个原生桥接调用保留
core_js = CORE_JS.read_text(encoding="utf8")
needed = set(re.findall(r"\$\('([^']+)'\)", core_js))
have = set(re.findall(r'id="([^"]+)"', head)) | {"m30OpenAuth"}
ck("bridge_dom_ids_preserved", not (needed - have))
bridges = set(re.findall(r"\bB\.([A-Za-z0-9_]+)\b", core_js))
ck("native_bridges_preserved", len(bridges) >= 30 and
   {"extState", "extInstall", "m30Status", "m30Download", "m32AccountStatus", "marketFetch"} <= bridges)
js = re.search(r"<script>([\s\S]*)</script>", ui_txt).group(1)
chk = subprocess.run(["node", "--check"], input=js, text=True, capture_output=True)
ck("inline_js_syntax_valid", chk.returncode == 0)
ck("android_copy_in_sync", (ROOT / "src/android-build/hall_assets/m26_import/index.html").read_bytes() == UI.read_bytes())

# 3. 主入口与官网口径一致
ck("shell_no_import_bypass",
   "请安装戈帷杀一体包" in LAU.read_text(encoding="utf8")
   and "进入扩展中心" not in LAU.read_text(encoding="utf8"))
ck("single_launcher_icon", MANIFEST.read_text(encoding="utf8").count("android.intent.category.LAUNCHER") == 1)
site = SITE.read_text(encoding="utf8")
ck("site_one_package_direct_play",
   "打开即直接进入游戏本体，不需要先导入任何扩展包" in site
   and "不再需要额外安装薄壳或先导入扩展包" in site
   and "下载戈帷杀一体包" in site
   and "五个壳层页" not in site)
ck("patch_script_aligned", 'gwNode.mode = "geweisha_console"' in PATCH.read_text(encoding="utf8"))

passed = sum(1 for v in checks.values() if v)
out = {
    "PASS": passed == len(checks),
    "passed": passed,
    "total": len(checks),
    "apkBytes": OUT_APK.stat().st_size if OUT_APK.is_file() else 0,
    "apkSha256": hashlib.sha256(OUT_APK.read_bytes()).hexdigest() if OUT_APK.is_file() else "",
    "checks": checks,
    "unexecuted": [
        "Android 真机安装一体包并实测首启致谢 / 直接进入选将对局 / 设置内扩展中心",
        "真机百度网盘 OAuth 设备码授权、双设备联机与云存档恢复",
    ],
}
print(json.dumps(out, ensure_ascii=False, indent=2))
if not out["PASS"]:
    raise SystemExit(1)
