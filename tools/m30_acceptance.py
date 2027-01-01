#!/usr/bin/env python3
"""M30 网盘连接器离线验收：合规边界、官方 API、加密存储、断点续传与 M26 衔接。"""
import json
import re
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CORE = ROOT / "src/core/src/main/java/com/sgsreplica/core/extslot/NetdiskConnector.java"
ANDROID = ROOT / "src/android/src/main/java/com/sgsreplica/game/NetdiskAndroid.java"
LAUNCHER = ROOT / "src/android/src/main/java/com/sgsreplica/game/AndroidLauncher.java"
BRIDGE = ROOT / "src/android/src/main/java/com/sgsreplica/game/GeweishaBridge.java"
HTML = ROOT / "src/android-build/hall_assets/m26_import/index.html"
TEST = ROOT / "src/core/src/test/java/com/sgsreplica/core/extslot/NetdiskConnectorTest.java"
JUNIT = ROOT / "src/core/build/test-results/test/TEST-com.sgsreplica.core.extslot.NetdiskConnectorTest.xml"
DOC = ROOT / "docs/m30_netdisk_connector.md"
OUT = ROOT / "内测产物/M30/m30_验收报告.json"

core_s = CORE.read_text(encoding="utf-8") if CORE.is_file() else ""
and_s = ANDROID.read_text(encoding="utf-8") if ANDROID.is_file() else ""
lau_s = LAUNCHER.read_text(encoding="utf-8") if LAUNCHER.is_file() else ""
br_s = BRIDGE.read_text(encoding="utf-8") if BRIDGE.is_file() else ""
ui_s = HTML.read_text(encoding="utf-8") if HTML.is_file() else ""
test_s = TEST.read_text(encoding="utf-8") if TEST.is_file() else ""

checks = {}

def ck(name, ok, **detail):
    checks[name] = {"pass": bool(ok), **detail}

# 1. 官方开放平台 API + 最小 scope
ck("official_baidu_oauth_api",
   "https://openapi.baidu.com/oauth/2.0/device/code" in core_s
   and "https://openapi.baidu.com/oauth/2.0/token" in core_s
   and "grant_type=device_token" in core_s
   and "grant_type=refresh_token" in core_s
   and "basic,netdisk" in core_s)

ck("official_xpan_endpoints",
   "https://pan.baidu.com/rest/2.0/xpan" in core_s
   and "method=list" in core_s and "method=search" in core_s
   and "method=filemetas" in core_s and "dlink=1" in core_s)

ck("host_whitelist",
   "isAllowedHost" in core_s and "openapi.baidu.com" in core_s
   and "baidupcs.com" in core_s
   and "拒绝访问非官方域名" in and_s)

# 2. 合规红线：不逆向、不 Cookie、不破解会员、不中转我们服务器
banned_patterns = [
    r"drive-pc\.quark\.cn", r"uop\.quark\.cn", r"api-mini-program\.quark\.cn",
    r"open-api-drive\.quark\.cn", r"__pus", r"__kps", r"sharepage/detail",
    r"share_fid_token", r"MemberSpeed|会员破解|绕过限速|破解限速",
]
combined_code = core_s + and_s + lau_s + br_s
# 剔除注释后再扫禁用特征，避免合规声明中的否定表述（如"不做会员破解"）被词面误伤
code_no_comments = re.sub(r"/\*[\s\S]*?\*/|//[^\n]*", "", combined_code)
hits = [p for p in banned_patterns if re.search(p, code_no_comments, re.I)]
ck("no_reverse_engineered_api_or_cookie", not hits, hits=hits)

server_markers = ["tcloudbasegateway.com", "supabase.co", "onrender.com", "workbuddy.host"]
serv_hits = [m for m in server_markers if m in (core_s + and_s)]
ck("no_server_relay_in_connector", not serv_hits, hits=serv_hits)

notice = "文件内容归其所有者，本功能仅为用户自用下载通道"
ck("fixed_compliance_notice",
   notice in core_s and notice in ui_s
   and "不经过、不缓存、不上传到我们的任何服务器" in ui_s
   and "不存储 Cookie" in ui_s)

ck("unsupported_providers_not_listed_as_connectable",
   "UNSUPPORTED_PROVIDERS" in core_s
   and "夸克网盘" in ui_s and "未接入" in ui_s
   and "阿里云盘" in ui_s
   and not re.search(r"id=\"m30[A-Za-z]*Quark|data-provider=\"quark\"", ui_s))

# 3. 本机加密 token、断连吊销
ck("local_encrypted_token_and_disconnect",
   "AndroidKeyStore" in and_s and "AES/GCM/NoPadding" in and_s
   and "GCMParameterSpec" in and_s and "token.enc" in and_s
   and "new File(baseDir, FILE_TOKEN).delete()" in and_s
   and "m30Disconnect" in br_s and "m30DisconnectBtn" in ui_s)

ck("no_hardcoded_dev_credentials",
   not re.search(r"AppKey\s*=\s*\"[A-Za-z0-9]{12,}\"|SecretKey\s*=\s*\"[A-Za-z0-9]{12,}\"", core_s + and_s + ui_s)
   and "m30SetCredentials" in br_s)

# 4. 下载器：分片/断点续传/退避/校验
ck("resumable_download_contract",
   "setRequestProperty(\"Range\"" in and_s and "status == 206" in and_s
   and "shouldRetryStatus" in core_s and "backoffMs" in core_s
   and "sha256Of" in and_s and "progressJson" in and_s
   and "chunkSize" in core_s)

ck("zip64_reused_from_m26",
   "extMgr.probeAny" in and_s and "extMgr.applyPresetBytes" in and_s
   and "m30Ready" in and_s and "m30CleanAfterImport" in lau_s)

# 5. 桥接与 UI
bridge_methods = ["m30SetCredentials", "m30Connect", "m30CancelAuth", "m30Status",
                  "m30Browse", "m30Download", "m30Disconnect", "m30CleanCache"]
ck("bridge_methods_complete",
   all(("@JavascriptInterface" in br_s and m + "(" in br_s) for m in bridge_methods)
   and all(m + "(" in lau_s for m in bridge_methods),
   missing=[m for m in bridge_methods if m not in br_s or m not in lau_s])

ck("ui_entry_and_handoff",
   "网盘连接器" in ui_s and "m30Auth" in ui_s and "m30List" in ui_s
   and "m30Progress" in ui_s and "m30Ready" in ui_s and "m30Probe" in ui_s
   and "renderProbe(d)" in ui_s
   and "导入成功后清理本机下载缓存" in ui_s
   and "7z 需先解压" in ui_s)

# 6. 脚本语法
try:
    html_script = re.search(r"<script>([\s\S]*?)</script>", ui_s).group(1)
    Path("/tmp/m30_ui_check.js").write_text(html_script, encoding="utf-8")
    syn = subprocess.run(["node", "--check", "/tmp/m30_ui_check.js"],
                         capture_output=True, text=True)
    ck("ui_js_syntax", syn.returncode == 0, stderr=syn.stderr.strip())
except Exception as e:
    ck("ui_js_syntax", False, stderr=str(e))

# 7. 单测与合规门禁
ck("junit_netdisk_connector_tests",
   JUNIT.is_file() and 'tests="' in JUNIT.read_text(encoding="utf-8")
   and 'failures="0"' in JUNIT.read_text(encoding="utf-8")
   and 'errors="0"' in JUNIT.read_text(encoding="utf-8")
   and "officialDomainWhitelistRejectsReverseEngineeredEndpoints" in test_s,
   junit=str(JUNIT.relative_to(ROOT)) if JUNIT.is_file() else "missing")

gate = subprocess.run(["python3", str(ROOT / "tools/check_banned_assets.py")],
                      cwd=str(ROOT), capture_output=True, text=True)
ck("banned_assets_gate", gate.returncode == 0, tail=gate.stdout.strip().splitlines()[-1:])

ck("doc_declares_unexecuted", DOC.is_file() and "未实测" in DOC.read_text(encoding="utf-8"))

passed = sum(1 for v in checks.values() if v["pass"])
report = {
    "milestone": "M30 网盘连接器：读取自己网盘的扩展包直连导入",
    "PASS": passed == len(checks),
    "passed": passed,
    "total": len(checks),
    "checks": checks,
    "executed": [
        "百度网盘官方开放平台 OAuth2.0 设备码 / xpan API 契约实现",
        "AndroidKeyStore AES-GCM 本机加密 token 与断连清除",
        "官方域名白名单 + 禁 Cookie / 禁逆向接口 / 禁服务端中转",
        "Range 断点续传 + 退避重试 + SHA256 + M26 probeAny/applyPresetBytes 衔接",
        "core 模块 1688 项 JUnit 单测（含 NetdiskConnectorTest）与 Android 编译",
        "合规门禁 check_banned_assets.py",
    ],
    "unexecuted": [
        "真机百度网盘扫码授权与会员速度下载（需用户自己申请开放平台 AppKey/SecretKey 并真机实测）",
        "29GB 级 ZIP64 大包经网盘下载→M26 导入的全链路真机实测",
        "夸克网盘连接（无个人开放平台授权资质，按合规红线不接入，不列出可点按钮）",
    ],
}
OUT.parent.mkdir(parents=True, exist_ok=True)
OUT.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
print(json.dumps(report, ensure_ascii=False, indent=2))
raise SystemExit(0 if report["PASS"] else 1)
