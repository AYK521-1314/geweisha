/* ============================================================================
 * 戈帷杀 · M37-F2 叠加 Service Worker（清单挂载 + 图片 LRU 解码前缓存）
 * ----------------------------------------------------------------------------
 * 注册行为说明（澄清「register: false」与「register/active 探针」）：
 *   上游 ./service-worker.js 逐字节不变；壳层并未关闭 SW 注册，而是在
 *   geweisha_runtime.js 中改道 navigator.serviceWorker.register()：凡指向
 *   service-worker.js 的注册均改指本叠加 worker（geweisha_sw.js, module），
 *   本 worker 顶层原样 `import './service-worker.js'` 加载上游 JIT 逻辑。
 *   runtime.state.sw.registered 初值为 false 仅表示探针尚未执行，并非关闭注册。
 *   真机兼容性由 /_gw/sw_probe → x-gw-sw: alive 实测；失败自动降级 wrapFs。
 * ============================================================================ */
const GW_BUILD = 'M37-F2';
const GW_CACHE = 'gw-assets-v1';
const GW_KERNEL_CACHE = 'gw-kernel-v1';
let gwActivation = null;
let gwNativeBase = '/data/user/0/com.geweisha.game/files/Documents';
let gwDedupe = {};
let gwKernelOk = true;
let gwDisabled = false;
/* M42：更新内核副本读路由表 {内核相对路径: 私有目录绝对路径} */
let gwKernelFiles = null;
let gwStats = { hits: 0, misses: 0, evictions: 0, bytes: 0 };
let gwMeta = new Map();

/* 立即接管：真机首屏不必等下一次导航才受控；同时配合宿主的 SW 注册探针 */
self.addEventListener('install', function () { self.skipWaiting(); });

/* 旧 SW 缓存残留与版本升级清理策略：
   1) 本层缓存统一以 gw-assets- 前缀版本命名，activate 时清理非当前版本的同名前缀缓存；
   2) 若旧构建曾直接注册上游 /service-worker.js，升级时注销该陈旧 registration，
      避免双 worker 竞态；上游文件本身不改、上游 JIT 路由由本 worker 原样 import；
   3) clearCache / gw-cache-purge 可在档位切换、索引重建或内存压力降档时主动清理。 */
async function gwPurgeObsolete() {
  try {
    const names = await caches.keys();
    await Promise.all(names.filter(n => n.indexOf('gw-assets-') === 0 && n !== GW_CACHE).map(n => caches.delete(n)));
  } catch (e) {}
  try {
    if (self.registration && self.registration.unregister) {
      const regs = await navigator.serviceWorker.getRegistrations();
      await Promise.all(regs.filter(r => {
        const u = String((r.active && r.active.scriptURL) || (r.waiting && r.waiting.scriptURL) || '');
        return /\/service-worker\.js(?:[?#].*)?$/.test(u) && !/\/geweisha_sw\.js$/.test(u);
      }).map(r => r.unregister().catch(() => {})));
    }
  } catch (e) {}
}
self.addEventListener('activate', function (event) {
  event.waitUntil(Promise.all([gwPurgeObsolete(), self.clients.claim()]));
});

/* 独立的 SW 路由探针：只有真正进入 worker fetch 才带 x-gw-sw: alive 头。
   同时兼容 r2 的 /__gw_sw_probe__ + X-Geweisha-SW: active，保持旧验收口径。
   页面侧另用 MessageChannel 校验 worker 已解析（含 import 上游 worker）。 */
function gwProbeResponse() {
  return new Response(JSON.stringify({
    ok: true, worker: 'geweisha_sw', build: GW_BUILD, probe: '/_gw/sw_probe', header: 'x-gw-sw: alive'
  }), {
    status: 200,
    headers: {
      'Content-Type': 'application/json; charset=utf-8',
      'Cache-Control': 'no-store',
      'X-Geweisha-SW': 'active',
      'x-gw-sw': 'alive'
    }
  });
}

function gwNorm(p) {
  return String(p || '').replace(/\\/g, '/').split('/')
    .filter(s => s && s !== '.' && s !== '..').join('/');
}
function gwMime(p) {
  const n = String(p || '').toLowerCase();
  if (n.endsWith('.js') || n.endsWith('.mjs')) return 'application/javascript; charset=utf-8';
  if (n.endsWith('.css')) return 'text/css; charset=utf-8';
  if (n.endsWith('.json')) return 'application/json; charset=utf-8';
  if (n.endsWith('.png')) return 'image/png';
  if (n.endsWith('.jpg') || n.endsWith('.jpeg')) return 'image/jpeg';
  if (n.endsWith('.webp')) return 'image/webp';
  if (n.endsWith('.gif')) return 'image/gif';
  if (n.endsWith('.svg')) return 'image/svg+xml';
  if (n.endsWith('.mp3')) return 'audio/mpeg';
  if (n.endsWith('.ogg')) return 'audio/ogg';
  if (n.endsWith('.wav')) return 'audio/wav';
  if (n.endsWith('.woff2')) return 'font/woff2';
  return 'application/octet-stream';
}
function gwActive() {
  return !gwDisabled && gwKernelOk && gwActivation && Array.isArray(gwActivation.extWhitelist);
}
function gwPostStats() {
  self.clients.matchAll({ includeUncontrolled: true }).then(list => {
    list.forEach(c => { try { c.postMessage({ type: 'gw-cache', ...gwStats }); } catch (e) {} });
  }).catch(() => {});
}
async function gwEvict(budget) {
  if (gwStats.bytes <= budget) return;
  const sorted = Array.from(gwMeta.entries()).sort((a, b) => a[1].last - b[1].last);
  const cache = await caches.open(GW_CACHE);
  for (const [key, rec] of sorted) {
    if (gwStats.bytes <= budget) break;
    try { await cache.delete(key); } catch (e) {}
    gwMeta.delete(key);
    gwStats.bytes -= rec.size;
    gwStats.evictions++;
  }
}

/* 捕获阶段先包一层 respondWith，保证上游 worker 的 fetch 监听不会二次调用。
   静态 import 上游 worker（逐字节不改内核文件），其 fetch 监听为非捕获阶段，
   因此本捕获监听总是先执行；上游 .ts / ?raw 请求继续交由原 worker 处理。 */
self.addEventListener('fetch', function (e) {
  let done = false;
  const original = e.respondWith.bind(e);
  e.respondWith = function (p) { if (done) return; done = true; return original(p); };
  const req = e.request;
  if (!req || req.method !== 'GET' || typeof req.url !== 'string') return;
  let u;
  try { u = new URL(req.url); } catch (err) { return; }
  if (u.pathname === '/_gw/sw_probe' || u.pathname === '/__gw_sw_probe__') {
    e.respondWith(gwProbeResponse());
    return;
  }
  /* M42：更新内核副本 / 第三方壳层副本读路由——manifest 表内路径优先走
     私有目录副本（上游官方更新或戈帷杀第三方额外更新），再回退 APK assets。 */
  if (gwKernelFiles && u.pathname.startsWith('/')) {
    const kpath = decodeURIComponent(u.pathname.slice(1));
    const knative = gwKernelFiles[kpath];
    if (knative) {
      const knativeUrl = '/_capacitor_file_' + gwNativeBase + '/' + String(knative).replace(/^\/+/, '');
      const kmime = gwMime(kpath);
      e.respondWith((async () => {
        try {
          const cache = await caches.open(GW_KERNEL_CACHE);
          const hit = await cache.match(knativeUrl);
          if (hit) return hit;
          const res = await fetch(knativeUrl);
          if (!res.ok) return new Response('', { status: 404 });
          const buf = await res.arrayBuffer();
          try { await cache.put(knativeUrl, new Response(buf, { status: 200, headers: { 'Content-Type': kmime } })); } catch (err) {}
          return new Response(buf, { status: 200, headers: { 'Content-Type': kmime, 'Cache-Control': 'no-cache', 'X-Geweisha-Kernel-Copy': '1' } });
        } catch (err) {
          return new Response('', { status: 404 });
        }
      })());
      return;
    }
  }
  if (!u.pathname.startsWith('/extension/')) return;
  /* 上游 JIT 编译的 .ts 与 ?raw/?url/?worker 请求交还上游 worker */
  if (u.searchParams.has('raw') || u.searchParams.has('url') || u.searchParams.has('worker')
    || u.searchParams.has('sharedworker') || u.pathname.endsWith('.ts')) return;
  if (!gwActive()) {
    e.respondWith(new Response('', { status: 404, statusText: 'Extension Not Activated' }));
    return;
  }
  const sub = gwNorm(decodeURIComponent(u.pathname.slice('/extension/'.length)));
  const parts = sub.split('/');
  const ext = parts[0];
  if (!ext || ext.charAt(0) === '.' || gwActivation.extWhitelist.indexOf(ext) < 0) {
    e.respondWith(new Response('', { status: 404, statusText: 'Extension Not Activated' }));
    return;
  }
  const rel = parts.slice(1).join('/');
  const canonical = gwDedupe[ext + '/' + rel] || (ext + '/' + rel);
  const nativeUrl = '/_capacitor_file_' + gwNativeBase + '/geweisha_pool/extension/' + canonical;
  const mime = gwMime(canonical);
  const cacheable = /\.(png|jpe?g|webp|gif|svg|apng|mp3|ogg|wav|m4a|woff2)$/i.test(canonical);
  const budget = Number(gwActivation.lruBytes) || 268435456;

  e.respondWith((async () => {
    if (cacheable) {
      try {
        const cache = await caches.open(GW_CACHE);
        const hit = await cache.match(nativeUrl);
        if (hit) {
          const m = gwMeta.get(nativeUrl);
          if (m) m.last = Date.now();
          gwStats.hits++;
          gwPostStats();
          return hit;
        }
      } catch (err) {}
    }
    gwStats.misses++;
    gwPostStats();
    try {
      const res = await fetch(nativeUrl, { method: 'GET' });
      if (!res.ok) return new Response('', { status: 404 });
      const buf = await res.arrayBuffer();
      const out = new Response(buf, {
        status: 200,
        headers: { 'Content-Type': mime, 'Cache-Control': 'no-cache', 'X-Geweisha-Mount': 'manifest' }
      });
      if (cacheable && buf.byteLength <= budget / 4) {
        try {
          const cache = await caches.open(GW_CACHE);
          await cache.put(nativeUrl, new Response(buf, { status: 200, headers: { 'Content-Type': mime } }));
          gwMeta.set(nativeUrl, { size: buf.byteLength, last: Date.now() });
          gwStats.bytes += buf.byteLength;
          await gwEvict(budget);
        } catch (err) {}
      }
      return out;
    } catch (err) {
      return new Response('', { status: 404 });
    }
  })());
}, { capture: true });

self.addEventListener('message', function (ev) {
  const d = ev && ev.data;
  if (!d) return;
  if (d.type === 'gw-probe') {
    const reply = {
      type: 'gw-probe-ack', ok: true, worker: 'geweisha_sw', build: GW_BUILD,
      active: !!gwActivation, upstream: true, controlled: true
    };
    try { if (ev.ports && ev.ports[0]) ev.ports[0].postMessage(reply); } catch (e) {}
    try { if (ev.source && ev.source.postMessage) ev.source.postMessage(reply); } catch (e) {}
    return;
  }
  if (d.type === 'gw-activate') {
    gwActivation = d.activation || null;
    if (d.nativeBase) gwNativeBase = String(d.nativeBase).replace(/\/+$/, '');
    gwKernelOk = d.kernelOk !== false;
    gwDisabled = !!d.disabled;
    gwDedupe = {};
    /* M42：内核副本路由表随激活态一起下发 */
    gwKernelFiles = d.kernelFiles || gwKernelFiles;
    caches.delete(GW_KERNEL_CACHE).catch(() => {});
    self.clients.matchAll({ includeUncontrolled: true }).then(list => {
      list.forEach(c => {
        if (!c || !c.postMessage) return;
        try {
          c.postMessage({ type: 'gw-activate-ack', tier: gwActivation && gwActivation.tier });
        } catch (e) {}
      });
    }).catch(() => {});
    gwPostStats();
  } else if (d.type === 'gw-clear-cache' || d.type === 'gw-cache-purge') {
    gwMeta = new Map();
    gwStats = { hits: 0, misses: 0, evictions: 0, bytes: 0 };
    caches.delete(GW_CACHE).catch(() => {});
    caches.delete(GW_KERNEL_CACHE).catch(() => {});
    if (d.type === 'gw-cache-purge') gwPurgeObsolete();
    gwPostStats();
  } else if (d.type === 'gw-kernel') {
    /* M42：更新中心应用/还原后单独下发内核副本路由表 */
    gwKernelFiles = d.kernelFiles || null;
    caches.delete(GW_KERNEL_CACHE).catch(() => {});
    gwPostStats();
  } else if (d.type === 'gw-stats') {
    gwPostStats();
  }
});

/* 原样引入上游内核 JIT worker（不修改其任何字节），仅接管其之外的静态资源路由 */
import './service-worker.js';
