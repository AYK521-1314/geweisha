#!/usr/bin/env python3
"""M39：戈帷杀扩展中心 JS 桥接层真实浏览器端到端验收。

背景：M38 一体包 dex 中没有旧薄壳的 GeweishaBridge 原生类，扩展中心只能显示
「浏览器预览模式（无原生桥）」，一键导入 / 扩展市场 / 网盘连接器 / 云存档全部无响应。
M39 新增 deploy/geweisha-integration/geweisha_bridge.js：在宿主 Capacitor 官方插件
（Filesystem + Http 内核）之上，以同源父窗口引擎对象补齐同一套 bridge API。

本脚本用 Chromium（Playwright）加载真实 geweisha_settings.html，宿主模拟页按
Capacitor 插件接口形状提供 Filesystem（应用私有目录）与 CapacitorHttp，
引擎对象 lib/game 按无名杀 v1.11.7 源码语义实现最小子集；覆盖：
  1. 首屏状态从「无原生桥」切换为真实已安装统计
  2. 扩展 ZIP（含 4MB 分块写入、深层目录、内置设置预设）探测 → 一键导入 → 启用
  3. 已装扩展停用 / 启用 / 删除
  4. 懒人包 APK（内嵌 assets/noname-decade.zip STORE 零拷贝）双层解析导入
  5. ZIP64 条目导入
  6. 扩展市场：清单拉取、快速查看、点击下载并自动安装
  7. 网盘连接器：凭据保存 → 设备码授权 → 目录浏览 → 勾选下载 → 衔接导入
  8. 云账号：登录 → 账号信息渲染 → 云存档同步 → 房间聊天
  9. 纯 JS inflate 兜底算法与 zlib 对照
 10. 无 Capacitor 宿主（桌面浏览器）仍保持「浏览器预览模式（无原生桥）」提示
"""
import base64
import hashlib
import io
import json
import os
import re
import shutil
import threading
import time
import zipfile
import zlib
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer

from playwright.sync_api import sync_playwright

ROOT = "/workspace"
INTEG = os.environ.get("M39_SRC_DIR", os.path.join(ROOT, "deploy", "geweisha-integration"))
WEB = "/tmp/m39web"
FX = os.path.join(WEB, "fixtures")
PORT = 18739
BASE = f"http://127.0.0.1:{PORT}"
OUT = os.path.join(ROOT, "内测产物", "M39")
RESULT = {"steps": [], "pass": 0, "fail": 0, "errors": []}
MANIFEST_LOCAL = None


def ok(name, detail=""):
    RESULT["steps"].append({"name": name, "ok": True, "detail": detail})
    RESULT["pass"] += 1
    print("PASS", name, detail)


def bad(name, detail=""):
    RESULT["steps"].append({"name": name, "ok": False, "detail": detail})
    RESULT["fail"] += 1
    RESULT["errors"].append(f"{name}: {detail}")
    print("FAIL", name, detail)


def check(cond, name, detail=""):
    (ok if cond else bad)(name, detail)
    return cond


def sha256(b):
    return hashlib.sha256(b).hexdigest()


def write_zip(path, entries, method=zipfile.ZIP_DEFLATED):
    with zipfile.ZipFile(path, "w", method) as z:
        for name, data in entries:
            z.writestr(name, data)
    return open(path, "rb").read()


def make_fixtures():
    os.makedirs(FX, exist_ok=True)
    fx = {}

    # 1) 夜雨式扩展包：外层壳目录 + 深层资源 + 4MB 分块写入 + 设置预设
    big = os.urandom(4 * 1024 * 1024 + 123)
    preset_cfg = {
        "keybind": json.dumps([{"key": "a", "action": "确定"}], ensure_ascii=False),
        "skip_animation": True,
        "extensions": ["测试扩展", "不存在的扩展"],
    }
    dump = {"noname_0.9_config": json.dumps(preset_cfg, ensure_ascii=False)}
    preset_b64 = base64.b64encode(json.dumps(dump, ensure_ascii=False).encode("utf8")).decode()
    p1 = os.path.join(FX, "夜雨测试包.zip")
    write_zip(p1, [
        ("夜雨懒人包/extension/测试扩展/extension.js", "/* m39 测试扩展 */\n"),
        ("夜雨懒人包/extension/测试扩展/textures/a.txt", "A" * 10000),
        ("夜雨懒人包/extension/测试扩展/big.bin", big),
        ("夜雨懒人包/extension/测试扩展/sub/deep/c.json", json.dumps({"k": "v"})),
        ("夜雨懒人包/README.txt", "readme"),
        ("夜雨懒人包/无名杀 - 数据 - by夜雨触花开", preset_b64),
    ])
    fx["zip"] = {"path": p1, "big_sha": sha256(big), "big_len": len(big)}

    # 2) 懒人包 APK：内嵌 assets/noname-decade.zip（STORE 零拷贝）
    inner = io.BytesIO()
    with zipfile.ZipFile(inner, "w", zipfile.ZIP_DEFLATED) as iz:
        iz.writestr("extension/Nested扩展/extension.js", "/* nested */\n")
        iz.writestr("extension/Nested扩展/data/x.txt", "hello nested")
        iz.writestr("assets/other.txt", "o" * 100)
    p2 = os.path.join(FX, "夜雨懒人包.apk")
    with zipfile.ZipFile(p2, "w") as z:
        z.writestr("AndroidManifest.xml", "<fake/>")
        z.writestr("assets/noname-decade.zip", inner.getvalue(), compress_type=zipfile.ZIP_STORED)
        z.writestr("classes.dex", b"dex\n035\x00" + os.urandom(2000))
    fx["apk"] = {"path": p2}

    # 3) ZIP64 条目
    p3 = os.path.join(FX, "zip64扩展.zip")
    with zipfile.ZipFile(p3, "w", zipfile.ZIP_DEFLATED, allowZip64=True) as z:
        z.writestr("extension/Z64扩展/extension.js", "/* z64 */\n")
        with z.open("extension/Z64扩展/zz.bin", "w", force_zip64=True) as f:
            f.write(b"Z" * 100000)
    fx["zip64"] = {"path": p3}

    # 4) 扩展市场下载包 / 网盘下载包
    p4 = os.path.join(FX, "market_pkg.zip")
    write_zip(p4, [
        ("extension/Market扩展/extension.js", "/* market */\n"),
        ("extension/Market扩展/info.txt", "from market"),
    ])
    fx["market"] = {"path": p4}
    p5 = os.path.join(FX, "netdisk_pkg.zip")
    write_zip(p5, [
        ("网盘壳/extension/网盘扩展/extension.js", "/* netdisk */\n"),
        ("网盘壳/extension/网盘扩展/note.txt", "from netdisk"),
    ])
    fx["netdisk"] = {"path": p5}
    return fx


def inflate_cases():
    """纯 JS inflate 兜底与 zlib 对照用例"""
    cases = []
    samples = [
        b"hello geweisha " * 50,
        bytes(range(256)) * 17,
        os.urandom(200000),
        ("中文扩展测试" * 500).encode("utf8"),
    ]
    for data in samples:
        co = zlib.compressobj(9, zlib.DEFLATED, -15)
        comp = co.compress(data) + co.flush()
        cases.append({"b64": base64.b64encode(comp).decode(), "len": len(data),
                      "sha": sha256(data)})
    # 同时给一个 stored 块用例
    stored = b"\x01" + (123).to_bytes(2, "little") + ((~123) & 0xFFFF).to_bytes(2, "little") + b"x" * 123
    cases.append({"b64": base64.b64encode(stored).decode(), "len": 123, "sha": sha256(b"x" * 123)})
    return cases


def main():
    if os.path.exists(WEB):
        shutil.rmtree(WEB)
    os.makedirs(WEB)
    shutil.copy(os.path.join(INTEG, "geweisha_settings.html"), os.path.join(WEB, "geweisha_settings.html"))
    shutil.copy(os.path.join(INTEG, "geweisha_bridge.js"), os.path.join(WEB, "geweisha_bridge.js"))
    shutil.copy(os.path.join(ROOT, "tools", "m39_harness.html"), os.path.join(WEB, "harness.html"))
    fx = make_fixtures()

    manifest = {
        "schemaVersion": 1, "manifestVersion": "m39-test", "generatedAt": "2027-01-02T00:00:00Z",
        "cacheTtlMinutes": 30, "note": "M39 本地测试清单",
        "items": [{
            "id": "m39-market", "name": "测试市场扩展", "summary": "本地验收条目（扩展市场卡片 / 快速查看 / 下载安装）",
            "license": "MIT", "stars": 1, "category": "测试", "tags": ["测试"],
            "repoUrl": "https://example.invalid/repo", "downloadUrl": f"{BASE}/fixtures/market_pkg.zip",
            "hasStats": False, "statsStatus": "测试条目未统计",
        }],
    }
    with open(os.path.join(WEB, "market_manifest.json"), "w", encoding="utf8") as f:
        json.dump(manifest, f, ensure_ascii=False)

    class Handler(SimpleHTTPRequestHandler):
        def __init__(self, *a, **kw):
            super().__init__(*a, directory=WEB, **kw)

        def log_message(self, *a):
            pass

    srv = ThreadingHTTPServer(("127.0.0.1", PORT), Handler)
    threading.Thread(target=srv.serve_forever, daemon=True).start()

    cloud_calls = []

    with sync_playwright() as pw:
        browser = pw.chromium.launch(headless=True)
        ctx = browser.new_context()
        page = ctx.new_page()
        page.on("dialog", lambda d: d.accept())
        page.on("pageerror", lambda e: print("PAGEERROR:", str(e)[:300]))
        page.on("console", lambda m: print("CONSOLE:", m.type, m.text[:200]) if m.type in ("error","warning") else None)

        # --- 路由：清单 / CloudBase / 百度网盘（默认无 CORS 的原生 HTTP 场景） ---
        page.route("**/market_manifest.json*", lambda r: r.fulfill(
            status=200, content_type="application/json",
            body=json.dumps(manifest, ensure_ascii=False)))
        def cb_route(route):
            req = route.request
            url = req.url
            cloud_calls.append((req.method, url))
            j = lambda obj: route.fulfill(status=200, content_type="application/json", body=json.dumps(obj, ensure_ascii=False))
            if "/auth/v1/signin" in url:
                return j({"access_token": "tok-m39", "sub": "user-1", "expires_in": 3600})
            if "/profiles" in url:
                if req.method == "POST":
                    return j([{"user_id": "user-1", "nickname": "测试玩家", "last_sync": 1798848000000}])
                return j([{"user_id": "user-1", "nickname": "测试玩家", "last_sync": 1798848000000}])
            if "/saves" in url:
                if req.method == "POST":
                    return j([{"user_id": "user-1", "data": {"enabledExtensions": ["测试扩展"], "keybinds": "{}"}}])
                return j([{"user_id": "user-1", "data": {"enabledExtensions": ["测试扩展"], "keybinds": "[{\"key\":\"a\"}]"}}])
            if "/matches" in url:
                return j([])
            if "/friends" in url:
                return j([{"friend_id": "f2", "nickname": "好友甲", "online": True}])
            if "/room_messages" in url:
                if req.method == "POST":
                    return j([{"sender_id": "user-1", "sender_name": "戈帷玩家", "content": "hi"}])
                return j([{"sender_id": "f2", "sender_name": "好友甲", "content": "你好"}])
            return j([])
        page.route("**relative-catshark-d8d9pidcf8c875.api.tcloudbasegateway.com/**", cb_route)
        def baidu_route(route):
            url = route.request.url
            j = lambda obj: route.fulfill(status=200, content_type="application/json", body=json.dumps(obj, ensure_ascii=False))
            if "device/code" in url:
                return j({"device_code": "dc-m39", "user_code": "ABCD-EFGH",
                          "verification_url": "https://openapi.baidu.com/device", "qrcode_url": "",
                          "interval": 2, "expires_in": 300})
            if "/oauth/2.0/token" in url:
                return j({"access_token": "at-m39", "refresh_token": "rt-m39", "expires_in": 3600})
            if "xpan/file" in url:
                return j({"errno": 0, "list": [
                    {"fs_id": 111, "server_filename": "网盘扩展包.zip", "path": "/网盘扩展包.zip", "size": 123, "isdir": 0},
                    {"fs_id": 112, "server_filename": "子目录", "path": "/子目录", "size": 0, "isdir": 1},
                    {"fs_id": 113, "server_filename": "杂项.txt", "path": "/杂项.txt", "size": 10, "isdir": 0},
                ], "has_more": 0})
            if "xpan/multimedia" in url:
                return j({"errno": 0, "list": [{"fs_id": 111, "dlink": "https://pan.baidu.com/rest/2.0/xpan/dlink-test-file"}]})
            if "dlink-test-file" in url:
                body = open(os.path.join(FX, "netdisk_pkg.zip"), "rb").read()
                return route.fulfill(status=200, content_type="application/octet-stream", body=body)
            return route.fulfill(status=404, body="nf")
        page.route("**openapi.baidu.com/**", baidu_route)
        page.route("**pan.baidu.com/**", baidu_route)

        # --- 1. 首屏：真实状态而不是「无原生桥」 ---
        page.goto(f"{BASE}/harness.html")
        frame = page.frame_locator("#gw")
        frame.locator("#stat").wait_for()
        page.wait_for_function(
            "() => { const f = document.querySelector('#gw').contentDocument; return f && /已安装/.test(f.getElementById('stat').textContent); }",
            timeout=15000)
        stat0 = page.evaluate("() => document.querySelector('#gw').contentDocument.getElementById('stat').textContent")
        check("无原生桥" not in stat0 and "已安装" in stat0, "首屏状态接入 JS 桥", stat0)

        def f_eval(js):
            return page.evaluate("() => document.querySelector('#gw').contentWindow.eval(" + json.dumps(js) + ")")

        def pick_and_wait(button_sel, file_path, expect_name):
            with page.expect_file_chooser() as fc:
                page.evaluate("(sel) => document.querySelector('#gw').contentDocument.querySelector(sel).click()", button_sel)
            fc.value.set_files(file_path)
            page.wait_for_function(
                "(nm) => { const f = document.querySelector('#gw').contentDocument; return f && f.getElementById('probeBox') && f.getElementById('probeBox').textContent.includes(nm); }",
                arg=expect_name, timeout=15000)

        def install_selected(expect_toast="导入完成"):
            page.evaluate("() => document.querySelector('#gw').contentDocument.getElementById('install').click()")
            page.wait_for_function(
                "(t) => { const f = document.querySelector('#gw').contentDocument; return f && f.getElementById('toast') && f.getElementById('toast').textContent.includes(t); }",
                arg=expect_toast, timeout=30000)

        # --- 2. 扩展 ZIP 导入 + 预设合入 ---
        pick_and_wait("#pickZip", fx["zip"]["path"], "测试扩展")
        probe_txt = page.evaluate("() => document.querySelector('#gw').contentDocument.getElementById('probeBox').textContent")
        check("测试扩展" in probe_txt and "入口有效" in probe_txt, "ZIP 探测识别扩展入口", probe_txt[:60])
        install_selected()
        files = page.evaluate("() => window.__fsList('extension/测试扩展')")
        check(len(files) >= 4 and "extension/测试扩展/extension.js" in files, "ZIP 解包写入 Documents/extension", str(len(files)) + " files")
        b64 = page.evaluate("() => window.__fsB64('extension/测试扩展/big.bin')")
        big_bytes = base64.b64decode(b64 or "")
        check(len(big_bytes) == fx["zip"]["big_len"] and sha256(big_bytes) == fx["zip"]["big_sha"],
              "大文件分块写入（>3MB appendFile）完整无损", f"{len(big_bytes)} B")
        saved = page.evaluate("() => window.__saved")
        exts = saved.get("extensions", [])
        check("测试扩展" in exts and "不存在的扩展" not in exts, "启用列表写入且过滤未安装扩展", json.dumps(exts, ensure_ascii=False))
        check(saved.get("skip_animation") is True and "keybind" in saved, "随包设置预设合入引擎配置",
              "keys=" + str(len([k for k in saved if k not in ("extensions",)])))
        page.wait_for_function("() => window.__reloadCount >= 1", timeout=8000)
        ok("导入完成后自动重载引擎", "reloadCount=" + str(page.evaluate("() => window.__reloadCount")))
        page.wait_for_function(
            "() => { const f = document.querySelector('#gw').contentDocument; return /已启用/.test(f.getElementById('stat').textContent) && /1/.test(f.getElementById('stat').textContent); }",
            timeout=8000)
        stat1 = page.evaluate("() => document.querySelector('#gw').contentDocument.getElementById('stat').textContent")
        ok("已装统计刷新", stat1)

        # --- 3. 停用 / 启用 / 删除 ---
        page.evaluate("() => document.querySelector('#gw').contentDocument.querySelector('button[data-en=\"测试扩展\"]').click()")
        page.wait_for_function("() => (window.__saved['extensions'] || []).length === 0", timeout=8000)
        check(page.evaluate("() => window.__saved['extension_测试扩展_enable']") is False, "停用写回引擎配置", "extensions=[]")
        page.evaluate("() => document.querySelector('#gw').contentDocument.querySelector('button[data-en=\"测试扩展\"]').click()")
        page.wait_for_function("() => (window.__saved['extensions'] || []).includes('测试扩展')", timeout=8000)
        ok("重新启用写回引擎配置")
        page.evaluate("() => document.querySelector('#gw').contentDocument.querySelector('button[data-del=\"测试扩展\"]').click()")
        page.wait_for_function("() => window.__removed.includes('测试扩展')", timeout=8000)
        check(len(page.evaluate("() => window.__fsList('extension/测试扩展')")) == 0, "删除扩展清理私有目录", "removed")

        # --- 4. 懒人包 APK 双层解析（内嵌 STORE zip 零拷贝） ---
        pick_and_wait("#pickZip", fx["apk"]["path"], "Nested扩展")
        install_selected()
        nested_files = page.evaluate("() => window.__fsList('extension/Nested扩展')")
        x_txt = page.evaluate("() => window.__fsText('extension/Nested扩展/data/x.txt')")
        check("extension/Nested扩展/data/x.txt" in nested_files and x_txt == "hello nested",
              "懒人包 APK 内嵌资源包双层解析导入", str(len(nested_files)) + " files")

        # --- 5. ZIP64 ---
        pick_and_wait("#pickZip", fx["zip64"]["path"], "Z64扩展")
        install_selected()
        z64_len = page.evaluate("() => atob(window.__fsB64('extension/Z64扩展/zz.bin') || '').length")
        check(z64_len == 100000, "ZIP64 条目解包正确", f"bytes={z64_len}")

        # --- 6. 扩展市场 ---
        page.evaluate("() => document.querySelector('#gw').contentDocument.querySelector('.nav-item[data-go=\"market\"]').click()")
        page.wait_for_function(
            "() => { const f = document.querySelector('#gw').contentDocument; return f && f.getElementById('marketList').textContent.includes('测试市场扩展'); }",
            timeout=15000)
        ok("扩展市场清单拉取与卡片渲染")
        page.evaluate("() => document.querySelector('#gw').contentDocument.querySelector('#marketList .mk-card .quick').click()")
        page.wait_for_function("() => document.querySelector('#gw').contentDocument.getElementById('mkQuickView').classList.contains('open')", timeout=8000)
        ok("快速查看面板打开")
        page.evaluate("() => document.querySelector('#gw').contentDocument.querySelector('#mkQuickView button[data-mk-dl]').click()")
        page.wait_for_function("() => window.__fsList('extension/Market扩展').length >= 2", timeout=40000)
        mk_txt = page.evaluate("() => window.__fsText('extension/Market扩展/info.txt')")
        check(mk_txt == "from market", "市场下载并自动安装扩展", "extension/Market扩展 OK")
        page.evaluate("() => { const m = document.querySelector('#gw').contentDocument.getElementById('mkQuickView'); m.classList.remove('open'); }")

        # --- 7. 网盘连接器 ---
        page.evaluate("() => document.querySelector('#gw').contentDocument.querySelector('.nav-item[data-go=\"netdisk\"]').click()")
        page.fill("#m30AppKey", "test-ak") if False else page.evaluate(
            "(v) => { const d = document.querySelector('#gw').contentDocument; d.getElementById('m30AppKey').value = v; }", "test-ak")
        page.evaluate("(v) => { const d = document.querySelector('#gw').contentDocument; d.getElementById('m30Secret').value = v; }", "test-sk")
        page.evaluate("() => document.querySelector('#gw').contentDocument.getElementById('m30SaveCred').click()")
        page.wait_for_function("() => !document.querySelector('#gw').contentDocument.getElementById('m30ConnectBtn').disabled", timeout=8000)
        ok("网盘凭据保存后连接按钮解锁")
        page.evaluate("() => document.querySelector('#gw').contentDocument.getElementById('m30ConnectBtn').click()")
        page.wait_for_function(
            "() => { const f = document.querySelector('#gw').contentDocument; return f.getElementById('m30AuthBox').textContent.includes('ABCD-EFGH'); }",
            timeout=15000)
        ok("设备码授权面板展示 user_code", "ABCD-EFGH")
        page.wait_for_function(
            "() => { const f = document.querySelector('#gw').contentDocument; return /已连接/.test(f.getElementById('m30Stat').textContent); }",
            timeout=15000)
        ok("设备码轮询换到 token，状态已连接")
        page.evaluate("() => document.querySelector('#gw').contentDocument.getElementById('m30Browse').click()")
        page.wait_for_function(
            "() => { const f = document.querySelector('#gw').contentDocument; return f.getElementById('m30List').textContent.includes('网盘扩展包.zip'); }",
            timeout=15000)
        lst = page.evaluate("() => document.querySelector('#gw').contentDocument.getElementById('m30List').textContent")
        check("网盘扩展包.zip" in lst and "子目录" in lst and "非扩展包" in lst, "网盘目录浏览与类型识别", lst.replace("\n", " ")[:80])
        page.evaluate("() => { const d = document.querySelector('#gw').contentDocument; d.querySelector('.nd-pick:not(:disabled)').click(); }")
        page.evaluate("() => document.querySelector('#gw').contentDocument.getElementById('m30Download').click()")
        page.wait_for_function(
            "() => { const f = document.querySelector('#gw').contentDocument; return f.getElementById('probeBox').textContent.includes('网盘扩展'); }",
            timeout=40000)
        ok("网盘下载并探测扩展包")
        install_selected()
        nd_txt = page.evaluate("() => window.__fsText('extension/网盘扩展/note.txt')")
        check(nd_txt == "from netdisk", "网盘扩展衔接一键导入落盘", "extension/网盘扩展 OK")

        # --- 8. 云账号 ---
        page.evaluate("() => document.querySelector('#gw').contentDocument.querySelector('.nav-item[data-go=\"cloud\"]').click()")
        page.evaluate("(v) => { const d = document.querySelector('#gw').contentDocument; d.getElementById('acctUser').value = v; }", "tester@example.com")
        page.evaluate("(v) => { const d = document.querySelector('#gw').contentDocument; d.getElementById('acctPass').value = v; }", "secret123")
        page.evaluate("() => document.querySelector('#gw').contentDocument.getElementById('acctLogin').click()")
        try:
            page.wait_for_function(
                "() => { const f = document.querySelector('#gw').contentDocument; return f.getElementById('acctName').textContent.includes('测试玩家'); }",
                timeout=8000)
        except Exception as e:
            print("DEBUG toast:", page.evaluate("() => document.querySelector('#gw').contentDocument.getElementById('toast').textContent"))
            print("DEBUG status:", page.evaluate("() => document.querySelector('#gw').contentWindow.eval('GeweishaBridge.m32AccountStatus()')"))
            print("DEBUG disabled:", page.evaluate("() => document.querySelector('#gw').contentDocument.getElementById('acctLogin').disabled"))
            print("DEBUG calls:", cloud_calls[-5:])
            raise
        acct = page.evaluate("() => document.querySelector('#gw').contentDocument.getElementById('acctName').textContent")
        friends = page.evaluate("() => document.querySelector('#gw').contentDocument.getElementById('friendList').textContent")
        check("测试玩家" in acct and "好友甲" in friends, "云账号登录与好友列表渲染", acct)
        page.evaluate("() => document.querySelector('#gw').contentDocument.getElementById('saveSyncNow').click()")
        page.wait_for_function(
            "() => { const f = document.querySelector('#gw').contentDocument; return f.getElementById('toast').textContent.includes('云存档已同步'); }",
            timeout=15000)
        ok("云存档同步到 CloudBase（saves + profiles 双表 upsert）")
        page.evaluate("() => document.querySelector('#gw').contentWindow.eval(\"GeweishaBridge.m32ChatFetch('room-1')\")")
        page.wait_for_function(
            "() => { const f = document.querySelector('#gw').contentDocument; return f.getElementById('chatLog').textContent.includes('你好'); }",
            timeout=15000)
        ok("房间聊天拉取并渲染")
        posts = [c for c in cloud_calls if c[0] == "POST"]
        check(len(posts) >= 3, "CloudBase REST 实际调用记录", f"POST={len(posts)}：" + ", ".join(u.split("/")[-1] for _, u in posts))

        # --- 9. 纯 JS inflate 兜底 ---
        src = open(os.path.join(INTEG, "geweisha_bridge.js"), encoding="utf8").read()
        m = re.search(r"function inflateRawJS\(src, usize\) \{.*?\n  \}\n", src, re.S)
        fn_src = m.group(0) if m else ""
        consts = "\n".join(re.search(r"var " + k + r" = \[[^\]]*\];", src).group(0)
                             for k in ("LBASE", "LEXTRA", "DBASE", "DEXTRA", "CLORDER"))
        if fn_src:
            fn_src = consts + "\n" + fn_src
        cases = inflate_cases()
        res = page.evaluate("""async (args) => {
          const {src, cases} = args;
          const fn = new Function('src', 'usize', src + '; return inflateRawJS(src, usize);');
          const out = [];
          for (const c of cases) {
            const bin = atob(c.b64); const u = new Uint8Array(bin.length);
            for (let i = 0; i < bin.length; i++) u[i] = bin.charCodeAt(i);
            try {
              const r = fn(u, c.len);
              const h = await crypto.subtle.digest('SHA-256', r);
              const hex = Array.from(new Uint8Array(h)).map(b => b.toString(16).padStart(2, '0')).join('');
              out.push({ len: r.length, sha: hex });
            } catch (e) { out.push({ err: String(e) }); }
          }
          return out;
        }""", {"src": fn_src, "cases": cases}) if fn_src else []
        inf_ok = bool(fn_src) and len(res) == len(cases)
        if inf_ok:
            for i, c in enumerate(cases):
                if res[i].get("err") or res[i].get("len") != c["len"] or res[i].get("sha") != c["sha"]:
                    inf_ok = False
                    break
        check(inf_ok, "纯 JS inflate 兜底算法与 zlib 输出逐字节一致", f"{len(cases)} cases")
        # 强制走纯 JS 路径验证 ZIP 解包：临时置空 DecompressionStream 后重复探测一次
        page.evaluate("() => { document.querySelector('#gw').contentWindow.eval('window.__DS = DecompressionStream; DecompressionStream = undefined;'); }")
        pick_and_wait("#pickZip", fx["zip"]["path"], "测试扩展")
        probe_txt2 = page.evaluate("() => document.querySelector('#gw').contentDocument.getElementById('probeBox').textContent")
        check("测试扩展" in probe_txt2, "无 DecompressionStream 时探测仍可用", "inflateRawJS 兜底")
        page.evaluate("() => { document.querySelector('#gw').contentWindow.eval('DecompressionStream = window.__DS;'); }")

        # --- 10. 无 Capacitor 宿主保持旧提示 ---
        p2 = ctx.new_page()
        p2.goto(f"{BASE}/geweisha_settings.html")
        p2.wait_for_function("() => /浏览器预览模式/.test(document.getElementById('stat').textContent)", timeout=10000)
        ok("桌面浏览器无宿主时保持「无原生桥」提示")

        browser.close()

    srv.shutdown()
    RESULT["summary"] = {"pass": RESULT["pass"], "fail": RESULT["fail"], "total": RESULT["pass"] + RESULT["fail"]}
    os.makedirs(OUT, exist_ok=True)
    with open(os.path.join(OUT, "m39_浏览器桥接验收.json"), "w", encoding="utf8") as f:
        json.dump(RESULT, f, ensure_ascii=False, indent=2)
    print("SUMMARY", RESULT["summary"])
    return 0 if RESULT["fail"] == 0 else 1


if __name__ == "__main__":
    raise SystemExit(main())
