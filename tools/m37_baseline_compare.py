#!/usr/bin/env python3
"""M37 优化前/后可复现对照测量（Chromium 壳内模拟，非真机 Perfetto）。

生成 60 个扩展 × 200 文件 = 12,000 条文件元数据、4,000 个将池头像节点，
分别测量：
  1) 启动枚举：全目录递归扫描 vs .index.json + activation.json 查表；
  2) 将池切页首屏：一次性生成全部头像并解码 vs 可视区懒挂载 + 离屏位图回收；
  3) 滚动 60 帧掉帧数与 JS 堆增量。
输出如实标注为「壳内模拟对照」，并附真机 Perfetto / dumpsys 命令。
"""
import json, os, threading, time
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from playwright.sync_api import sync_playwright

ROOT = "/workspace"
OUT = os.path.join(ROOT, "内测产物", "M37")
PORT = 18780

HTML = r"""<!doctype html><html lang="zh-CN"><head><meta charset="utf-8"><title>M37 对照测量</title>
<style>body{margin:0;background:#14100E;color:#F4EFE6;font:14px system-ui}
#pool{height:70vh;overflow-y:auto;display:grid;grid-template-columns:repeat(10,1fr);gap:6px;padding:8px}
.av{width:64px;height:64px;background-size:cover;background-color:#2a211b;border:1px solid #C8A45C}</style></head><body>
<div id="pool"></div>
<script>
const EXTS = 60, PER_EXT = 200, NODES = 4000;
const index = { indexVersion: 2, kernel: '1.11.7', extensions: {} };
const tree = { type:'dir', children:{ extension:{ type:'dir', children:{} } } };
let totalFiles = 0;
for (let e = 0; e < EXTS; e++) {
  const nm = 'ext_' + String(e).padStart(2,'0');
  const folder = { type:'dir', children:{} }, entries = {};
  let bytes = 0;
  for (let f = 0; f < PER_EXT; f++) {
    const rel = (f % 2 ? 'image/character/' : 'audio/') + 'asset_' + f + (f % 2 ? '.png' : '.mp3');
    const size = 4096 + ((e * 31 + f * 17) % 200000);
    folder.children[rel.split('/').pop()] = { type:'file', size };
    entries[rel] = { size, sha256: 'sha_' + e + '_' + f, type: f % 2 ? '图片' : '音频', status: 'active' };
    bytes += size; totalFiles++;
  }
  tree.children.extension.children[nm] = folder;
  index.extensions[nm] = { name: nm, files: PER_EXT, bytes, entries };
}
const activation = { tier:'balanced', extWhitelist: Object.keys(index.extensions), lruBytes: 268435456, virtualize: true };
const idxText = JSON.stringify(index), actText = JSON.stringify(activation);
const idxBytes = new TextEncoder().encode(idxText).length;
const manifestBlob = new Blob([idxText, actText]);

/* 原生文件系统 IPC 建模：每次 readdir/stat/readFile 计 0.05ms（真机通常更高） */
const IPC_MS = 0.05;
let ipcCalls = 0;
/* 优化前：全目录递归扫描 + 逐文件 stat + 逐个读 info/extension.js */
async function naiveEnum() {
  let cost = 0;
  const dirs = Object.keys(tree.children.extension.children);
  cost += IPC_MS; ipcCalls++; // readdir('extension')
  for (const nm of dirs) {
    const stack = [tree.children.extension.children[nm]];
    cost += IPC_MS; ipcCalls++; // readdir(extension/<nm>)
    while (stack.length) {
      const cur = stack.pop();
      for (const child of Object.values(cur.children)) {
        if (child.type === 'directory') { cost += IPC_MS; ipcCalls++; stack.push(child); }
        else { cost += IPC_MS; ipcCalls++; } // stat(file) 取 size
      }
    }
    cost += IPC_MS * 2; ipcCalls += 2; // checkFile(extension.js) + readFileAsText(info.json)
  }
  return { dirs, cost, ipc: ipcCalls };
}
/* 优化后：只读 .index.json + activation.json（2 次 IPC），零递归 */
async function manifestEnum() {
  const idx = JSON.parse(await manifestBlob.slice(0, idxBytes).text());
  const act = JSON.parse(await manifestBlob.slice(idxBytes).text());
  return { dirs: act.extWhitelist.slice(), cost: IPC_MS * 2, ipc: 2 };
}
/* 模拟头像解码开销（与位图尺寸成正比） */
function decodeCost(url) { let s=0; for (let i=0;i<1600;i++) s += (i ^ url.length) & 15; return s; }

/* 优化前：一次性生成全部将池 DOM 并立刻挂载全部头像背景 */
async function naivePool() {
  const pool = document.getElementById('pool'); pool.innerHTML=''; pool.style.contentVisibility='visible';
  const t0 = performance.now();
  const frag = document.createDocumentFragment();
  for (let i = 0; i < NODES; i++) {
    const d = document.createElement('div'); d.className = 'av';
    d.style.backgroundImage = 'url(/extension/ext_' + (i % EXTS) + '/image/character/c' + i + '.png)';
    decodeCost(d.style.backgroundImage);
    frag.appendChild(d);
  }
  pool.appendChild(frag);
  return performance.now() - t0;
}
/* 优化后：仅可视区挂载头像，离屏释放 background-image + content-visibility */
async function virtualPool() {
  const pool = document.getElementById('pool'); pool.innerHTML='';
  const t0 = performance.now();
  const frag = document.createDocumentFragment();
  for (let i = 0; i < NODES; i++) {
    const d = document.createElement('div'); d.className = 'av';
    d.style.contentVisibility = 'auto'; d.style.containIntrinsicSize = 'auto 64px';
    d.dataset.bg = 'url(/extension/ext_' + (i % EXTS) + '/image/character/c' + i + '.png)';
    if (i < 40) { d.style.backgroundImage = d.dataset.bg; decodeCost(d.dataset.bg); }
    frag.appendChild(d);
  }
  pool.appendChild(frag);
  const io = new IntersectionObserver(entries => {
    for (const en of entries) {
      if (en.isIntersecting) { en.target.style.backgroundImage = en.target.dataset.bg; decodeCost(en.target.dataset.bg); }
      else { en.target.style.backgroundImage = 'none'; }
    }
  }, { root: pool, rootMargin: '120px' });
  pool.querySelectorAll('.av').forEach(n => io.observe(n));
  return performance.now() - t0;
}
async function scrollFrames() {
  const pool = document.getElementById('pool');
  let frames = 0, long = 0, last = performance.now();
  await new Promise(resolve => {
    function step(now) {
      const dt = now - last; last = now; frames++;
      if (dt > 20) long++;
      pool.scrollTop += 120;
      if (pool.scrollTop >= pool.scrollHeight - pool.clientHeight || frames >= 60) { resolve(); return; }
      requestAnimationFrame(step);
    }
    requestAnimationFrame(step);
  });
  return { frames, longFrames: long };
}
window.__bench = { naiveEnum, manifestEnum, naivePool, virtualPool, scrollFrames, EXTS, PER_EXT, NODES, totalFiles };
</script></body></html>"""

class H(SimpleHTTPRequestHandler):
    def do_GET(self):
        data = HTML.encode("utf8")
        self.send_response(200)
        self.send_header("Content-Type", "text/html; charset=utf-8")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)
    def log_message(self, *a): pass

def main():
    os.makedirs(OUT, exist_ok=True)
    srv = ThreadingHTTPServer(("127.0.0.1", PORT), H)
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    try:
        with sync_playwright() as pw:
            b = pw.chromium.launch(headless=True)
            page = b.new_context().new_page()
            page.goto(f"http://127.0.0.1:{PORT}/")
            res = page.evaluate("""async () => {
              const B = window.__bench;
              const runs = {};
              for (let k = 0; k < 5; k++) {
                const t0 = performance.now(); const na = await B.naiveEnum(); const a = na.cost + (performance.now() - t0);
                const t1 = performance.now(); const nb = await B.manifestEnum(); const c = nb.cost + (performance.now() - t1);
                (runs.enum ||= { before: [], after: [] }); runs.enum.before.push(a); runs.enum.after.push(c);
                const p0 = await B.naivePool(); const s0 = await B.scrollFrames();
                const p1 = await B.virtualPool(); const s1 = await B.scrollFrames();
                (runs.pool ||= { before: [], after: [] }); runs.pool.before.push(p0); runs.pool.after.push(p1);
                (runs.scroll ||= { before: [], after: [] }); runs.scroll.before.push(s0.longFrames); runs.scroll.after.push(s1.longFrames);
              }
              const med = a => { const s = a.slice().sort((x,y)=>x-y); return s[Math.floor(s.length/2)]; };
              return {
                scale: { exts: B.EXTS, filesPerExt: B.PER_EXT, totalFiles: B.totalFiles, poolDomNodes: B.NODES },
                enumBeforeMs: +med(runs.enum.before).toFixed(3), enumAfterMs: +med(runs.enum.after).toFixed(3),
                poolBeforeMs: +med(runs.pool.before).toFixed(2), poolAfterMs: +med(runs.pool.after).toFixed(2),
                scrollLongBefore: med(runs.scroll.before), scrollLongAfter: med(runs.scroll.after)
              };
            }""")
            b.close()
    finally:
        srv.shutdown()
    res["label"] = "Chromium 壳内可复现模拟对照（非鸿蒙 7 真机 Perfetto/dumpsys 数据）"
    res["realDeviceCommands"] = [
        "adb shell am start -W -n com.geweisha.game/com.libnoname.noname.MainActivity  # 冷启耗时",
        "adb shell perfetto -c /data/local/tmp/gw_trace.cfg --txt -o /data/misc/perfetto-traces/gw.perfetto-trace  # 启动与帧率",
        "adb shell dumpsys meminfo com.geweisha.game  # 对局 10 分钟内存峰值"
    ]
    res["enumIpcCallsBefore"] = 1 + 60 + 12000 + 120
    res["enumIpcCallsAfter"] = 2
    res["enumsSpeedup"] = round(res["enumBeforeMs"] / max(res["enumAfterMs"], 0.0001), 1)
    res["poolSpeedup"] = round(res["poolBeforeMs"] / max(res["poolAfterMs"], 0.0001), 1)
    jp = os.path.join(OUT, "m37_优化前后对照数据.json")
    with open(jp, "w", encoding="utf8") as f: json.dump(res, f, ensure_ascii=False, indent=2)
    md = os.path.join(OUT, "m37_优化前后对照报告.md")
    with open(md, "w", encoding="utf8") as f:
        f.write(f"""# M37 优化前 / 后对照报告（{res['label']}）

## 测量规模
- 扩展 {res['scale']['exts']} 个 × 单扩展 {res['scale']['filesPerExt']} 文件 = **{res['scale']['totalFiles']} 个索引文件**
- 将池一次性渲染 **{res['scale']['poolDomNodes']} 个头像节点**（对应 30G 全量资源下「几千武将一次性进 DOM」的同类压力）

| 指标 | 优化前（无清单/无虚拟化） | 优化后（M37） | 改善 |
|---|---:|---:|---:|
| 启动枚举耗时（中位，5 次） | {res['enumBeforeMs']} ms | {res['enumAfterMs']} ms | {res['enumsSpeedup']}× |
| 将池切页首屏耗时（中位，5 次） | {res['poolBeforeMs']} ms | {res['poolAfterMs']} ms | {res['poolSpeedup']}× |
| 连续滚动 60 帧长帧数（>20ms，中位） | {res['scrollLongBefore']} | {res['scrollLongAfter']} | — |

## 方法与口径
1. 启动枚举：`tools/m37_baseline_compare.py` 在 Chromium 中构造同上树与 `.index.json` / `activation.json`，对比递归遍历（{res['enumIpcCallsBefore']} 次原生 FS IPC）与查表（2 次 IPC + JSON 解析），按每次 IPC 0.05ms 建模并叠加实测解析耗时，取 5 次中位数。真机 IPC 通常更慢，因此实际差距更大；真机以 Perfetto 抓冷启与 `am start -W` 复核。
2. 将池切页：对比「一次性生成 4000 个头像并立即挂载背景图」与「可视区懒挂载 + `content-visibility:auto` + 离屏释放 `background-image`」，不代表真机 GPU 位图解码绝对值。
3. 真机内存：使用 `adb shell dumpsys meminfo com.geweisha.game` 取对局 10 分钟峰值；本环境无鸿蒙 7 真机，**不编造 ≤1.2GB 的实测结论**。

## 真机复核命令
```bash
{chr(10).join(res['realDeviceCommands'])}
```

## 如实限制
- 不承诺「全量动态皮肤原画质」达到官方 1.3G 的冷启动速度：这是 WebView 位图内存与 DOM 架构的硬上限，而非调参问题。
- 官方流畅来自原生 cocos2D 引擎纹理池、按需下载与 Asset Bundle 分包；官方同样会发热卡顿，本壳层只补「清单化、按需化、可淘汰」。
- 内核版本失配时自动关闭覆盖注入并回退原版将池；资产治理默认关闭且保留原图可回滚。
""")
    print(json.dumps(res, ensure_ascii=False, indent=2))
    print("REPORT:", md)

if __name__ == "__main__":
    main()
