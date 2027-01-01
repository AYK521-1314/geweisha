#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""M29 验收：Range 中央目录与整包抽验误差 0、manifest 一致性、App 折叠列表与 30 分钟缓存、合规门禁。"""

from __future__ import annotations

import json
import re
import subprocess
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "tools"))
from m29_content_stats import build_extension_items  # noqa: E402
from m29_zip_range import RangeReader, parse_central_dir  # noqa: E402

TMP = Path("/root/.codebuddy/artifact/2f8a7d30-9c21-4f0b-1dac-207517528000/m29")
LOCAL_ZIP = TMP / "UI-1.5.2.zip"
MANIFEST_MAIN = ROOT / "public_packs" / "dist" / "mirror_l1" / "market_manifest.json"
MANIFEST_SITE = ROOT / "m15_site" / "market_manifest.json"
PAGE = ROOT / "src" / "android-build" / "hall_assets" / "m26_import" / "index.html"
APK = ROOT / "内测产物" / "M29" / "geweisha-M29-扩展市场薄壳.apk"
URL = "https://github.com/zziyoo/decadeUI/releases/download/v1.5.2/UI-1.5.2.zip"


def run(cmd, cwd=None, timeout=120):
    p = subprocess.run(cmd, cwd=cwd or ROOT, capture_output=True, text=True, timeout=timeout)
    return p.returncode, p.stdout, p.stderr


def check_range_zero_error():
    if not LOCAL_ZIP.exists():
        rc, _, err = run(["curl", "-sL", "--max-time", "180", "-o", str(LOCAL_ZIP), URL], timeout=200)
        if rc != 0:
            return {"pass": False, "error": "下载抽验包失败：" + err}

    reader = RangeReader(URL)
    entries, meta = parse_central_dir(reader)
    with zipfile.ZipFile(LOCAL_ZIP) as z:
        ref = [(i.filename, i.file_size, i.compress_size, i.compress_type) for i in z.infolist()]
        got = [(e.name, e.uncomp, e.comp, e.method) for e in entries]
        ref_exts = build_extension_items([(i.filename, i.file_size) for i in z.infolist()],
                                         "zziyoo/decadeUI", "十周年UI")
    got_exts = build_extension_items([(e.name, e.uncomp) for e in entries], "zziyoo/decadeUI", "十周年UI")
    keys = ["bytes", "files", "characters", "skins", "voices", "voiceFormats",
            "skeletonAnimations", "fonts", "fontFormats", "images", "characterImages",
            "categoryShare", "topDirs", "notes"]
    stat_errors = [k for k in keys if ref_exts[0].get(k) != got_exts[0].get(k)]
    exact = ref == got
    manifest = json.loads(MANIFEST_MAIN.read_text(encoding="utf-8"))
    m = next((i for i in manifest["items"] if i["id"] == "zziyoo/decadeUI"), None)
    manifest_errors = []
    if not m:
        manifest_errors.append("manifest 缺少 zziyoo/decadeUI")
    else:
        st = m.get("stats") or {}
        for k in keys:
            if st.get(k) != ref_exts[0].get(k):
                manifest_errors.append(k)
    ok = exact and not stat_errors and not manifest_errors
    return {
        "pass": ok,
        "entries": len(entries),
        "exact_entry_match": exact,
        "stat_error_count": len(stat_errors),
        "manifest_error_count": len(manifest_errors),
        "range_bytes": reader.bytes_read,
        "archive_bytes": meta["archive_size"],
        "saved_percent": round((1 - reader.bytes_read / max(1, meta["archive_size"])) * 100, 2),
        "stats": {k: (m or {}).get("stats", {}).get(k) for k in
                  ("characters", "skins", "voices", "fonts", "skeletonAnimations")},
    }


def check_manifest():
    a = MANIFEST_MAIN.read_bytes()
    b = MANIFEST_SITE.read_bytes() if MANIFEST_SITE.exists() else b""
    d = json.loads(a.decode("utf-8"))
    items = d.get("items") or []
    fact_ok = all(
        (i.get("factLine", "").startswith("统计基于仓库 Release 包")
         if i.get("hasStats") else "未提供打包内容统计" in str(i.get("statsStatus")))
        for i in items
    )
    return {
        "pass": a == b and bool(items) and fact_ok and d.get("cacheTtlMinutes") == 30,
        "items": len(items),
        "with_stats": sum(1 for i in items if i.get("hasStats")),
        "fallback": sum(1 for i in items if not i.get("hasStats")),
        "manifest_version": d.get("manifestVersion"),
        "site_identical": a == b,
        "fact_line_ok": fact_ok,
    }


def check_app_chain():
    html = PAGE.read_text(encoding="utf-8")
    js = re.findall(r"<script(?![^>]*src=)[^>]*>(.*?)</script>", html, re.S)[0]
    Path("/tmp/m29_page_check.js").write_text(js, encoding="utf-8")
    rc, _, err = run(["node", "--check", "/tmp/m29_page_check.js"])
    if rc != 0:
        return {"pass": False, "error": "内联 JS 语法错误：" + err}

    manifest = json.loads(MANIFEST_MAIN.read_text(encoding="utf-8"))
    node_script = r"""
const fs=require('fs'),vm=require('vm');
const html=fs.readFileSync(process.argv[2],'utf8');
const js=html.match(/<script(?![^>]*src=)[^>]*>([\s\S]*?)<\/script>/)[1];
let clock=Date.parse('2027-01-01T00:00:00Z');
const store={};
const els={};
function el(id){return els[id]||(els[id]={id,innerHTML:'',textContent:'',value:'',style:{},disabled:false,
  addEventListener(ev,fn){this['on_'+ev]=fn;}});}
const calls=[];
const B={
  extState:()=>JSON.stringify({status:{installed:0,enabled:0},list:[]}),
  extRoster:()=>'[]', extOnlineInfo:()=>JSON.stringify({bodyInstalled:false}),
  marketManifestUrl:()=>'https://raw.githubusercontent.com/AYK521-1314/geweisha/main/m15_site/market_manifest.json',
  marketFetch:()=>calls.push('fetch'),
  marketDownload:u=>calls.push('download:'+u),
  marketCopy:t=>{calls.push('copy:'+t);return 'ok';}
};
const sandbox={console,Date:{now:()=>clock},setInterval:()=>0,clearInterval:()=>{},
  URL,WebSocket:function(){this.readyState=3;this.close=()=>{}},
  document:{getElementById:el},
  localStorage:{getItem:k=>store[k]||null,setItem:(k,v)=>{store[k]=v;}},
  window:{GeweishaBridge:B},B};
sandbox.window.window=sandbox.window;
vm.createContext(sandbox);
vm.runInContext(js,sandbox);
const m1=JSON.parse(fs.readFileSync(process.argv[3],'utf8'));
const out={};
out.initial_fetch=calls.filter(x=>x==='fetch').length;
vm.runInContext('window.Geweisha.onExt({type:"market",data:'+JSON.stringify(JSON.stringify(m1))+'})',sandbox);
out.card_html=el('marketList').innerHTML;
out.meta_html=el('marketMeta').innerHTML;
vm.runInContext('MK.open.add("zziyoo/decadeUI");marketRender();',sandbox);
el('marketList').on_click({target:{closest:()=>({dataset:{mkDl:m1.items[0].downloadUrl}})}});
el('marketList').on_click({target:{closest:()=>({dataset:{mkCopy:m1.items[0].repoUrl}})}});
out.actions=calls.filter(x=>x.startsWith('download:')||x.startsWith('copy:'));
clock+=29*60*1000;
vm.runInContext('marketLoad(false)',sandbox);
out.fetch_before_ttl=calls.filter(x=>x==='fetch').length;
clock+=2*60*1000;
vm.runInContext('marketLoad(false)',sandbox);
out.fetch_after_ttl=calls.filter(x=>x==='fetch').length;
const m2=JSON.parse(JSON.stringify(m1));
m2.manifestVersion='updated999';m2.generatedAt='2027-01-08T02:00:00Z';
for(const i of m2.items)i.scanDate='2027-01-08';
vm.runInContext('window.Geweisha.onExt({type:"market",data:'+JSON.stringify(JSON.stringify(m2))+'})',sandbox);
out.updated_meta=el('marketMeta').innerHTML;
console.log(JSON.stringify(out));
"""
    Path("/tmp/m29_app_check.cjs").write_text(node_script, encoding="utf-8")
    rc, stdout, err = run(["node", "/tmp/m29_app_check.cjs", str(PAGE), str(MANIFEST_MAIN)], timeout=30)
    if rc != 0:
        return {"pass": False, "error": "App 行为测试失败：" + err}
    d = json.loads(stdout.strip().splitlines()[-1])
    h = d["card_html"]
    checks = {
        "one_line_card": "十周年UI" in h and "展开详情 ▾" in h,
        "stats_present": all(x in h for x in ("武将 <b>0</b>", "皮肤/立绘 <b>1016</b>",
                                              "语音 <b>249</b>", "骨骼动画 <b>94</b>", "字体 <b>8</b>")),
        "source_and_hints": "仓库：" in h and "提示" in h and "统计基于仓库 Release 包" in h,
        "two_buttons": "下载到本机" in h and "仅复制仓库地址" in h,
        "download_and_copy_wired": any(x.startswith("download:https://github.com/zziyoo/decadeUI") for x in d["actions"])
                                and "copy:https://github.com/zziyoo/decadeUI" in d["actions"],
        "fact_line_shown": "统计基于仓库 Release 包" in h,
        "cache_30min": d["initial_fetch"] == 1 and d["fetch_before_ttl"] == 1 and d["fetch_after_ttl"] == 2,
        "version_date_refresh": "2027-01-08" in d["updated_meta"] and "updated999" in d["updated_meta"],
        "fallback_repo": "暂无内容统计" in h and "未提供打包内容统计" in h,
    }
    return {"pass": all(checks.values()), "checks": checks, "manifest_date": "2027-01-08"}


def check_apk():
    if not APK.exists():
        return {"pass": False, "error": "M29 APK 尚未归档"}
    with zipfile.ZipFile(APK) as z:
        page = z.read("assets/m26_import/index.html").decode("utf-8")
        man = z.read("AndroidManifest.xml")
    rc, out, _ = run(["/opt/android-sdk/build-tools/36.0.0/apksigner", "verify", "--print-certs", str(APK)])
    rc2, perm, _ = run(["/opt/android-sdk/build-tools/36.0.0/aapt2", "dump", "permissions", str(APK)])
    return {
        "pass": rc == 0 and "扩展市场（M29" in page and "android.permission.INTERNET" in perm,
        "size": APK.stat().st_size,
        "signed": rc == 0,
        "market_ui_in_apk": "扩展市场（M29" in page,
        "internet_permission": "android.permission.INTERNET" in perm,
    }


def main():
    checks = {
        "range_zero_error": check_range_zero_error(),
        "manifest": check_manifest(),
        "app_chain": check_app_chain(),
        "apk": check_apk(),
    }
    rc, out, err = run(["python3", "tools/check_banned_assets.py"])
    checks["compliance"] = {"pass": rc == 0, "tail": out.strip().splitlines()[-1] if out.strip() else err.strip()}
    report = {"PASS": all(v.get("pass") for v in checks.values()), "checks": checks}
    out_path = ROOT / "内测产物" / "M29" / "m29_验收报告.json"
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False, indent=2))
    return 0 if report["PASS"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
