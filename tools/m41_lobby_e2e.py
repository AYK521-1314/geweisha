#!/usr/bin/env python3
"""M41 大厅直通选项与扩展 · 真实内核端到端验收。

从交付 APK 的 assets/public 直接加载真实无名杀 v1.11.7 内核（1:1 相同 bundle），
只把 preload 的平台判定在测试网关层临时指向 android（浏览器无 Capacitor 原生桥，
交付 APK 本身不改）。验证：
  1. 对局中（菜单隐藏）不显示大厅「选项」按钮；
  2. 打开原生菜单/大厅后，右上角出现「选项」入口；
  3. 点开「选项」面板：Shadow DOM 隔离内核全局 div 样式，6 个原生页签 + 戈帷杀扩展中心；
  4. 点击页签可直接切换原生 选项/扩展 等页面，无需先进入任何模式；
  5. 点「戈帷杀扩展中心」全屏打开 geweisha_settings.html，「返回大厅」可关闭；
  6. ESC 关闭面板；无原生页签时（第三方主题）退回直接打开扩展中心。
"""
import json, os, re, sys, threading, time, zipfile
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, unquote

from playwright.sync_api import sync_playwright

ROOT = "/workspace"
APK = os.path.join(ROOT, "内测产物", "M37", "geweisha-allinone-com.geweisha.game.apk")
OUT = os.path.join(ROOT, "内测产物", "M37", "m41_大厅直通验收报告.json")
PORT = 18871
BASE = f"http://localhost:{PORT}"
RES = {"steps": [], "pass": 0, "fail": 0}

MIME = {".js": "text/javascript", ".mjs": "text/javascript", ".ts": "text/javascript", ".json": "application/json",
        ".css": "text/css", ".html": "text/html", ".webp": "image/webp", ".png": "image/png", ".jpg": "image/jpeg",
        ".jpeg": "image/jpeg", ".gif": "image/gif", ".svg": "image/svg+xml", ".mp3": "audio/mpeg", ".ogg": "audio/ogg",
        ".woff2": "font/woff2", ".woff": "font/woff", ".ttf": "font/ttf", ".otf": "font/otf", ".wasm": "application/wasm"}


def check(cond, name, detail=""):
    RES["steps"].append({"name": name, "ok": bool(cond), "detail": detail})
    if cond:
        RES["pass"] += 1
    else:
        RES["fail"] += 1
    print(("PASS  " if cond else "FAIL  ") + name + ((" | " + str(detail)) if detail else ""))


def make_server():
    z = zipfile.ZipFile(APK)
    names = set(z.namelist())
    preload_src = z.read("assets/public/preload.js").decode("utf8")
    preload_test = preload_src.replace("const platform = Capacitor.getPlatform();",
                                       'const platform = "android"; /* M41 TEST HARNESS ONLY */', 1)

    class H(BaseHTTPRequestHandler):
        protocol_version = "HTTP/1.1"
        def log_message(self, *a): pass
        def do_GET(self): self.serve(False)
        def do_HEAD(self): self.serve(True)
        def serve(self, head):
            p = unquote(urlparse(self.path).path)
            if p == "/service-worker.js":
                b = b"self.addEventListener('install',()=>self.skipWaiting());self.addEventListener('activate',e=>e.waitUntil(self.clients.claim()));"
                self.send_response(200); self.send_header("Content-Type", "text/javascript")
                self.send_header("Content-Length", str(len(b))); self.end_headers()
                if not head: self.wfile.write(b)
                return
            if p == "/jit-test.ts":
                b = b"export const text = 'noop';"
                self.send_response(200); self.send_header("Content-Type", "text/javascript")
                self.send_header("Content-Length", str(len(b))); self.end_headers()
                if not head: self.wfile.write(b)
                return
            rel = p.lstrip("/") or "index.html"
            if rel == "preload.js":
                data = preload_test.encode("utf8")
                self.send_response(200); self.send_header("Content-Type", "text/javascript; charset=utf-8")
                self.send_header("Content-Length", str(len(data))); self.end_headers()
                if not head: self.wfile.write(data)
                return
            cand = "assets/public/" + rel
            if cand not in names and "node_modules/.pnpm/" in cand:
                cand = cand.replace("node_modules/.pnpm/", "node_modules/_pnpm/")
            if cand not in names:
                self.send_response(404); self.send_header("Content-Length", "0"); self.end_headers()
                return
            info = z.getinfo(cand)
            ext = os.path.splitext(cand)[1].lower()
            ctype = MIME.get(ext) or "application/octet-stream"
            if ctype.startswith("text/") or "javascript" in ctype or ctype == "application/json":
                ctype += "; charset=utf-8"
            self.send_response(200)
            self.send_header("Content-Type", ctype)
            self.send_header("Content-Length", str(info.file_size))
            self.send_header("Cache-Control", "no-store")
            self.end_headers()
            if head: return
            try:
                with z.open(cand) as f:
                    while True:
                        c = f.read(1024 * 1024)
                        if not c: break
                        self.wfile.write(c)
            except Exception:
                pass

    srv = ThreadingHTTPServer(("127.0.0.1", PORT), H)
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    return srv


def main():
    srv = make_server()
    logs = []
    try:
        with sync_playwright() as pw:
            b = pw.chromium.launch(headless=True)
            ctx = b.new_context(viewport={"width": 800, "height": 450})
            p = ctx.new_page()
            p.on("console", lambda m: logs.append((m.type, m.text[:300])))
            p.on("pageerror", lambda e: logs.append(("PAGEERR", str(e)[:400])))
            p.add_init_script("try{localStorage.setItem('geweisha_credits_seen_v1','1');"
                              "localStorage.setItem('gplv3_noname_alerted','true')}catch(e){}")
            p.goto(BASE + "/index.html", wait_until="domcontentloaded", timeout=60000)
            p.wait_for_selector(".menu-container", timeout=40000)
            p.wait_for_timeout(600)

            check(p.evaluate("() => !!window.__gwLobby") and p.evaluate("() => typeof __gwLobby.visible === 'function'"),
                  "大厅入口脚本已注入并暴露 __gwLobby")
            check(p.evaluate("() => !__gwLobby.visible()"), "对局中/菜单隐藏时不显示大厅选项按钮")

            # 关闭新手向导，点对局左上角原生「选项」打开大厅/菜单
            p.get_by_text("跳过向导", exact=True).click()
            p.wait_for_timeout(450)
            opened = p.evaluate("""() => { for (const el of document.querySelectorAll('#system1>div,#system2>div,#system>div')) {
                if ((el.textContent||'').trim()==='选项') { el.click(); return true; } } return false; }""")
            p.wait_for_timeout(900)
            check(opened and not p.evaluate("() => document.querySelector('.menu-container').classList.contains('hidden')"),
                  "原生菜单/大厅已打开")
            check(p.evaluate("() => __gwLobby.visible()"), "大厅「选项」入口自动出现")
            fab = p.evaluate("""() => { const r=document.getElementById('gw-lobby-root').shadowRoot.getElementById('gw-lobby-fab');
                const cs=getComputedStyle(r); const b=r.getBoundingClientRect();
                return {text:r.textContent.trim(), display:cs.display, top:Math.round(b.top), right:Math.round(innerWidth-b.right)}; }""")
            check("选项" in fab["text"] and fab["display"] != "none", "入口文案为「选项」且可见", fab)
            check(p.evaluate("() => !!document.getElementById('gw-lobby-fab') === false && !!document.getElementById('gw-lobby-root').shadowRoot"),
                  "浮层位于 Shadow DOM，不与内核 DOM/样式冲突")

            # 打开面板
            p.click("#gw-lobby-fab")
            p.wait_for_timeout(450)
            sheet = p.evaluate("""() => { const sr=document.getElementById('gw-lobby-root').shadowRoot;
                const s=sr.getElementById('gw-lobby-sheet'); const r=s.getBoundingClientRect();
                const head=sr.querySelector('.gw-lb-head'); const cs=getComputedStyle(head);
                return {cls:s.className, w:Math.round(r.width), h:Math.round(r.height), headPos:cs.position,
                        tabs:[...s.querySelectorAll('[data-gw-tab]')].map(x=>x.getAttribute('data-gw-tab')),
                        consoleBtn:!!s.querySelector('[data-gw-console]')}; }""")
            check("show" in sheet["cls"] and sheet["w"] >= 480 and sheet["headPos"] != "absolute",
                  "选项面板正常打开且未被内核全局样式压扁", sheet)
            check(sheet["tabs"] == ["选项", "扩展", "武将", "卡牌", "其它", "开始"] and sheet["consoleBtn"],
                  "面板含 6 个原生页签与戈帷杀扩展中心入口", sheet["tabs"])

            # 切换原生页签：扩展
            p.click('#gw-lobby-sheet [data-gw-tab="扩展"]')
            p.wait_for_timeout(700)
            ext = p.evaluate("""() => ({active:document.querySelector('.menu-tab>div.active')?.innerText,
                left:[...document.querySelectorAll('.menu-content .left.pane>div')].filter(x=>x.offsetParent).map(x=>x.innerText.trim())})""")
            check(ext["active"] == "扩展" and any("戈帷杀" in x for x in ext["left"]),
                  "无需进入对局即可切到原生「扩展」页并看到戈帷杀·扩展中心", ext["active"])

            # 切换原生页签：选项
            p.click("#gw-lobby-fab"); p.wait_for_timeout(320)
            p.click('#gw-lobby-sheet [data-gw-tab="选项"]')
            p.wait_for_timeout(600)
            opt = p.evaluate("""() => ({active:document.querySelector('.menu-tab>div.active')?.innerText,
                left:[...document.querySelectorAll('.menu-content .left.pane>div')].filter(x=>x.offsetParent).map(x=>x.innerText.trim()).slice(0,6)})""")
            check(opt["active"] == "选项", "「游戏选项」页签可直接切换", opt["left"])

            # 直接打开戈帷杀扩展中心
            p.click("#gw-lobby-fab"); p.wait_for_timeout(320)
            p.click("#gw-lobby-sheet [data-gw-console]")
            p.wait_for_timeout(2000)
            con = p.evaluate("""() => { const sr=document.getElementById('gw-lobby-root').shadowRoot;
                const c=sr.getElementById('gw-lobby-console'); return {cls:c.className,
                frame: sr.getElementById('gw-lobby-console-frame').getAttribute('src')}; }""")
            check("show" in con["cls"] and "geweisha_settings.html" in (con["frame"] or ""),
                  "扩展中心全屏浮层已打开并加载 geweisha_settings.html", con["frame"][:60] if con["frame"] else "")
            fr = p.frame_locator("#gw-lobby-console-frame")
            h1 = fr.locator("h1").first.inner_text(timeout=12000)
            check("扩展中心" in h1, "扩展中心首屏真实渲染", h1[:40])
            fr.locator('.nav-item[data-go="import"]').click()
            p.wait_for_timeout(500)
            check(fr.locator('[data-page="import"].active').count() > 0, "扩展中心「一键导入」可从大厅直达")

            p.click("#gw-lobby-console-back")
            p.wait_for_timeout(500)
            closed = p.evaluate("""() => { const sr=document.getElementById('gw-lobby-root').shadowRoot;
                return sr.getElementById('gw-lobby-console').className; }""")
            check("show" not in closed, "「返回大厅」关闭扩展中心回到大厅")

            # ESC 关闭面板
            p.click("#gw-lobby-fab"); p.wait_for_timeout(320)
            p.keyboard.press("Escape"); p.wait_for_timeout(300)
            esc_cls = p.evaluate("""() => document.getElementById('gw-lobby-root').shadowRoot.getElementById('gw-lobby-sheet').className""")
            check("show" not in esc_cls, "ESC 可关闭选项面板")

            # 无原生页签（第三方主题）时回退直接打开扩展中心
            p.evaluate("""() => { document.querySelectorAll('.menu-tab>div').forEach(x=>x.remove()); }""")
            p.click("#gw-lobby-fab"); p.wait_for_timeout(300)
            p.click('#gw-lobby-sheet [data-gw-tab="扩展"]')
            p.wait_for_timeout(1200)
            fb = p.evaluate("""() => document.getElementById('gw-lobby-root').shadowRoot.getElementById('gw-lobby-console').className""")
            check("show" in fb, "第三方主题无原生页签时自动回退打开扩展中心")

            errs = [t for t in logs if t[0] == "PAGEERR"]
            check(not errs, "全程无页面脚本异常", str(errs[:1]))
            b.close()
    finally:
        srv.shutdown()

    RES["generatedAt"] = time.strftime("%Y-%m-%d %H:%M:%S")
    RES["apk"] = APK
    RES["summary"] = f"{RES['pass']} PASS / {RES['fail']} FAIL"
    RES["note"] = "本地 Chromium 加载交付 APK 真实内核验证（测试网关仅把 preload 平台判定临时指向 android，模拟真机 Capacitor 平台）；不替代真机验收。"
    json.dump(RES, open(OUT, "w", encoding="utf8"), ensure_ascii=False, indent=2)
    print("\nSUMMARY:", RES["summary"], "->", OUT)
    return 0 if RES["fail"] == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
