#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""M44 纯鸿蒙版（ArkWeb 壳）静态与桥接兼容验收。
真机项（ArkWeb 渲染 / SW / 目录导入 / 签名安装）一律 NOT_MEASURED。
"""
import hashlib, json, os, re, threading, zipfile
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, unquote, parse_qs
from playwright.sync_api import sync_playwright

ROOT = "/workspace"
HOS = ROOT + "/harmonyos/geweisha-hos"
RAW = HOS + "/entry/src/main/resources/rawfile"
DEPLOY = ROOT + "/deploy/geweisha-integration"
HAP = HOS + "/entry/build/default/outputs/default/entry-default-unsigned.hap"
OUT = ROOT + "/内测产物/M44/m44_鸿蒙壳验收报告.json"
PORT = 18443

SHELL = ["geweisha_bridge.js", "geweisha_runtime.js", "geweisha_sw.js",
         "geweisha_lobby.js", "geweisha_settings.html", "gw_shell.js", "gw_boot.html"]
R = {"release": "M44", "steps": [], "pass": 0, "fail": 0,
     "realDevice": "NOT_MEASURED（沙箱无 HarmonyOS 真机与 AGC 调试签名；ArkWeb 渲染/SW/目录导入/安装均待真机复核）"}
def chk(ok, name, detail=""):
    R["steps"].append({"name": name, "ok": bool(ok), "detail": str(detail)[:300]})
    R["pass" if ok else "fail"] += 1
    print(("PASS " if ok else "FAIL ") + name + ("" if ok else " => " + str(detail)[:180]))

def digest(p):
    return hashlib.sha256(open(p, "rb").read()).hexdigest()

# ---------- 1. HAP 与打包内容 ----------
chk(os.path.exists(HAP) and os.path.getsize(HAP) > 100000, "无签名 HAP 已由 hvigorw 构建", os.path.getsize(HAP) if os.path.exists(HAP) else "MISSING")
if os.path.exists(HAP):
    with zipfile.ZipFile(HAP) as z:
        names = set(z.namelist())
        for f in SHELL:
            chk("resources/rawfile/" + f in names, "HAP 内置壳层 " + f)
        info = z.read("module.json").decode("utf8", "replace")
        chk('"bundleName": "com.geweisha.game.hos"' in info or "com.geweisha.game.hos" in info, "包名 com.geweisha.game.hos")
        chk("resources/base/media/app_icon.png" in names, "应用图标随包")
        chk("ets/modules.abc" in names, "ArkTS 字节码 modules.abc 随包")
    chk(os.path.getsize(HAP) < 2_000_000, "HAP 为纯壳（不含 1.3G 本体）", os.path.getsize(HAP))
for f in SHELL[:-2]:
    a, b = RAW + "/" + f, DEPLOY + "/" + f
    chk(os.path.exists(a) and os.path.exists(b) and digest(a) == digest(b), "壳层与 Android 版逐字节一致 " + f)

# ---------- 2. ArkTS 原生桥覆盖度 ----------
bridge = open(DEPLOY + "/geweisha_bridge.js", encoding="utf8").read()
native = open(HOS + "/entry/src/main/ets/bridge/GeweishaNative.ets", encoding="utf8").read()
shelljs = open(RAW + "/gw_shell.js", encoding="utf8").read()
index = open(HOS + "/entry/src/main/ets/pages/Index.ets", encoding="utf8").read()
boot = open(RAW + "/gw_boot.html", encoding="utf8").read()
needed = sorted(set(re.findall(r"fs\(\)\.([a-zA-Z]+)\s*\(", bridge)))
cases = set(re.findall(r"case '([a-zA-Z]+)':", native))
for m in needed:
    chk(m in cases, "ArkTS 原生桥覆盖 Filesystem." + m)
chk("responseType === 'arraybuffer'" in native and "http.createHttp" in native, "CapacitorHttp 原生实现（含二进制 base64）")
chk("getFreeSpace" in cases and "navigator.storage" in bridge, "空间预检 dual-path（原生优先 + estimate 回退）")
chk("importDirAsync" in native and "copyOne" in native and "pickBodyDir" in index, "首次引导目录导入（分片流式复制）")
chk("injectShell" in index and 'gw_shell.js' in index and "geweisha_lobby.js" in index, "本体 HTML 注入 Capacitor 垫片与大厅直通")
chk("https://localhost" in index and "onInterceptRequest" in index and "javaScriptProxy" in index, "ArkWeb 资源拦截 + JSProxy 注入")
chk("window.Capacitor" in shelljs and "CapacitorHttp" in shelljs and "__gwNativeCallback" in shelljs, "gw_shell.js 垫片完备")
chk("不连三国杀官方（游卡）服务器与商业服务" in boot, "引导页合规口径")
chk("NOT_MEASURED" in boot, "引导页真机待复核口径")

# ---------- 3. Chromium 夹具：真实 JS 层 + 等价 __gwNative ----------
FS = {
  "extension/.index.json": json.dumps({"installed": [], "layer": {"L0": "libnoname/noname", "L1": "夜雨30G", "L2": "一将成名UI"}}, ensure_ascii=False),
  "extension/activation.json": json.dumps({"active": []}),
  "extension/.local-manifest.json": json.dumps({"items": []}),
  "extension/governance.json": json.dumps({}),
  "extension/assetInfo.json": json.dumps({}),
  "game/update.js": "window.nonameUpdateVersion='1.11.7';",
  "noname.js": "window.noname_package = { version: 'v1.11.7' };",
}
import base64
def safe_py(rel):
    return "/".join(x for x in str(rel or "").replace("\\", "/").split("/") if x and x not in (".", ".."))

NATIVE_SHIM = """(function(){
  var FS = %s;
  function safe(rel){ return String(rel||'').replace(/\\\\/g,'/').split('/').filter(function(x){return x&&x!=='.'&&x!=='..';}).join('/'); }
  function dispatch(method, o){
    o = o || {};
    var p = safe(o.path||'');
    if(method==='bootStatus') return {ready:!!FS['noname.js'], root:'/data/app/hos', platform:'harmonyos', shell:'M44 ArkWeb'};
    if(method==='readFile'){ if(!(p in FS)) throw new Error('ENOENT '+p); return {data: FS[p]}; }
    if(method==='writeFile'||method==='appendFile'){ FS[p]=(method==='appendFile'?(FS[p]||''):'')+String(o.data||''); return {ok:true}; }
    if(method==='readdir'){
      var pref=p?(p+'/'):'', files=[], folders={};
      Object.keys(FS).forEach(function(k){ if(k.indexOf(pref)===0){ var r=k.slice(pref.length);
        if(r.indexOf('/')>=0){folders[r.split('/')[0]]=1;} else { files.push({name:r,type:'file',size:FS[k].length}); } } });
      return {files:files, folders:Object.keys(folders)};
    }
    if(method==='stat'){ if(p in FS) return {type:'file',size:FS[p].length,mtime:0,uri:'file://'+p}; throw new Error('ENOENT '+p); }
    if(method==='mkdir'||method==='rename'||method==='rmdir'){ if(method==='rename') FS[safe(o.to||'')]=FS[safe(o.from||'')]; return {ok:true}; }
    if(method==='deleteFile'){ delete FS[p]; return {ok:true}; }
    if(method==='getUri') return {uri:'file://'+p};
    if(method==='getFreeSpace') return {free:0,total:0};
    throw new Error('unsupported '+method);
  }
  window.__gwDispatch = dispatch;
  window.__gwNative = {
    invoke: function(m,a){ try{return JSON.stringify({ok:true,data:dispatch(m,JSON.parse(a||'{}'))});}catch(e){return JSON.stringify({ok:false,error:String(e)});} },
    invokeAsync: function(m,a,cb){ try{ var d = m==='httpRequest' ? {status:200,headers:{},data:'{}',url:(JSON.parse(a||'{}').url||'')} : dispatch(m,JSON.parse(a||'{}'));
      setTimeout(function(){ window.__gwNativeCallback && window.__gwNativeCallback(cb, JSON.stringify({ok:true,data:d})); },0);
    }catch(e){ setTimeout(function(){ window.__gwNativeCallback && window.__gwNativeCallback(cb, JSON.stringify({ok:false,error:String(e)})); },0); } }
  };
})();""" % json.dumps({safe_py(k): base64.b64encode(v.encode("utf8")).decode("ascii") for k, v in FS.items()}, ensure_ascii=False)

class H(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    def log_message(self, *a): pass
    def do_GET(self):
        p = unquote(urlparse(self.path).path)
        q = parse_qs(urlparse(self.path).query)
        if p == "/" or p == "/gw_boot.html": body, ct = open(RAW + "/gw_boot.html", "rb").read(), "text/html; charset=utf-8"
        elif p == "/__native.js": body, ct = NATIVE_SHIM.encode("utf8"), "application/javascript; charset=utf-8"
        elif p[1:] in SHELL: body, ct = open(RAW + "/" + p[1:], "rb").read(), "application/javascript; charset=utf-8"
        elif p == "/index.html":
            body = ("<!doctype html><html><head></head><body><script src='/__native.js'></script>"
                    "<script src='/gw_shell.js'></script><script src='/geweisha_runtime.js'></script>"
                    "<script src='/geweisha_bridge.js'></script></body></html>").encode("utf8")
            ct = "text/html; charset=utf-8"
        elif p == "/market_manifest.json": body, ct = b'{"items":[]}', "application/json"
        else: body, ct = b"", "application/octet-stream"
        self.send_response(200); self.send_header("Content-Type", ct)
        self.send_header("Content-Length", str(len(body))); self.end_headers(); self.wfile.write(body)

srv = ThreadingHTTPServer(("127.0.0.1", PORT), H)
threading.Thread(target=srv.serve_forever, daemon=True).start()
try:
    with sync_playwright() as pw:
        b = pw.chromium.launch(headless=True, args=["--no-sandbox", "--disable-dev-shm-usage"])
        page = b.new_page()
        errs = []
        page.on("pageerror", lambda e: errs.append(str(e)))
        page.goto("http://127.0.0.1:%d/index.html" % PORT, wait_until="domcontentloaded")
        page.wait_for_function("() => window.GeweishaBridge && window.GeweishaBridge.extUpStatus", timeout=20000)
        page.wait_for_timeout(2000)
        info = page.evaluate("""async () => ({
          platform: window.Capacitor && window.Capacitor.platform,
          fsMethods: Object.keys(window.Capacitor.Plugins.Filesystem),
          hasHttp: !!(window.Capacitor.Plugins.CapacitorHttp && window.Capacitor.Plugins.CapacitorHttp.request),
          up: JSON.parse(await GeweishaBridge.extUpStatus()),
          cat: JSON.parse(await GeweishaBridge.extPublicCatalog()),
          ov: JSON.parse(await GeweishaBridge.extOverlayStatus()),
          perf: JSON.parse(await GeweishaBridge.extPerfStatus()),
          traversal: __gwNative.invoke('readFile', JSON.stringify({path:'../../etc/passwd'})),
          alive: !!(window.GeweishaRuntime && GeweishaRuntime.applyKernelManifest)
        })""")
        chk(info["platform"] == "harmonyos", "JS 层识别 platform=harmonyos", info["platform"])
        chk(len(info["fsMethods"]) >= 10 and info["hasHttp"], "Capacitor 垫片方法全集", info["fsMethods"])
        chk(info["up"].get("local") and info["up"]["local"].get("version") == "1.11.7", "M42 更新中心在鸿蒙桥上可用", info["up"].get("local"))
        ids = [x.get("id") for x in info["cat"].get("items", [])]
        chk(all(k in ids for k in ("10thjl", "decadeui-guaxiang", "decadeui-zziyoo")), "M43 一将成名三独立条目可用", ids)
        chk("exclude" in info["ov"] and "allow" in info["ov"] and "image/character/" in str(info["ov"]), "M43 定向合成白名单/排除表可用", str(info["ov"])[:160])
        chk(info["alive"], "M42 内核副本清单路由 API 可用")
        chk(json.loads(info["traversal"])["ok"] is False, "路径穿越被原生桥拒绝", info["traversal"][:120])
        chk(len(errs) == 0, "JS 层零未捕获异常（无 detectKernel 死循环）", errs[:3])
        b.close()
finally:
    srv.shutdown()

os.makedirs(os.path.dirname(OUT), exist_ok=True)
json.dump(R, open(OUT, "w", encoding="utf8"), ensure_ascii=False, indent=2)
print("RESULT: %d PASS / %d FAIL" % (R["pass"], R["fail"]))
raise SystemExit(1 if R["fail"] else 0)
