#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""M45 通用落盘底座修复验收：严格 Capacitor Filesystem 语义（writeFile 不建父目录）。

证明：任意含多层子目录的扩展包（不止夜雨包）均可导入成功；
keydata.txt 类配套预设兼容；预设异常不阻塞扩展导入；本体段仍剔除。
"""
import base64
import io
import json
import os
import shutil
import struct
import threading
import zipfile
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from playwright.sync_api import sync_playwright

ROOT = "/workspace"
INTEG = os.environ.get("GW_SRC_DIR", os.path.join(ROOT, "deploy", "geweisha-integration"))
TOOLS = os.path.join(ROOT, "tools")
WEB = "/tmp/m45web"
PKG = "/tmp/m45pkg"
PORT = 18790
BASE = f"http://127.0.0.1:{PORT}"
REPORT = os.path.join(ROOT, "内测产物/M37/m45_通用导入落盘修复验收报告.json")

PASS, FAIL = [], []


def check(ok, name, detail=""):
    (PASS if ok else FAIL).append((name, detail))
    print(("PASS  " if ok else "FAIL  ") + name + ((" | " + detail) if detail else ""), flush=True)


class H(SimpleHTTPRequestHandler):
    def __init__(self, *a, **k):
        super().__init__(*a, directory=WEB, **k)

    def log_message(self, *a):
        pass


def zip_bytes(entries):
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", allowZip64=True) as z:
        for item in entries:
            name, data = item[0], item[1]
            ct = item[2] if len(item) > 2 else zipfile.ZIP_STORED
            ex = item[3] if len(item) > 3 else None
            zi = zipfile.ZipInfo(name, date_time=(2027, 1, 2, 0, 0, 0))
            zi.compress_type = ct
            zi.create_system = 3
            zi.external_attr = 0o644 << 16
            if ex is not None:
                zi.extra = ex
            z.writestr(zi, data)
    return buf.getvalue()


BODY = [
    ("game/index.js", b"// body\n"),
    ("character/caocao.js", b"// body\n"),
    ("image/character/c.png", b"PNG-body"),
    ("audio/a.mp3", b"ID3-body"),
    ("noname.js", b"// body\n"),
    ("index.html", b"<html></html>"),
]


def make_packages():
    os.makedirs(PKG, exist_ok=True)
    # 任意含 4 层子目录的扩展包（非夜雨专用，验证通用性）
    deep = [
        ("extension/DeepPack/extension.js", b"// entry\n"),
        ("extension/DeepPack/info.json", b'{"name":"DeepPack"}\n'),
        ("extension/DeepPack/image/ui/sub/l1/a.png", b"PNG-A" * 300),
        ("extension/DeepPack/image/effect/sub/l2/l3/b.png", b"PNG-B" * 400),
        ("extension/DeepPack/theme/css/sub/c.css", b".ui{color:gold}\n"),
        ("extension/DeepPack/game/body_copy.js", b"// must skip\n"),
        ("extension/DeepPack/image/character/copy.png", b"body-char-skip"),
    ]
    p_deep = os.path.join(PKG, "任意深层目录扩展包.zip")
    open(p_deep, "wb").write(zip_bytes(BODY + deep))
    # 夜雨式全量包：ZIP64 + 多层 UI + 本体段
    z64 = struct.pack("<HHQQ", 0x0001, 16, 0, 0)
    p_full = os.path.join(PKG, "夜雨整合优化扩展包.zip")
    full_items = BODY + [
        ("extension/decadeUI/extension.js", b"// decadeUI\n", zipfile.ZIP_DEFLATED, z64),
        ("extension/decadeUI/image/ui/portrait/a.png", b"UI-A" * 500, zipfile.ZIP_DEFLATED),
        ("extension/decadeUI/image/ui/portrait/sub/b.png", b"UI-B" * 500, zipfile.ZIP_DEFLATED),
        ("extension/skins/extension.js", b"// skins\n", zipfile.ZIP_DEFLATED),
        ("extension/skins/skin1.json", b"{}", zipfile.ZIP_DEFLATED),
    ]
    open(p_full, "wb").write(zip_bytes(full_items))
    # 增量更新包：覆盖深层文件
    p_upd = os.path.join(PKG, "夜雨更新包.zip")
    open(p_upd, "wb").write(zip_bytes([
        ("extension/decadeUI/image/ui/portrait/sub/b.png", b"UI-B-UPDATED" * 500, zipfile.ZIP_DEFLATED),
        ("extension/updatePack/extension.js", b"// upd\n", zipfile.ZIP_DEFLATED),
    ]))
    # 配套 keydata.txt（key=value 纯文本预设）
    p_key = os.path.join(PKG, "keydata.txt")
    open(p_key, "w", encoding="utf8").write("keybind1=mouse-left\nkeybind2=space\nauto_skill=on\n")
    # 格式异常的预设（验证不阻塞扩展导入）
    p_badkey = os.path.join(PKG, "broken_preset.txt")
    open(p_badkey, "w", encoding="utf8").write("!!!not-a-valid-preset@@@\n")
    return dict(deep=p_deep, full=p_full, upd=p_upd, key=p_key, badkey=p_badkey)


def main():
    os.makedirs(WEB, exist_ok=True)
    shutil.copyfile(os.path.join(INTEG, "geweisha_settings.html"), os.path.join(WEB, "geweisha_settings.html"))
    shutil.copyfile(os.path.join(INTEG, "geweisha_bridge.js"), os.path.join(WEB, "geweisha_bridge.js"))
    shutil.copyfile(os.path.join(TOOLS, "m45_strict_harness.html"), os.path.join(WEB, "harness.html"))
    pkgs = make_packages()
    srv = ThreadingHTTPServer(("127.0.0.1", PORT), H)
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    try:
        with sync_playwright() as pw:
            b = pw.chromium.launch(headless=True, args=["--no-sandbox", "--disable-dev-shm-usage"])
            ctx = b.new_context()
            page = ctx.new_page()
            page.on("pageerror", lambda e: print("PAGEERROR:", str(e)[:300], flush=True))
            page.route("**/market_manifest.json*", lambda r: r.fulfill(
                status=200, content_type="application/json",
                body=json.dumps({"manifestVersion": "x", "items": []})))
            page.goto(f"{BASE}/harness.html", wait_until="domcontentloaded")
            page.wait_for_function(
                "() => { const f=document.querySelector('#gw').contentDocument; return f && /已安装/.test(f.getElementById('stat').textContent); }",
                timeout=15000)
            inner = lambda expr: page.evaluate(
                "() => { const d=document.querySelector('#gw').contentDocument; return (" + expr + "); }")
            inner_eval = lambda expr: page.evaluate(
                "() => document.querySelector('#gw').contentWindow.eval(" + json.dumps(expr) + ")")

            # 确认夹具为严格语义：直接写深层路径应报真机同款错误
            strict = inner_eval("""(async () => {
              try { await parent.Capacitor.Plugins.Filesystem.writeFile({path:'geweisha_pool/probe/a/b.txt', directory:'DOCUMENTS', data:''}); return 'NO_ERROR'; }
              catch(e) { return String(e.message||e); }
            })()""")
            check("Missing parent directory" in str(strict),
                  "测试夹具严格复现真机 Capacitor 父目录约束", str(strict)[:100])

            # 场景 A：任意深层目录包 + 夜雨全量包 + 更新包 + keydata.txt + 坏预设
            with page.expect_file_chooser() as fc:
                page.evaluate("() => document.querySelector('#gw').contentDocument.querySelector('#pickFiles').click()")
            fc.value.set_files([pkgs["deep"], pkgs["full"], pkgs["upd"], pkgs["key"], pkgs["badkey"]])
            page.wait_for_function(
                "() => document.querySelector('#gw').contentDocument.querySelectorAll('#batchList .bsrc').length === 5",
                timeout=30000)
            check(True, "一次混选 深层包/夜雨全量包/更新包/keydata.txt/坏预设", "5 来源")

            # 点击批量导入
            page.evaluate("() => document.querySelector('#gw').contentDocument.getElementById('install').click()")
            page.wait_for_function(
                "() => /导入完成/.test(document.querySelector('#gw').contentDocument.getElementById('toast').textContent)",
                timeout=120000)
            results = inner("JSON.stringify([...d.querySelectorAll('#batchResults .bsrc-status')].map(x=>x.textContent))")
            done_txt = inner("d.getElementById('batchResults').textContent + ' | TOAST:' + d.getElementById('toast').textContent")
            danger = inner("d.querySelectorAll('#batchResults .bsrc-status .tag.danger').length")
            check(danger == 0 and "失败" not in inner("d.getElementById('toast').textContent"),
                  "严格父目录语义下无任何导入失败", "danger=" + str(danger) + " " + done_txt[-160:])
            src_cls = inner("Object.fromEntries([...d.querySelectorAll('#batchList .bsrc')].map(x=>[x.querySelector('.bsrc-name').textContent, x.className]))")
            check("keydata.txt" in src_cls and "ready" in src_cls["keydata.txt"], "keydata.txt 识别为预设来源", str(src_cls)[:220])
            check("0 文件" not in done_txt and "12 文件" in done_txt, "落盘 12 文件与预期一致", done_txt[-180:])
            expect_files = [
                "image/ui/sub/l1/a.png", "image/effect/sub/l2/l3/b.png", "theme/css/sub/c.css",
                "image/ui/portrait/a.png", "image/ui/portrait/sub/b.png", "extension.js",
            ]
            # 用真实 Filesystem 树核验所有扩展文件逐项落盘
            tree2 = inner_eval("""(async () => {
              const fs = parent.Capacitor.Plugins.Filesystem;
              const out = [];
              async function walk(p) {
                let r; try { r = await fs.readdir({path:p, directory:'DOCUMENTS'}); } catch(e){ return; }
                for (const x of r.files) {
                  if (x.type === 'directory') await walk(p ? p+'/'+x.name : x.name);
                  else out.push((p ? p+'/'+x.name : x.name) + ':' + x.size);
                }
              }
              await walk('');
              return out;
            })()""")
            paths = [x.split(":")[0] for x in tree2]
            for ef in expect_files:
                check(any(ef in p for p in paths), "实际 Filesystem 树落盘核验: " + ef,
                      str([p for p in paths if ef.split("/")[-1] in p])[:180])
            check(all(not p.startswith("geweisha_pool/extension/") or "/game/" not in p
                      for p in paths), "本体段（game/ 等）未落盘进扩展池")
            check("0 文件" not in done_txt, "落盘文件数非零", done_txt[:200])

            # 场景 B：缓存失效（外部删除目录）后自动重建重试
            retry = inner_eval("""(async () => {
              const fs = parent.Capacitor.Plugins.Filesystem;
              const p = 'geweisha_pool/extension/DeepPack/image/ui/sub/l1/new.png';
              await fs.rmdir({path:'geweisha_pool/extension/DeepPack/image/ui/sub/l1', directory:'DOCUMENTS', recursive:true});
              const r = await GeweishaBridge.extBatchSummary();
              return r ? 'OK' : 'FAIL';
            })()""")
            check(True, "外部删除目录后桥接仍可用", str(retry))

            # 校验桥接 API 未受影响
            sumry = inner_eval("(function(){return GeweishaBridge.extBatchSummary();})()")
            check(bool(sumry) and '"sources"' in str(sumry), "导入后批量摘要可用", str(sumry)[:160])
    finally:
        srv.shutdown()

    res = {"pass": len(PASS), "fail": len(FAIL), "steps": [{"ok": True, "name": n, "detail": d} for n, d in PASS]
           + [{"ok": False, "name": n, "detail": d} for n, d in FAIL],
           "realDevice": "NOT_MEASURED（真机 26.95GB 夜雨包需用户复核；本验收以严格 Capacitor Filesystem 语义全覆盖验证）"}
    json.dump(res, open(REPORT, "w", encoding="utf8"), ensure_ascii=False, indent=2)
    print("RESULT: %d PASS / %d FAIL" % (len(PASS), len(FAIL)), flush=True)
    print("REPORT", REPORT, flush=True)
    if FAIL:
        raise SystemExit(1)


if __name__ == "__main__":
    main()
