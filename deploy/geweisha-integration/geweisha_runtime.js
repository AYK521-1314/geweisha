/* ============================================================================
 * 戈帷杀 · M37 壳层运行时（清单挂载 / 激活档位 / 将池虚拟化 / 版本闸门 / 补验收）
 * ----------------------------------------------------------------------------
 * 只新增壳层脚本，不修改 noname.js、内核规则引擎、对局界面或对局内任何样式。
 *   - 全量资源库位于应用私有 Documents/geweisha_pool/extension/<名>/；
 *   - 内核可见的 extension/ 通过 extension/.index.json + activation.json
 *     清单挂载暴露（读路由改向全量库），切换档位只改 activation.json，不搬文件；
 *   - 将池头像在 setBackgroundImage 钩子处改为可视区懒挂载 + 离屏释放 +
 *     已解码位图 LRU（返回时复用，不闪白、不重复解码）；
 *   - 预加载优先级：当前对局角色头像/卡牌 > 技能特效 > 背景音乐 > 其余，
 *     空闲时只按 .index.json 预热下一局可能用到的少量资源；
 *   - Service Worker 注册探针：https://localhost 下验证注册/控制/路由；
 *     失败自动降级为纯清单挂载（wrapFs），不影响进入游戏；
 *   - 启动时校验内核版本 v1.11.7，失配自动关闭覆盖注入并回退原版行为。
 * ============================================================================ */
(function () {
  'use strict';
  var KERNEL = '1.11.7';
  var POOL = 'geweisha_pool/extension';
  var ACT = 'extension/activation.json';
  var IDX = 'extension/.index.json';
  var INFO = 'extension/assetInfo.json';
  var INTERNAL = {
    'extension/.index.json': 1, 'extension/activation.json': 1,
    'extension/.import_checkpoint.json': 1, 'extension/.governance.log': 1,
    'extension/assetInfo.json': 1
  };
  var st = {
    activation: null, index: null, assetInfo: null, nativeBase: '',
    kernelOk: true, disabled: false, virtual: null, cache: { hits: 0, misses: 0, evictions: 0 },
    kernel: { manifest: null, shellManifest: null, files: {}, hookMismatch: null },
    bootStart: performance.now ? performance.now() : Date.now(),
    indexMs: 0, activateMs: 0, assetList: null, ready: null,
    sw: {
      mode: 'probing', protocol: location.protocol, secure: !!window.isSecureContext,
      /* registered 初值 false 仅代表探针未运行，不代表壳层关闭了 SW 注册；
         注册由下方 register 改道到叠加 worker，探针结果会覆盖这些字段 */
      registered: false, active: false, controlled: false, probeAck: false, routeOk: false,
      routeProbe: null, fallbackReason: '', checkedAt: 0, origin: location.origin || ''
    },
    preload: {
      queue: [], seen: {}, running: false, idleWarmed: 0, idleWarmLimit: null,
      stats: { p0: 0, p1: 0, p2: 0, p3: 0, failed: 0, lastPlanAt: 0 }
    },
    decoded: { map: new Map(), bytes: 0, pending: 0, maxPending: 0, decodes: 0, reuse: 0 },
    device: {
      coldStartMs: null, longTasks: 0, poolP95Ms: null, poolFrames: 0,
      poolVisible: false, benchSampling: false,
      memPressureEvents: 0, autoDowngrades: 0, lastAutoDowngrade: null
    }
  };
  window.__gwPerf = {
    kernel: KERNEL, kernelOk: true, overlayActive: true,
    bootStart: st.bootStart, indexMs: 0, activateMs: 0,
    cacheHits: 0, cacheMisses: 0, cacheEvictions: 0,
    tier: 'original', activeExts: 0, virtualizedNodes: 0,
    swMode: 'probing', swProtocol: location.protocol, swFallbackReason: '',
    preload: { p0: 0, p1: 0, p2: 0, p3: 0, idleWarmed: 0 },
    decodedImages: 0, decodedBytes: 0, decodeCount: 0, decodeReuse: 0,
    liveBackgrounds: 0, maxConcurrentDecodes: 0,
    coldStartMs: null, poolP95Ms: null, longTasks: 0
  };

  function norm(p) {
    return String(p || '').replace(/\\/g, '/').split('/')
      .filter(function (s) { return s && s !== '.' && s !== '..'; }).join('/');
  }
  function cap() {
    try { return window.Capacitor && window.Capacitor.Plugins; } catch (e) { return null; }
  }
  function runtimeOf() { return window.GeweishaRuntime || null; }
  function b64enc(u8) {
    var out = '', CH = 0x8000;
    for (var i = 0; i < u8.length; i += CH) {
      out += String.fromCharCode.apply(null, u8.subarray(i, Math.min(u8.length, i + CH)));
    }
    return btoa(out);
  }
  function b64dec(s) {
    var bin = atob(String(s).replace(/^data:[^,]*,/, '').replace(/\s+/g, ''));
    var u8 = new Uint8Array(bin.length);
    for (var i = 0; i < bin.length; i++) u8[i] = bin.charCodeAt(i);
    return u8;
  }
  function bytesOf(x) {
    if (x == null) return new Uint8Array(0);
    if (x instanceof Uint8Array) return x;
    if (x instanceof ArrayBuffer) return new Uint8Array(x);
    if (ArrayBuffer.isView(x)) return new Uint8Array(x.buffer, x.byteOffset, x.byteLength);
    return b64dec(x);
  }
  async function docRead(path) {
    var c = cap();
    if (!c || !c.Filesystem) return null;
    try {
      var r = await c.Filesystem.readFile({ path: norm(path), directory: 'DOCUMENTS' });
      return r && r.data != null ? r.data : null;
    } catch (e) { return null; }
  }
  async function docStat(path) {
    var c = cap();
    if (!c || !c.Filesystem) return null;
    try { return await c.Filesystem.stat({ path: norm(path), directory: 'DOCUMENTS' }); }
    catch (e) { return null; }
  }
  async function docReaddir(path) {
    var c = cap();
    if (!c || !c.Filesystem) return [];
    try {
      var r = await c.Filesystem.readdir({ path: norm(path), directory: 'DOCUMENTS' });
      return (r && (r.files || r.folders)) || [];
    } catch (e) { return []; }
  }
  function decodeText(x) {
    if (typeof x !== 'string') return new TextDecoder().decode(bytesOf(x));
    if (/^[A-Za-z0-9+/]+={0,2}$/.test(x) && x.length >= 4 && x.length % 4 === 0) {
      try { return new TextDecoder().decode(b64dec(x)); } catch (e) {}
    }
    return x;
  }
  async function loadJson(path) {
    var txt = await docRead(path);
    if (txt == null) return null;
    try { return JSON.parse(decodeText(txt)); } catch (e) { return null; }
  }
  function detectKernel() {
    /* M43 修复：detectKernel → GeweishaBridge.extPerfStatus()（async perfStatus）
       会同步启动 perfStatus → readActivation → rt().applyActivation → detectKernel
       的微任务递归链，重入时必须短路返回，否则饿死全部宏任务（页面卡死）。 */
    if (st._detecting) return st.kernelOk;
    st._detecting = true;
    try {
      var found = '';
      try {
        if (window.lib && window.lib.config && window.lib.config.version) found = String(window.lib.config.version);
        if (window.noname_package && window.noname_package.version) found = String(window.noname_package.version);
        if (window.GeweishaBridge && typeof window.GeweishaBridge.extPerfStatus === 'function') {
          var o = JSON.parse(window.GeweishaBridge.extPerfStatus());
          if (o && o.kernel) found = String(o.kernel);
        }
      } catch (e) {}
      var ok = !found || found.indexOf(KERNEL) >= 0;
      st.kernelOk = ok;
      window.__gwPerf.kernelOk = ok;
      window.__gwPerf.overlayActive = ok && !st.disabled;
      return ok;
    } finally { st._detecting = false; }
  }
  function activeNames() {
    if (!st.activation || !Array.isArray(st.activation.extWhitelist)) return [];
    return st.activation.extWhitelist;
  }
  function isActiveExt(nm) {
    return activeNames().indexOf(nm) >= 0;
  }
  function parseExt(p) {
    var m = /^extension\/([^\/]+)(?:\/(.*))?$/.exec(norm(p));
    if (!m) return null;
    return { name: m[1], rel: m[2] || '' };
  }
  function resolveCanonical(extName, rel) {
    var key = extName + '/' + rel;
    var table = st.assetInfo && st.assetInfo.dedupeTable;
    if (table && table[key]) {
      var target = parseExt(String(table[key]));
      if (target) return { name: target.name, rel: target.rel };
    }
    return { name: extName, rel: rel };
  }
  function realPoolPath(p) {
    var x = parseExt(p);
    if (!x) return null;
    var canon = resolveCanonical(x.name, x.rel);
    return POOL + '/' + canon.name + (canon.rel ? '/' + canon.rel : '');
  }
  /* 旧版（M36-M40）直接把扩展落在 extension/<名>/；迁移完成前先只读回退到旧路径，
     保证升级后首次启动也能进游戏，不要求用户重导 30G。 */
  async function resolveReadPath(p) {
    var rp = realPoolPath(p);
    if (rp && await docStat(rp)) return rp;
    var x = parseExt(p);
    if (x) {
      var legacy = 'extension/' + x.name + (x.rel ? '/' + x.rel : '');
      if (await docStat(legacy)) return legacy;
    }
    return rp;
  }
  function visible(p) {
    if (!st.kernelOk || st.disabled) return false;
    var x = parseExt(p);
    if (!x) return false;
    if (INTERNAL[p]) return false;
    if (!x.name || x.name.charAt(0) === '.' || x.name.indexOf('.bak_') === 0 || x.name.indexOf('.tmp_') === 0) return false;
    return isActiveExt(x.name);
  }

  /* ---------- 清单挂载：包裹 IosFileSystem，仅暴露激活项，读路由改向全量库 ---------- */
  function wrapFs(base) {
    var w = {
      BundledBaseUrl: '',
      statEntry: async function (o) {
        await st.ready;
        var p = norm(o && o.entryName);
        if (p.indexOf('extension/') === 0) {
          if (!visible(p)) return { type: 'none' };
          var s = await docStat(await resolveReadPath(p));
          return { type: s && s.type === 'directory' ? 'directory' : (s ? 'file' : 'none') };
        }
        /* M42：更新内核副本读路由 */
        if (st.kernel.files[p]) {
          var ks = await docStat(st.kernel.files[p]);
          if (ks) return { type: 'file' };
        }
        return base.statEntry(o);
      },
      exists: async function (p0) {
        await st.ready;
        var p = norm(p0);
        if (p.indexOf('extension/') === 0) return visible(p) && !!(await docStat(await resolveReadPath(p)));
        if (st.kernel.files[p] && (await docStat(st.kernel.files[p]))) return true;
        return base.exists(p0);
      },
      getFileList: async function (o) {
        await st.ready;
        var p = norm(o && o.dir);
        if (p === 'extension' || p === 'extension/') {
          return { folders: activeNames().slice(), files: [] };
        }
        if (p.indexOf('extension/') === 0) {
          var x = parseExt(p);
          if (!x || !isActiveExt(x.name)) return { folders: [], files: [] };
          var baseDir = p === 'extension/' + x.name ? POOL + '/' + x.name : realPoolPath(p);
          if (!(await docStat(baseDir))) baseDir = p === 'extension/' + x.name ? 'extension/' + x.name : 'extension/' + x.name + '/' + x.rel;
          var es = await docReaddir(baseDir);
          var folders = [], files = [];
          es.forEach(function (e) {
            if (!e || !e.name || e.name.charAt(0) === '.') return;
            if (e.type === 'directory') folders.push(e.name); else files.push(e.name);
          });
          return { folders: folders, files: files };
        }
        return base.getFileList(o);
      },
      readFile: async function (o) {
        await st.ready;
        var p = norm(o && o.fileName);
        if (p.indexOf('extension/') === 0) {
          if (!visible(p)) throw new Error('扩展未激活：' + p);
          var d = await docRead(await resolveReadPath(p));
          if (d == null) return base.readFile(o);
          /* Android 上游 attach 层要求 base64 字符串；IosFileSystem 路径可接收 ArrayBuffer */
          return { data: b64enc(bytesOf(d)) };
        }
        /* M42：更新内核副本读路由（私有副本 → APK assets 回退） */
        if (st.kernel.files[p]) {
          var kd = await docRead(st.kernel.files[p]);
          if (kd != null) return { data: b64enc(bytesOf(kd)) };
        }
        return base.readFile(o);
      },
      readFileAsText: async function (o) {
        await st.ready;
        var p = norm(o && o.fileName);
        if (p.indexOf('extension/') === 0) {
          if (!visible(p)) throw new Error('扩展未激活：' + p);
          var d = await docRead(await resolveReadPath(p));
          if (d == null) return base.readFileAsText(o);
          return { data: decodeText(d) };
        }
        if (st.kernel.files[p]) {
          var kt = await docRead(st.kernel.files[p]);
          if (kt != null) return { data: decodeText(kt) };
        }
        return base.readFileAsText(o);
      },
      writeFile: function (o) { return base.writeFile(o); },
      createDir: function (o) { return base.createDir(o); },
      removeFile: function (o) { return base.removeFile(o); },
      removeDir: function (o) { return base.removeDir(o); }
    };
    return w;
  }

  /* ---------- 已解码位图 LRU：离屏释放后返回时优先复用，减少重复解码/闪白 ---------- */
  function lruBudget() {
    var b = st.activation && Number(st.activation.lruBytes);
    if (!isFinite(b) || b <= 0) b = 268435456;
    return Math.max(64 * 1024 * 1024, b);
  }
  function stripUrl(v) {
    var s = String(v || '').trim();
    var m = /url\(["']?([^"')]+)["']?\)/.exec(s);
    if (m) s = m[1];
    if (/^(data:|blob:|https?:|file:)/i.test(s)) return s;
    var base = '';
    try { base = String((window.lib && window.lib.assetURL) || ''); } catch (e) {}
    if (base && s.indexOf(base) !== 0 && !/^[./]/.test(s) && !/^\//.test(s)) s = base + s;
    return s;
  }
  function urlsOf(img) {
    var out = [];
    if (Array.isArray(img)) {
      img.forEach(function (v) { out.push(stripUrl(v)); });
    } else if (typeof img === 'string') {
      var re = /url\(["']?([^"')]+)["']?\)/g, m;
      if (re.test(img)) { re.lastIndex = 0; while ((m = re.exec(img))) out.push(stripUrl(m[1])); }
      else out.push(stripUrl(img));
    }
    return out.filter(function (u) { return u && !/^data:/i.test(u); });
  }
  function evictDecoded() {
    var budget = lruBudget();
    var arr = Array.from(st.decoded.map.entries()).sort(function (a, b) { return a[1].last - b[1].last; });
    while (st.decoded.bytes > budget && arr.length) {
      var it = arr.shift();
      st.decoded.map.delete(it[0]);
      st.decoded.bytes -= it[1].bytes || 0;
    }
    syncDecodedPerf();
  }
  function syncDecodedPerf() {
    window.__gwPerf.decodedImages = st.decoded.map.size;
    window.__gwPerf.decodedBytes = st.decoded.bytes;
    window.__gwPerf.decodeCount = st.decoded.decodes;
    window.__gwPerf.decodeReuse = st.decoded.reuse;
    window.__gwPerf.maxConcurrentDecodes = st.decoded.maxPending;
  }
  function warmDecoded(url) {
    if (!url || /^data:/i.test(url)) return null;
    var cur = st.decoded.map.get(url);
    if (cur) {
      cur.last = Date.now();
      st.decoded.reuse++;
      syncDecodedPerf();
      return cur;
    }
    if (typeof Image === 'undefined') return null;
    var im = new Image();
    im.decoding = 'async';
    st.decoded.pending++;
    if (st.decoded.pending > st.decoded.maxPending) st.decoded.maxPending = st.decoded.pending;
    var done = function (ok) {
      if (!ok) { st.decoded.pending = Math.max(0, st.decoded.pending - 1); syncDecodedPerf(); return; }
      var w = im.naturalWidth || 1, h = im.naturalHeight || 1;
      var bytes = w * h * 4;
      var old = st.decoded.map.get(url);
      if (old) st.decoded.bytes -= old.bytes || 0;
      else st.decoded.decodes++;
      st.decoded.map.set(url, { img: im, bytes: bytes, last: Date.now() });
      st.decoded.bytes += bytes;
      st.decoded.pending = Math.max(0, st.decoded.pending - 1);
      evictDecoded();
    };
    im.onerror = function () { done(false); };
    im.src = url;
    if (im.decode) {
      im.decode().then(function () { done(true); }, function () { done(false); });
    } else {
      im.onload = function () { done(true); };
    }
    syncDecodedPerf();
    return null;
  }

  /* ---------- 将池虚拟化：在 setBackgroundImage 原型处拦截，仅可视区挂载 ---------- */
  var origSetBgImage = null;
  function poolDeferActive() {
    return !!(st.kernelOk && !st.disabled && st.activation && st.activation.virtualize);
  }
  function isPoolNode(el) {
    try {
      if (!el || !el.classList) return false;
      if (!el.classList.contains('button') || !el.classList.contains('character')) return false;
      if (el.closest && el.closest('#arena')) return false;
      return true;
    } catch (e) { return false; }
  }
  function applyPoolImage(el, rec) {
    if (!rec || !rec.img) return;
    if (rec.loaded) return;
    rec.loaded = true;
    rec.pending = false;
    st.virtual.live++;
    window.__gwPerf.liveBackgrounds = st.virtual.live;
    if (origSetBgImage) origSetBgImage.call(el, rec.img);
    var urls = urlsOf(rec.img);
    if (urls.length) warmDecoded(urls[0]);
    el.setAttribute('data-gw-loaded', '1');
  }
  function releasePoolImage(el, rec) {
    if (!rec || !rec.loaded) return;
    rec.loaded = false;
    st.virtual.live = Math.max(0, st.virtual.live - 1);
    window.__gwPerf.liveBackgrounds = st.virtual.live;
    el.style.backgroundImage = 'none';
    el.removeAttribute('data-gw-loaded');
  }
  function makeWrappedSetBg() {
    return function wrappedSetBackgroundImage(img) {
      var el = this;
      if (poolDeferActive() && isPoolNode(el)) {
        var v = st.virtual;
        if (v) {
          var rec = v.pending.get(el) || { img: img, loaded: false, visible: false };
          rec.img = img;
          v.pending.set(el, rec);
          if (!v.observed.has(el)) {
            v.observed.add(el);
            v.count++;
            window.__gwPerf.virtualizedNodes = v.count;
            try { v.io.observe(el); } catch (e) {}
          }
          if (rec.visible) applyPoolImage(el, rec);
          else el.style.backgroundImage = 'none';
          return el;
        }
      }
      return origSetBgImage ? origSetBgImage.call(el, img) : el;
    };
  }
  function installProtoHooks() {
    if (st.protoHooked || typeof HTMLDivElement === 'undefined') return;
    st.protoHooked = true;
    try {
      var wrapped = makeWrappedSetBg();
      var existing = Object.getOwnPropertyDescriptor(HTMLDivElement.prototype, 'setBackgroundImage');
      if (existing && typeof existing.value === 'function') {
        origSetBgImage = existing.value;
        Object.defineProperty(HTMLDivElement.prototype, 'setBackgroundImage', {
          configurable: true, enumerable: false, writable: true, value: wrapped
        });
        return;
      }
      /* 内核 polyfill.js 用 Reflect.defineProperty(...,{value:fn}) 定义原型方法；
         这里放置 setter 拦截定义时刻，包一层后仍以 value 写回，内核文件零改动。 */
      Object.defineProperty(HTMLDivElement.prototype, 'setBackgroundImage', {
        configurable: true,
        get: function () { return origSetBgImage ? wrapped : undefined; },
        set: function (fn) {
          if (typeof fn !== 'function') return;
          origSetBgImage = fn;
          Object.defineProperty(HTMLDivElement.prototype, 'setBackgroundImage', {
            configurable: true, enumerable: false, writable: true, value: wrapped
          });
        }
      });
    } catch (e) { st.protoHooked = false; }
  }
  function installVirtual() {
    if (st.virtual) return st.virtual;
    if (!poolDeferActive()) return null;
    var v = {
      pending: new WeakMap(), observed: new WeakSet(), count: 0, live: 0, io: null
    };
    v.io = new IntersectionObserver(function (entries) {
      entries.forEach(function (en) {
        var el = en.target, rec = v.pending.get(el);
        if (!rec) return;
        rec.visible = !!en.isIntersecting;
        if (rec.visible) applyPoolImage(el, rec);
        else releasePoolImage(el, rec);
      });
    }, { root: null, rootMargin: '140px 0px', threshold: 0.01 });
    st.virtual = v;
    window.__gwPerf.virtualizedNodes = 0;
    window.__gwPerf.liveBackgrounds = 0;
    return v;
  }
  function syncVirtual() {
    if (poolDeferActive()) installVirtual();
    else if (st.virtual) {
      try { st.virtual.io.disconnect(); } catch (e) {}
      st.virtual = null;
      window.__gwPerf.virtualizedNodes = 0;
      window.__gwPerf.liveBackgrounds = 0;
    }
  }

  /* ---------- 预加载优先级：当前对局头像/卡牌 > 技能特效 > 背景音乐 > 其余 ---------- */
  var PRIORITY = { match: 0, effect: 1, bgm: 2, rest: 3 };
  function getGame() {
    try { if (window.game) return window.game; } catch (e) {}
    try { if (window.parent && window.parent.game) return window.parent.game; } catch (e) {}
    return null;
  }
  function getLib() {
    try { if (window.lib) return window.lib; } catch (e) {}
    try { if (window.parent && window.parent.lib) return window.parent.lib; } catch (e) {}
    return null;
  }
  function isInMatch() {
    try {
      if (document.querySelector('#arena .player')) return true;
      if (document.querySelector('#arena.selecting, #arena.playing')) return true;
    } catch (e) {}
    var g = getGame();
    try { if (g && g.players && g.players.length && !document.querySelector('.main.menu')) return true; } catch (e) {}
    return false;
  }
  function flattenIndexAssets() {
    if (st.assetList) return st.assetList;
    var out = [], idx = st.index;
    if (!idx || !idx.extensions) { st.assetList = out; return out; }
    var white = activeNames();
    Object.keys(idx.extensions).forEach(function (nm) {
      if (white.length && white.indexOf(nm) < 0) return;
      var e = idx.extensions[nm] || {}, entries = e.entries || {};
      Object.keys(entries).forEach(function (rel) {
        out.push({ ext: nm, rel: rel, url: '/extension/' + nm + '/' + rel, type: (entries[rel] && entries[rel].type) || '' });
      });
    });
    st.assetList = out;
    return out;
  }
  function engineCharUrls(name) {
    var out = [], lib = getLib();
    if (!name || !lib) return out;
    try {
      var info = lib.character && lib.character[name];
      if (info) {
        if (info.img) out.push(info.img);
        if (Array.isArray(info.trashBin)) {
          info.trashBin.forEach(function (v) {
            if (typeof v === 'string' && v.indexOf('ext:') === 0) out.push('extension/' + v.slice(4));
            else if (typeof v === 'string' && v.indexOf('img:') === 0) out.push(v.slice(4));
          });
        }
      }
      var skin = lib.config && lib.config.skin && lib.config.skin[name];
      if (skin && skin[1]) out.push(skin[1]);
    } catch (e) {}
    return out.filter(Boolean).map(function (u) { return /^https?:|^blob:|^data:/.test(u) ? u : ('/' + String(u).replace(/^\.?\//, '')); });
  }
  function domBgUrls(selector, limit) {
    var out = [];
    try {
      var nodes = document.querySelectorAll(selector);
      for (var i = 0; i < nodes.length && out.length < limit; i++) {
        var bg = nodes[i].style && nodes[i].style.backgroundImage;
        if (!bg || bg === 'none') continue;
        urlsOf(bg).forEach(function (u) {
          if (u && !/^data:/i.test(u)) out.push(u.charAt(0) === '/' || /^https?:/.test(u) ? u : '/' + u.replace(/^\.?\//, ''));
        });
      }
    } catch (e) {}
    return out;
  }
  function idleWarmLimit() {
    var v = null;
    if (st.activation && st.activation.idleWarmLimit != null) v = Number(st.activation.idleWarmLimit);
    if (st.preload && st.preload.idleWarmLimit != null) v = Number(st.preload.idleWarmLimit);
    if (v == null || !isFinite(v) || v < 0) v = 24;
    return Math.max(0, Math.min(200, Math.round(v)));
  }
  function collectPreloadPlan() {
    var plan = { match: [], effect: [], bgm: [], rest: [], inMatch: isInMatch(), idleWarmLimit: idleWarmLimit() };
    function push(arr, u) { if (u && arr.indexOf(u) < 0) arr.push(u); }
    if (plan.inMatch) {
      /* P0：当前对局角色头像与手牌/装备区卡牌（只读 DOM 内联样式 + 引擎皮肤配置，不扫盘） */
      domBgUrls('#arena .player .avatar, #arena .player .avatar2, #arena .player .name2', 24).forEach(function (u) { push(plan.match, u); });
      domBgUrls('#arena .player .hand .card, #arena .player .equips .card, #hand .card', 40).forEach(function (u) { push(plan.match, u); });
      var g = getGame();
      try {
        (g && g.players || []).forEach(function (p) {
          [p && p.name, p && p.name1, p && p.name2].forEach(function (nm) {
            engineCharUrls(nm).forEach(function (u) { push(plan.match, u); });
          });
          if (p && p.skin && p.skin.name) engineCharUrls(p.skin.name).forEach(function (u) { push(plan.match, u); });
        });
      } catch (e) {}
      /* P1：技能特效类资源（索引查表，不递归目录） */
      var assets = flattenIndexAssets();
      assets.forEach(function (a) {
        if (plan.effect.length >= 16) return;
        if (/(skill|effect|vfx|animation|spell|特效)/i.test(a.rel) && /\.(png|jpe?g|webp|gif|apng|json|png|mp3|ogg|wav)$/i.test(a.rel)) push(plan.effect, a.url);
      });
      /* P2：背景音乐（audio 标签 + 索引内音频） */
      try {
        document.querySelectorAll('audio').forEach(function (a) {
          if (a.currentSrc || a.src) push(plan.bgm, a.currentSrc || a.src);
        });
      } catch (e) {}
      assets.forEach(function (a) {
        if (plan.bgm.length >= 4) return;
        if (/(bgm|music|audio\/)/i.test(a.rel) && /\.(mp3|ogg|wav|m4a|aac)$/i.test(a.rel)) push(plan.bgm, a.url);
      });
    } else {
      /* 空闲：预热下一局可能用到的少量资源（只读 .index.json，上限可由 activation.idleWarmLimit 配置，默认 24） */
      var idleCap = idleWarmLimit();
      var lib = getLib();
      var recent = [];
      try {
        if (lib && lib.config) {
          recent = [].concat(lib.config.recentCharacter || []).concat(lib.config.favouriteCharacter || []);
        }
      } catch (e) {}
      var assets = flattenIndexAssets();
      var want = {};
      recent.slice(0, 12).forEach(function (nm) { if (typeof nm === 'string') want[nm.toLowerCase()] = 1; });
      var keys = Object.keys(want);
      (keys.length ? assets.filter(function (a) {
        var s = (a.ext + '/' + a.rel).toLowerCase();
        return keys.some(function (k) { return s.indexOf(k) >= 0; }) && /\.(png|jpe?g|webp|gif|apng)$/i.test(a.rel);
      }) : []).forEach(function (a) {
        if (plan.rest.length < idleCap) push(plan.rest, a.url);
      });
      if (plan.rest.length < idleCap) {
        assets.forEach(function (a) {
          if (plan.rest.length >= idleCap) return;
          if (/\.(png|jpe?g|webp|gif|apng)$/i.test(a.rel)) push(plan.rest, a.url);
        });
      }
    }
    return plan;
  }
  function enqueuePlan(plan) {
    var p = st.preload, added = 0;
    function add(list, prio) {
      list.forEach(function (url) {
        if (!url || p.seen[url]) return;
        p.seen[url] = prio;
        p.queue.push({ url: url, prio: prio, at: Date.now() });
        added++;
      });
    }
    add(plan.match, PRIORITY.match);
    add(plan.effect, PRIORITY.effect);
    add(plan.bgm, PRIORITY.bgm);
    add(plan.rest, PRIORITY.rest);
    p.queue.sort(function (a, b) { return a.prio - b.prio || a.at - b.at; });
    p.stats.lastPlanAt = Date.now();
    if (added) schedulePreloadDrain();
    return added;
  }
  var preloadTimer = null;
  function preloadUsable() {
    return st.sw && (st.sw.mode === 'sw-active' || st.sw.mode === 'sw-pending');
  }
  function runPreloadStep() {
    var p = st.preload;
    if (p.running || !p.queue.length) return false;
    if (!st.kernelOk || st.disabled) { p.queue.length = 0; return false; }
    /* SW 未注册成功（已降级为纯清单挂载）时不预热 /extension/，避免无效 404；挂载读写本身不受影响 */
    if (!preloadUsable()) return false;
    var job = p.queue.shift();
    p.running = true;
    var idle = job.prio >= PRIORITY.bgm;
    var failJob = function () {
      p.stats.failed++;
      delete p.seen[job.url]; /* 允许后续重试失败项（如 SW 刚接管时短暂 404） */
    };
    var go = function () {
      fetch(job.url, { credentials: 'same-origin', cache: 'force-cache' }).then(function (res) {
        if (!res || !res.ok) { failJob(); return; }
        if (res.body && res.body.cancel) { try { res.body.cancel(); } catch (e) {} }
        if (job.prio === PRIORITY.match) p.stats.p0++;
        else if (job.prio === PRIORITY.effect) p.stats.p1++;
        else if (job.prio === PRIORITY.bgm) p.stats.p2++;
        else { p.stats.p3++; p.idleWarmed++; }
      }).catch(function () { failJob(); }).then(function () {
        p.running = false;
        window.__gwPerf.preload = { p0: p.stats.p0, p1: p.stats.p1, p2: p.stats.p2, p3: p.stats.p3, idleWarmed: p.idleWarmed };
        if (p.queue.length) schedulePreloadDrain();
      });
    };
    if (idle && window.requestIdleCallback) window.requestIdleCallback(go, { timeout: 900 });
    else go();
    return true;
  }
  var preloadScheduled = false;
  function schedulePreloadDrain() {
    if (preloadScheduled || !preloadUsable()) return;
    preloadScheduled = true;
    var tick = function () {
      preloadScheduled = false;
      if (runPreloadStep()) {
        /* 一帧最多 1 个，避免抢占对局主线程 */
        setTimeout(function () { if (st.preload.queue.length) schedulePreloadDrain(); }, 16);
      }
    };
    if (window.requestIdleCallback) window.requestIdleCallback(tick, { timeout: 400 });
    else setTimeout(tick, 16);
  }
  function refreshPreload() {
    if (!st.kernelOk || st.disabled || !preloadUsable()) return;
    var plan = collectPreloadPlan();
    enqueuePlan(plan);
  }
  function startPreloadLoop() {
    if (preloadTimer) return;
    /* 对局中立即补当前对局 P0/P1/P2；空闲预热延迟 2.5s 启动，避免与冷启/首屏抢资源 */
    if (isInMatch()) refreshPreload();
    else setTimeout(function () { if (!isInMatch()) refreshPreload(); }, 2500);
    preloadTimer = setInterval(function () {
      /* 轻量轮询：只在进入对局后才补当前对局 P0/P1/P2，避免对局中做全量扫描 */
      if (isInMatch()) refreshPreload();
    }, 2500);
  }

  /* ---------- 真机埋点：冷启到主菜单 / 将池滚动 60 帧 P95 / Long Task ---------- */
  function watchColdStart() {
    if (st.device.coldWatch) return;
    st.device.coldWatch = true;
    var start = st.bootStart;
    var check = function () {
      try {
        var menu = document.querySelector('.main.menu');
        if (menu && menu.offsetWidth > 0 && window.lib && window.lib.config) {
          st.device.coldStartMs = Math.round((performance.now ? performance.now() : 0));
          window.__gwPerf.coldStartMs = st.device.coldStartMs;
          try { console.info('[GWPERF] coldStartMs=' + st.device.coldStartMs); } catch (e) {}
          clearInterval(iv);
          return true;
        }
      } catch (e) {}
      if ((performance.now ? performance.now() : 0) - start > 60000) clearInterval(iv);
      return false;
    };
    var iv = setInterval(check, 50);
    check();
  }
  function noteFrameStats(dt) {
    var d = st.device;
    d.frames = d.frames || [];
    d.frames.push(dt);
    if (d.frames.length > 240) d.frames.shift();
    var last = d.frames.slice(-60);
    if (last.length >= 60) {
      var sorted = last.slice().sort(function (a, b) { return a - b; });
      d.poolFrames = last.length;
      d.poolP95Ms = Math.round(sorted[Math.floor(sorted.length * 0.95) - 1] * 10) / 10;
      window.__gwPerf.poolP95Ms = d.poolP95Ms;
    }
  }
  function startPoolSampler() {
    var d = st.device;
    if (d.sampling) return;
    d.sampling = true;
    var last = performance.now();
    var loop = function (ts) {
      if (!st.virtual || !d.poolVisible) { d.sampling = false; return; }
      var dt = ts - last; last = ts;
      if (dt > 0 && dt < 500) noteFrameStats(dt);
      d.raf = requestAnimationFrame(loop);
    };
    d.raf = requestAnimationFrame(loop);
  }
  function pollPoolVisible() {
    var vis = false;
    try { vis = !!document.querySelector('.dialog .button.character, .dialog .buttons .button.character'); } catch (e) {}
    st.device.poolVisible = vis;
    if (vis) startPoolSampler();
  }
  /* ---------- 真机不达标自动降级：内存压力 → 自动降档 + 收紧 LRU + 用户提示 ---------- */
  var TIER_ORDER = ['original', 'balanced', 'smooth'];
  var TIER_LRU = { original: 512 * 1024 * 1024, balanced: 256 * 1024 * 1024, smooth: 128 * 1024 * 1024 };
  function autoDowngrade(reason) {
    var act = st.activation || {};
    if (act.autoDowngrade === false) return null;
    var from = act.tier || 'original';
    var i = Math.max(0, TIER_ORDER.indexOf(from));
    if (i >= TIER_ORDER.length - 1) {
      /* 已是最低档：仅收紧 LRU 与停空闲预热 */
      act.lruBytes = Math.min(Number(act.lruBytes) || TIER_LRU.smooth, 96 * 1024 * 1024);
      act.idleWarmLimit = Math.min(idleWarmLimit(), 4);
      st.device.autoDowngrades++;
      st.device.lastAutoDowngrade = { from: from, to: 'smooth', reason: reason, lruBytes: act.lruBytes, at: Date.now() };
      try { clearCache(); } catch (e) {}
      try { console.warn('[GWPERF] autoDowngrade=' + JSON.stringify(st.device.lastAutoDowngrade)); } catch (e) {}
      try { window.dispatchEvent(new CustomEvent('gw-perf-warning', { detail: st.device.lastAutoDowngrade })); } catch (e) {}
      return st.device.lastAutoDowngrade;
    }
    var to = TIER_ORDER[i + 1];
    act.tier = to;
    act.lruBytes = Math.min(TIER_LRU[to] || (Number(act.lruBytes) || TIER_LRU[to]), 96 * 1024 * 1024);
    act.idleWarmLimit = Math.min(idleWarmLimit(), to === 'smooth' ? 8 : 16);
    act.autoDowngraded = true;
    act.autoDowngradeAt = Date.now();
    st.activation = act;
    st.preload.queue.length = 0;
    st.preload.seen = {};
    st.device.autoDowngrades++;
    st.device.lastAutoDowngrade = { from: from, to: to, reason: reason, lruBytes: act.lruBytes, at: Date.now() };
    window.__gwPerf.tier = to;
    window.__gwPerf.autoDowngraded = true;
    try { clearCache(); } catch (e) {}
    try { syncSW(); syncVirtual(); } catch (e) {}
    try { console.warn('[GWPERF] autoDowngrade=' + JSON.stringify(st.device.lastAutoDowngrade)); } catch (e) {}
    try { window.dispatchEvent(new CustomEvent('gw-perf-warning', { detail: st.device.lastAutoDowngrade })); } catch (e) {}
    return st.device.lastAutoDowngrade;
  }
  function watchMemoryPressure() {
    var check = function () {
      var pm = (typeof performance !== 'undefined' && performance.memory) || null;
      var ratio = pm && pm.jsHeapSizeLimit ? (pm.usedJSHeapSize || 0) / pm.jsHeapSizeLimit : 0;
      if (ratio > 0.85 || (st.device.longTasks > 20 && st.device.poolP95Ms != null && st.device.poolP95Ms > 16.7)) {
        st.device.memPressureEvents++;
        autoDowngrade(ratio > 0.85 ? ('jsHeapRatio=' + ratio.toFixed(2)) : 'poolP95=' + st.device.poolP95Ms);
      }
    };
    try { window.addEventListener('memorywarning', function () { st.device.memPressureEvents++; autoDowngrade('memorywarning'); }); } catch (e) {}
    setInterval(check, 5000);
  }
  function setPerfConfig(cfg) {
    var o = cfg || {};
    if (o.idleWarmLimit != null) st.preload.idleWarmLimit = Math.max(0, Math.min(200, Math.round(Number(o.idleWarmLimit))));
    if (o.lruBytes != null) {
      var v = Number(o.lruBytes);
      if (o.lruMB != null) v = Number(o.lruMB) * 1024 * 1024;
      if (isFinite(v) && v > 0 && st.activation) st.activation.lruBytes = Math.max(64 * 1024 * 1024, Math.min(1024 * 1024 * 1024, Math.round(v)));
    }
    if (o.autoDowngrade != null && st.activation) st.activation.autoDowngrade = !!o.autoDowngrade;
    st.preload.queue.length = 0;
    st.preload.seen = {};
    syncSW();
    return { idleWarmLimit: idleWarmLimit(), lruBytes: (st.activation && st.activation.lruBytes) || lruBudget() };
  }
  function installPerfObservers() {
    watchMemoryPressure();
    try {
      if (typeof PerformanceObserver !== 'undefined') {
        var po = new PerformanceObserver(function (list) {
          if (!st.device.poolVisible) return;
          st.device.longTasks += list.getEntries().length;
          window.__gwPerf.longTasks = st.device.longTasks;
        });
        po.observe({ entryTypes: ['longtask'] });
      }
    } catch (e) {}
    setInterval(pollPoolVisible, 400);
    watchColdStart();
    /* 真机外部捕获：adb logcat -s chromium 可读到 5s 一次的埋点快照（不伪造数据） */
    setInterval(function () {
      try {
        console.info('[GWPERF] snapshot=' + JSON.stringify({
          coldStartMs: st.device.coldStartMs, poolP95Ms: st.device.poolP95Ms,
          poolFrames: st.device.poolFrames, longTasks: st.device.longTasks,
          decodedImages: st.decoded.map.size, decodedBytes: st.decoded.bytes,
          decodeCount: st.decoded.decodes, decodeReuse: st.decoded.reuse,
          maxConcurrentDecodes: st.decoded.maxPending,
          virtualizedNodes: st.virtual ? st.virtual.count : 0,
          liveBackgrounds: st.virtual ? st.virtual.live : 0,
          swMode: st.sw.mode, swFallbackReason: st.sw.fallbackReason,
          routeProbe: st.sw.routeProbe, overlayActive: window.__gwPerf.overlayActive,
          tier: st.activation ? st.activation.tier : 'original',
          autoDowngrades: st.device.autoDowngrades,
          lastAutoDowngrade: st.device.lastAutoDowngrade,
          idleWarmLimit: idleWarmLimit(),
          activeExts: activeNames().length, preload: window.__gwPerf.preload
        }));
      } catch (e) {}
    }, 5000);
  }
  function deviceMetrics() {
    return {
      coldStartMs: st.device.coldStartMs,
      poolP95Ms: st.device.poolP95Ms,
      poolFrames: st.device.poolFrames || 0,
      longTasks: st.device.longTasks,
      maxConcurrentDecodes: st.decoded.maxPending,
      liveBackgrounds: st.virtual ? st.virtual.live : 0,
      decodedImages: st.decoded.map.size,
      decodedBytes: st.decoded.bytes,
      decodeCount: st.decoded.decodes,
      decodeReuse: st.decoded.reuse,
      virtualizedNodes: st.virtual ? st.virtual.count : 0,
      idleWarmLimit: idleWarmLimit(),
      memPressureEvents: st.device.memPressureEvents,
      autoDowngrades: st.device.autoDowngrades,
      lastAutoDowngrade: st.device.lastAutoDowngrade,
      protocol: location.protocol,
      secure: !!window.isSecureContext,
      userAgent: navigator.userAgent || ''
    };
  }

  /* ---------- Service Worker 注册探针 + 失败自动降级（保留纯清单挂载） ---------- */
  function swFallback(reason) {
    st.sw.mode = 'fallback';
    st.sw.fallbackReason = reason || 'unknown';
    st.sw.checkedAt = Date.now();
    window.__gwPerf.swMode = 'fallback';
    window.__gwPerf.swFallbackReason = st.sw.fallbackReason;
    try { console.warn('[GWPERF] swFallback=' + st.sw.fallbackReason); } catch (e) {}
    /* 降级仍保留 activation.json 清单挂载：wrapFs 不经 SW，读写照常可见 */
    return st.sw;
  }
  function withTimeout(promise, ms, label) {
    return new Promise(function (resolve, reject) {
      var to = setTimeout(function () { reject(new Error(label || 'timeout')); }, ms);
      Promise.resolve(promise).then(function (v) { clearTimeout(to); resolve(v); }, function (e) { clearTimeout(to); reject(e); });
    });
  }
  function waitActive(reg, ms) {
    return new Promise(function (resolve) {
      var t0 = Date.now();
      var check = function () {
        if (reg.active) return resolve(reg.active);
        if (Date.now() - t0 > ms) return resolve(null);
        setTimeout(check, 80);
      };
      check();
    });
  }
  function probeMessage(sw) {
    return new Promise(function (resolve) {
      try {
        var ch = new MessageChannel();
        var done = false;
        var fin = function (v) { if (done) return; done = true; resolve(v); };
        ch.port1.onmessage = function (ev) { fin(ev && ev.data); };
        setTimeout(function () { fin(null); }, 1800);
        sw.postMessage({ type: 'gw-probe' }, [ch.port2]);
      } catch (e) { resolve(null); }
    });
  }
  async function routeProbe() {
    var routes = [
      { path: '/_gw/sw_probe', header: 'x-gw-sw', expect: 'alive', legacy: false },
      { path: '/__gw_sw_probe__', header: 'X-Geweisha-SW', expect: 'active', legacy: true }
    ];
    for (var i = 0; i < routes.length; i++) {
      var r = routes[i], ok = false;
      try {
        var res = await fetch(r.path, { cache: 'no-store' });
        if (res && res.ok && res.headers.get(r.header) === r.expect) ok = true;
      } catch (e) { ok = false; }
      st.sw.routeProbe = { path: r.path, header: r.header, expect: r.expect, ok: ok, legacy: r.legacy };
      try {
        console.info('[GWPERF] swRouteProbe=' + JSON.stringify(st.sw.routeProbe));
      } catch (e) {}
      if (ok) return true;
    }
    return false;
  }
  async function probeSW() {
    var sw = st.sw;
    sw.protocol = location.protocol;
    sw.secure = !!window.isSecureContext;
    sw.origin = location.origin || '';
    sw.checkedAt = Date.now();
    if (!navigator.serviceWorker || !navigator.serviceWorker.register) return swFallback('no-serviceWorker-api');
    if (location.protocol === 'file:') return swFallback('file-origin');
    if (!window.isSecureContext) return swFallback('insecure-origin');
    try {
      var reg = await withTimeout(
        navigator.serviceWorker.register('./geweisha_sw.js', { type: 'module', scope: './', updateViaCache: 'none' }),
        5000, 'register-timeout');
      sw.registered = !!reg;
      var active = await waitActive(reg, 4500);
      sw.active = !!active;
      if (!active) return swFallback('no-active-worker');
      var ack = await probeMessage(active);
      sw.probeAck = !!(ack && ack.ok);
      if (!sw.probeAck) return swFallback('probe-no-ack');
      await new Promise(function (r) { setTimeout(r, 80); });
      sw.controlled = !!navigator.serviceWorker.controller;
      sw.routeOk = sw.controlled ? await routeProbe() : false;
      if (sw.controlled && !sw.routeOk) return swFallback('route-probe-failed');
      sw.mode = sw.controlled ? 'sw-active' : 'sw-pending';
      sw.fallbackReason = '';
      window.__gwPerf.swMode = sw.mode;
      window.__gwPerf.swFallbackReason = '';
      /* 已将激活态同步给当前 active worker（若 controller 未就绪，下次导航继续） */
      try { active.postMessage({ type: 'gw-activate', activation: st.activation, nativeBase: st.nativeBase, kernelOk: st.kernelOk, disabled: st.disabled, indexNames: activeNames(), kernelFiles: st.kernel.files, kernelVersion: st.kernel.manifest ? st.kernel.manifest.version : null }); } catch (e) {}
      try { console.info('[GWPERF] swMode=' + sw.mode + ' controlled=' + sw.controlled + ' routeOk=' + sw.routeOk); } catch (e) {}
      /* SW 就绪后再开始预加载，避免首帧抢跑 404；降级时不启动 */
      if (preloadUsable()) startPreloadLoop();
      return sw;
    } catch (e) {
      return swFallback((e && e.message) ? e.message : 'register-failed');
    }
  }

  /* ---------- Service Worker 激活态同步 ---------- */
  async function syncSW() {
    var msg = {
      type: 'gw-activate', activation: st.activation, nativeBase: st.nativeBase,
      kernelOk: st.kernelOk, disabled: st.disabled, indexNames: activeNames(),
      kernelFiles: st.kernel.files, kernelVersion: st.kernel.manifest ? st.kernel.manifest.version : null
    };
    try {
      if (navigator.serviceWorker) {
        var reg = await navigator.serviceWorker.getRegistration();
        var target = (navigator.serviceWorker.controller || (reg && reg.active));
        if (target) target.postMessage(msg);
      }
    } catch (e) {}
  }

  async function waitCap() {
    for (var i = 0; i < 40; i++) {
      var c = cap();
      if (c && c.Filesystem) return c;
      await new Promise(function (r) { setTimeout(r, 100); });
    }
    return cap();
  }
  async function loadManifests() {
    await waitCap();
    var t0 = Date.now();
    st.activation = await loadJson(ACT);
    st.index = await loadJson(IDX);
    st.assetInfo = await loadJson(INFO);
    st.assetList = null;
    st.indexMs = Date.now() - t0;
    window.__gwPerf.indexMs = st.indexMs;
    window.__gwPerf.tier = st.activation ? st.activation.tier : 'original';
    window.__gwPerf.activeExts = activeNames().length;
    var c = cap();
    if (c && c.Filesystem && typeof c.Filesystem.getUri === 'function') {
      try {
        var u = await c.Filesystem.getUri({ path: '', directory: 'DOCUMENTS' });
        st.nativeBase = String(u && u.uri || '').replace(/^file:\/\//, '').replace(/\/+$/, '');
      } catch (e) {}
    }
    if (!st.nativeBase) st.nativeBase = '/data/user/0/com.geweisha.game/files/Documents';
    /* M42：加载上游内核副本 / 第三方壳层更新清单，建立读路由覆盖表 */
    try { await loadKernelManifest(); } catch (e) {}
    detectKernel();
    if (st.activation) {
      var t1 = Date.now();
      await syncSW();
      syncVirtual();
      st.activateMs = Date.now() - t1;
      window.__gwPerf.activateMs = st.activateMs;
    }
    return st;
  }

  /* ---------- M42 更新内核副本读路由 ----------
     更新落盘 geweisha_pool/upstream/files/<路径>（上游本体）与
     geweisha_pool/shell/files/<路径>（第三方壳层），生效机制：
       1. SW active：fetch 捕获路由按 kernelFiles 表改向 /_capacitor_file_/<native>/；
       2. SW 降级：wrapFs 读路由（statEntry/exists/readFile/readFileAsText）
          按 kernelFiles 表改向 Documents 私有副本，再回退 APK assets；
       3. 页面级 fetch 补丁（fallback 模式下覆盖运行期资源请求）。
     钩子失配保护：上游版本与注入钩子基线（1.11.7）不一致时自动关闭
     覆盖注入并回退原版内核行为，路由仍生效（玩家运行的是新内核）。 */
  function kernelManifestPaths(m, map) {
    if (m && m.files) {
      Object.keys(m.files).forEach(function (p) {
        var rec = m.files[p];
        if (rec && (rec.state === 'done' || rec.sha256)) map[p] = m.shell ? 'geweisha_pool/shell/files/' + p : 'geweisha_pool/upstream/files/' + p;
      });
    }
    if (m && Array.isArray(m.updatedFiles)) {
      m.updatedFiles.forEach(function (p) {
        if (!map[p]) map[p] = m.shell ? 'geweisha_pool/shell/files/' + p : 'geweisha_pool/upstream/files/' + p;
      });
    }
    return map;
  }
  async function loadKernelManifest() {
    var km = await loadJson('geweisha_pool/upstream/manifest.json');
    var sm = await loadJson('geweisha_pool/shell/local-manifest.json');
    var map = {};
    kernelManifestPaths(km, map);
    kernelManifestPaths(sm, map);
    st.kernel = { manifest: km, shellManifest: sm, files: map };
    /* 钩子失配闸门：上游大版本失配 → 关闭覆盖注入（M37 钩子），路由保留 */
    if (km && km.kernel && String(km.kernel).indexOf(KERNEL) !== 0) {
      st.disabled = true;
      st.kernelOk = false;
      st.hookMismatch = { kernel: km.kernel, baseline: KERNEL, reason: 'kernel-hook-mismatch' };
      window.__gwPerf.kernelOk = false;
      window.__gwPerf.overlayActive = false;
      try { console.warn('[GWPERF] hookMismatch kernel=' + km.kernel + ' baseline=' + KERNEL + ' 注入已自动关闭，回退原版内核行为'); } catch (e) {}
      try { window.dispatchEvent(new CustomEvent('gw-perf-warning', { detail: { kind: 'hook-mismatch', kernel: km.kernel, message: '上游内核 ' + km.kernel + ' 与壳层注入基线不一致，兼容保护已自动关闭注入并回退原版内核行为；更新功能仍可用。' } })); } catch (e) {}
    } else if (st.hookMismatch) {
      st.disabled = false;
      st.hookMismatch = null;
    }
    await syncKernelToSW();
    return st.kernel;
  }
  async function syncKernelToSW() {
    var msg = { type: 'gw-kernel', kernelFiles: st.kernel.files, kernelVersion: st.kernel.manifest ? st.kernel.manifest.version : null };
    try {
      if (navigator.serviceWorker) {
        var reg = await navigator.serviceWorker.getRegistration();
        var target = navigator.serviceWorker.controller || (reg && reg.active);
        if (target) target.postMessage(msg);
      }
    } catch (e) {}
    installFetchFallback();
  }
  async function applyKernelManifest(manifest) {
    /* 由更新中心调用：manifest=null 表示已还原/回滚，回退 APK 内置内核 */
    if (manifest && manifest.shell) {
      st.kernel.shellManifest = manifest;
      kernelManifestPaths(manifest, st.kernel.files);
    } else if (manifest) {
      st.kernel.manifest = manifest;
      st.kernel.files = {};
      kernelManifestPaths(st.kernel.manifest, st.kernel.files);
      kernelManifestPaths(st.kernel.shellManifest, st.kernel.files);
    } else {
      st.kernel.manifest = null;
      st.kernel.files = {};
      kernelManifestPaths(st.kernel.shellManifest, st.kernel.files);
    }
    await loadKernelManifest();
    return st.kernel;
  }
  /* fallback 模式下的页面级 fetch 补丁：仅覆盖 kernelFiles 表内路径 */
  var fetchPatched = false;
  function installFetchFallback() {
    if (fetchPatched || !st.kernel.files || !Object.keys(st.kernel.files).length) return;
    if (st.sw && st.sw.mode === 'sw-active') return; /* SW 已接管，无需补丁 */
    fetchPatched = true;
    var orig = window.fetch ? window.fetch.bind(window) : null;
    if (!orig) return;
    window.fetch = function (input, init) {
      try {
        var url = typeof input === 'string' ? input : (input && input.url) || '';
        if (/^https?:/i.test(url) && url.indexOf(location.origin) === 0) {
          var path = decodeURIComponent(url.slice(location.origin.length).split('?')[0]).replace(/^\//, '');
          var hit = st.kernel.files[path];
          if (hit) {
            return docRead(hit).then(function (d) {
              if (d == null) return orig(input, init);
              var bytes = bytesOf(d);
              var mime = (/\.js$/.test(path) && 'text/javascript') || (/\.css$/.test(path) && 'text/css') ||
                (/\.json$/.test(path) && 'application/json') || (/\.png$/.test(path) && 'image/png') ||
                (/\.webp$/.test(path) && 'image/webp') || (/\.mp3$/.test(path) && 'audio/mpeg') || 'application/octet-stream';
              return new Response(bytes.buffer, { status: 200, headers: { 'Content-Type': mime, 'X-Geweisha-Kernel-Copy': '1' } });
            });
          }
        }
      } catch (e) {}
      return orig(input, init);
    };
  }

  function applyActivation(act, idx) {
    var t0 = Date.now();
    st.activation = act || st.activation;
    if (idx) st.index = idx;
    st.assetInfo = null;
    st.assetList = null;
    loadJson(INFO).then(function (info) { st.assetInfo = info; });
    st.activateMs = Date.now() - t0;
    window.__gwPerf.tier = st.activation ? st.activation.tier : 'original';
    window.__gwPerf.activeExts = activeNames().length;
    window.__gwPerf.activateMs = st.activateMs;
    detectKernel();
    syncSW();
    syncVirtual();
    syncPreloadSettings();
    window.dispatchEvent(new CustomEvent('gw-activate', { detail: { activation: st.activation } }));
  }
  function syncPreloadSettings() {
    st.preload.seen = {};
    st.preload.queue = [];
    st.preload.stats = { p0: 0, p1: 0, p2: 0, p3: 0, failed: 0, lastPlanAt: 0 };
    window.__gwPerf.preload = { p0: 0, p1: 0, p2: 0, p3: 0, idleWarmed: 0 };
  }
  async function clearCache() {
    try {
      if (navigator.serviceWorker) {
        var reg = await navigator.serviceWorker.getRegistration();
        var target = navigator.serviceWorker.controller || (reg && reg.active);
        if (target) target.postMessage({ type: 'gw-cache-purge' });
      }
    } catch (e) {}
    if (window.caches && caches.delete) await caches.delete('gw-assets-v1');
    st.cache = { hits: 0, misses: 0, evictions: 0 };
    st.decoded.map.clear();
    st.decoded.bytes = 0;
    syncDecodedPerf();
  }

  /* ---------- 启动 ---------- */
  installProtoHooks();
  installPerfObservers();

  /* SW 注册改道（非关闭注册）：上游 service-worker.js 逐字节不改；
     运行时把所有指向 service-worker.js 的 register 请求改指叠加 worker，
     叠加 worker 顶层原样 import './service-worker.js' 保留上游 JIT 逻辑。 */
  if (typeof navigator !== 'undefined' && navigator.serviceWorker && navigator.serviceWorker.register) {
    var origRegister = navigator.serviceWorker.register.bind(navigator.serviceWorker);
    navigator.serviceWorker.register = function (url, opts) {
      var s = String(url || '');
      var o = Object.assign({}, opts || {});
      if (/service-worker\.js(?:[?#].*)?$/.test(s)) {
        if (/\/geweisha_sw\.js$/.test(s)) return origRegister(s, o);
        s = s.replace(/service-worker\.js(?=[?#]|$)/, 'geweisha_sw.js');
        o.type = 'module';
      }
      return origRegister(s, o);
    };
    navigator.serviceWorker.addEventListener('message', function (ev) {
      var d = ev && ev.data;
      if (!d || d.type !== 'gw-cache') return;
      st.cache = { hits: d.hits || 0, misses: d.misses || 0, evictions: d.evictions || 0 };
      window.__gwPerf.cacheHits = st.cache.hits;
      window.__gwPerf.cacheMisses = st.cache.misses;
      window.__gwPerf.cacheEvictions = st.cache.evictions;
      if (window.Geweisha) {
        try { window.Geweisha.onExt({ type: 'perfCache', data: st.cache }); } catch (e) {}
      }
    });
    try {
      navigator.serviceWorker.addEventListener('controllerchange', function () {
        if (st.sw.mode === 'sw-pending' || st.sw.mode === 'fallback') probeSW();
      });
    } catch (e) {}
  }

  window.GeweishaRuntime = {
    kernel: KERNEL, wrapFs: wrapFs, loadManifests: loadManifests,
    applyActivation: applyActivation, clearCache: clearCache,
    visible: visible, realPoolPath: realPoolPath, activeNames: activeNames,
    state: st, detectKernel: detectKernel,
    probeSW: probeSW, swStatus: function () { return st.sw; },
    collectPreloadPlan: collectPreloadPlan, runPreloadNow: function () { refreshPreload(); schedulePreloadDrain(); },
    preloadStats: function () { return { stats: st.preload.stats, idleWarmed: st.preload.idleWarmed,
      idleWarmLimit: idleWarmLimit(), queued: st.preload.queue.length }; },
    setPerfConfig: setPerfConfig, autoDowngrade: autoDowngrade,
    deviceMetrics: deviceMetrics, startPoolSampler: startPoolSampler,
    applyKernelManifest: applyKernelManifest, loadKernelManifest: loadKernelManifest,
    syncKernelToSW: syncKernelToSW,
    kernelStatus: function () { return { manifest: st.kernel.manifest, shellManifest: st.kernel.shellManifest,
      files: Object.keys(st.kernel.files), hookMismatch: st.kernel.hookMismatch || (st.hookMismatch ? st.hookMismatch.reason : null) }; },
    markMainMenu: function () { st.device.coldStartMs = Math.round(performance.now ? performance.now() : 0); window.__gwPerf.coldStartMs = st.device.coldStartMs; },
    decodedStats: function () { return { images: st.decoded.map.size, bytes: st.decoded.bytes, decodes: st.decoded.decodes, reuse: st.decoded.reuse, maxPending: st.decoded.maxPending }; }
  };
  /* 尽早读取清单；上游 preload.js 初始化文件系统前会调用 wrapFs */
  st.ready = loadManifests().catch(function () {
    return new Promise(function (r) { setTimeout(r, 300); }).then(loadManifests).catch(function () {});
  }).then(function () {
    /* 清单挂载就绪后再做 SW 探针；探针失败只影响 SW 路由，不影响 wrapFs 挂载 */
    probeSW().catch(function () { swFallback('probe-exception'); });
    return st;
  });
})();
