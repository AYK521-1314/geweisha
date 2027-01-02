/* ============================================================================
 * 戈帷杀 · JS 能力桥（一体包版 M39）
 * ----------------------------------------------------------------------------
 * 背景：M38 一体包基于上游 libnoname/noname v1.11.7 的 Capacitor Android 壳，
 * dex 中不存在旧薄壳的 GeweishaBridge 原生类，扩展中心因此只能显示
 * 「浏览器预览模式（无原生桥）」，所有按钮无响应。
 *
 * 本文件在「无原生桥 + 宿主具备 Capacitor 官方插件」时，提供与
 * window.GeweishaBridge 完全一致的 API：
 *   - 文件读写：Capacitor Filesystem 插件（Directory.DOCUMENTS = 应用私有目录，
 *     与 M38 启动补丁的 IosFileSystem 同一目录，零 SAF 授权弹窗）；
 *   - 网络请求：Capacitor Http 内核插件（原生 HTTP，无 CORS 限制，支持自定义 UA）；
 *   - 选取文件：系统文件选择器（<input type=file>，走 WebChromeClient 原生回调）；
 *   - ZIP / ZIP64 / 懒人包 APK（双层内嵌 zip，支持 STORE 零拷贝）解包：
 *     JS 侧只按需读切片，不整体载入内存；DEFLATE 用原生 DecompressionStream，
 *     不可用时回退内置 puff 纯 JS 解压；
 *   - 扩展启停 / 删除 / 重载：调用同源父窗口的引擎对象 lib.config.extensions /
 *     game.saveConfig / game.removeExtension / game.reload（同一套引擎配置存储）。
 *
 * 旧薄壳（自带原生 GeweishaBridge）直接 return，不受影响。
 * 仅使用公开 API 与用户授权，不含任何逆向 / Cookie / 破解逻辑。
 * ============================================================================ */
(function () {
  'use strict';
  if (window.GeweishaBridge) return; // 旧薄壳原生桥优先

  var P = window;
  try { if (window.parent && window.parent !== window) P = window.parent; } catch (e) { P = window; }
  function rt() {
    try { if (P && P.GeweishaRuntime) return P.GeweishaRuntime; } catch (e) {}
    try { if (window.GeweishaRuntime) return window.GeweishaRuntime; } catch (e) {}
    return null;
  }

  function capPlugins() {
    try { if (P && P.Capacitor && P.Capacitor.Plugins) return P.Capacitor.Plugins; } catch (e) {}
    try { if (window.Capacitor && window.Capacitor.Plugins) return window.Capacitor.Plugins; } catch (e) {}
    return null;
  }
  var CAP = capPlugins();
  if (!CAP || !CAP.Filesystem) return; // 非应用宿主（桌面浏览器调试）：保持「无原生桥」提示

  var DIRECTORY = 'DOCUMENTS';
  var MANIFEST_URL = 'https://af87faa5b813cc9b7.app.workbuddy.host/market_manifest.json?sharecode=ZHPO33QJMH';
  var MANIFEST_FALLBACK = 'https://raw.githubusercontent.com/AYK521-1314/geweisha/main/m15_site/market_manifest.json';
  var CLOUDBASE_API = 'https://relative-catshark-d8d9pidcf8c875.api.tcloudbasegateway.com';
  var DEFAULT_WS = 'wss://noname-server-377465-6-1564448086.sh.run.tcloudbase.com/';
  var LS_SERVER = 'geweisha_online_server';
  var LS_M30 = 'geweisha_m30_creds';

  /* ======================= 基础工具 ======================= */
  function emit(type, data, message) {
    var ev = { type: type };
    if (typeof data !== 'undefined') ev.data = data;
    if (typeof message !== 'undefined') ev.message = message;
    try {
      if (window.Geweisha && typeof window.Geweisha.onExt === 'function') window.Geweisha.onExt(ev);
    } catch (e) { /* 忽略渲染侧异常，避免阻断导入 */ }
  }
  function fail(msg) { emit('error', null, String(msg && msg.message ? msg.message : msg)); }

  function b64enc(u8) {
    var CH = 0x8000, out = '';
    for (var i = 0; i < u8.length; i += CH) {
      out += String.fromCharCode.apply(null, u8.subarray(i, Math.min(u8.length, i + CH)));
    }
    return btoa(out);
  }
  function b64dec(str) {
    var bin = atob(String(str).replace(/\s+/g, ''));
    var u8 = new Uint8Array(bin.length);
    for (var i = 0; i < bin.length; i++) u8[i] = bin.charCodeAt(i);
    return u8;
  }
  function utf8enc(s) { return new TextEncoder().encode(s); }
  function utf8dec(u8) { return new TextDecoder('utf-8').decode(u8); }
  function toBytes(x) {
    if (x == null) return new Uint8Array(0);
    if (x instanceof Uint8Array) return x;
    if (x instanceof ArrayBuffer) return new Uint8Array(x);
    if (ArrayBuffer.isView(x)) return new Uint8Array(x.buffer, x.byteOffset, x.byteLength);
    if (typeof x === 'string') return b64dec(x);
    throw new Error('无法识别的二进制数据');
  }
  function fmtBytes(b) {
    b = Number(b) || 0;
    if (b >= 1073741824) return (b / 1073741824).toFixed(2) + ' GB';
    if (b >= 1048576) return (b / 1048576).toFixed(1) + ' MB';
    if (b >= 1024) return (b / 1024).toFixed(1) + ' KB';
    return b + ' B';
  }
  function sleep(ms) { return new Promise(function (r) { setTimeout(r, ms); }); }
  function errMsg(e) { return String(e && e.message ? e.message : e); }

  /* ======================= 网络（原生 CapacitorHttp 优先） ======================= */
  function httpNative() {
    try { if (CAP && CAP.CapacitorHttp && typeof CAP.CapacitorHttp.request === 'function') return CAP.CapacitorHttp; } catch (e) {}
    return null;
  }
  /* 原生 request：返回 {status, headers, data, url}；responseType 缺省 JSON */
  function nativeRequest(opts) {
    var h = httpNative();
    if (!h) return Promise.reject(new Error('宿主未提供 CapacitorHttp 插件'));
    return h.request(opts).then(function (res) {
      if (!res) throw new Error('原生 HTTP 无响应');
      var status = Number(res.status) || 0;
      return res;
    });
  }
  function parseData(res) {
    var d = res && res.data;
    if (typeof d === 'string') {
      try { return JSON.parse(d); } catch (e) { return d; }
    }
    return d;
  }
  /* 文本请求：先 fetch（站点支持 CORS 时可用且可流出进度），失败回退原生 HTTP */
  async function httpText(url, opts) {
    opts = opts || {};
    var method = (opts.method || 'GET').toUpperCase();
    var headers = opts.headers || {};
    var timeout = opts.timeout || 20000;
    if (!opts.nativeOnly) {
      try {
        var ctl = typeof AbortController === 'function' ? new AbortController() : null;
        var tmr = ctl ? setTimeout(function () { ctl.abort(); }, timeout) : null;
        var r = await fetch(url, { method: method, headers: headers, body: opts.body, signal: ctl ? ctl.signal : undefined });
        if (tmr) clearTimeout(tmr);
        if (r.ok) return await r.text();
        if (r.status >= 400 && r.status < 500) throw new Error('HTTP ' + r.status + '：' + (await r.text()).slice(0, 200));
      } catch (e) {
        if (String(e && e.message || '').indexOf('HTTP 4') === 0) throw e;
        /* 网络/CORS 失败 → 走原生 */
      }
    }
    var res = await nativeRequest({
      url: url, method: method, headers: headers,
      data: opts.body ? (typeof opts.body === 'string' ? safeJson(opts.body) : opts.body) : undefined,
      connectTimeout: timeout, readTimeout: opts.readTimeout || Math.max(timeout, 30000)
    });
    var status = Number(res.status) || 0;
    var text = typeof res.data === 'string' ? res.data : JSON.stringify(res.data == null ? '' : res.data);
    if (status < 200 || status >= 300) throw new Error('HTTP ' + status + '：' + String(text).slice(0, 220));
    return text;
  }
  function safeJson(s) {
    try { var o = JSON.parse(s); if (o && typeof o === 'object') return o; } catch (e) {}
    return s;
  }
  /* 二进制下载：原生 HTTP（无 CORS 限制）；fetch 可流式时优先并回报进度 */
  async function httpBytes(url, headers, onProgress) {
    var hdrs = headers || {};
    var total = 0, loaded = 0;
    try {
      var r = await fetch(url, { headers: hdrs });
      if (!r.ok) throw new Error('HTTP ' + r.status);
      total = Number(r.headers.get('content-length')) || 0;
      if (r.body && typeof r.body.getReader === 'function') {
        var reader = r.body.getReader(), chunks = [], got = 0;
        for (;;) {
          var step = await reader.read();
          if (step.done) break;
          if (step.value) { chunks.push(step.value); got += step.value.length; if (onProgress) onProgress(got, total); }
        }
        var out = new Uint8Array(got), off = 0;
        for (var i = 0; i < chunks.length; i++) { out.set(chunks[i], off); off += chunks[i].length; }
        return out;
      }
      var ab = await r.arrayBuffer();
      return new Uint8Array(ab);
    } catch (e) {
      /* 回退原生 HTTP（如 GitHub Release 资源不带 CORS 头） */
      if (onProgress) onProgress(0, 0);
      var tick = onProgress ? setInterval(function () { onProgress(loaded, total); }, 400) : null;
      try {
        var res = await nativeRequest({ url: url, method: 'GET', headers: hdrs, responseType: 'arraybuffer', connectTimeout: 20000, readTimeout: 600000 });
        var status = Number(res.status) || 0;
        if (status < 200 || status >= 300) throw new Error('HTTP ' + status);
        var bytes = toBytes(res.data);
        loaded = total = bytes.length;
        if (onProgress) onProgress(loaded, total);
        return bytes;
      } finally {
        if (tick) clearInterval(tick);
      }
    }
  }

  /* ======================= 文件系统（Capacitor Filesystem · Documents） ======================= */
  function fs() { return CAP.Filesystem; }
  function normPath(p) {
    return String(p || '').replace(/\\/g, '/').split('/').filter(function (s) { return s && s !== '.' && s !== '..'; }).join('/');
  }
  function normEntries(res) {
    var out = [];
    if (!res) return out;
    var folders = res.folders || [];
    var files = res.files || [];
    for (var i = 0; i < folders.length; i++) {
      var f = folders[i];
      out.push(typeof f === 'string' ? { name: f, type: 'directory', size: 0 } : { name: f.name, type: 'directory', size: 0 });
    }
    for (var j = 0; j < files.length; j++) {
      var x = files[j];
      if (typeof x === 'string') out.push({ name: x, type: 'file', size: null });
      else out.push({ name: x.name, type: x.type === 'directory' ? 'directory' : 'file', size: typeof x.size === 'number' ? x.size : null });
    }
    return out;
  }
  async function fsReaddir(path) {
    try {
      var r = await fs().readdir({ path: normPath(path), directory: DIRECTORY });
      return normEntries(r);
    } catch (e) {
      return [];
    }
  }
  async function fsStat(path) {
    try {
      var s = await fs().stat({ path: normPath(path), directory: DIRECTORY });
      return { type: s.type === 'directory' ? 'directory' : 'file', size: Number(s.size) || 0 };
    } catch (e) {
      return null;
    }
  }
  async function fsMkdir(path) {
    try { await fs().mkdir({ path: normPath(path), directory: DIRECTORY, recursive: true }); } catch (e) { /* 已存在 */ }
  }
  /* Capacitor Filesystem 的 writeFile/appendFile 不会自动创建多层父目录
     （recursive 仅对 mkdir 有效），任何含子路径的扩展包都会报
     "Missing parent directory - possibly recursive=false was passed ..."。
     统一在写入底座逐级建目录并缓存，覆盖批量导入/单包导入/公开源拉取/
     M42 更新/M43 定向合成等全部落盘路径；缓存失效时按错误自动重建重试。 */
  var dirCache = Object.create(null);
  async function fsEnsureParent(path) {
    var p = normPath(path);
    var i = p.lastIndexOf('/');
    if (i <= 0) return;
    var parent = p.slice(0, i);
    if (dirCache[parent]) return;
    var parts = parent.split('/'), cur = '';
    for (var k = 0; k < parts.length; k++) {
      cur = cur ? cur + '/' + parts[k] : parts[k];
      if (dirCache[cur]) continue;
      try {
        await fs().mkdir({ path: normPath(cur), directory: DIRECTORY, recursive: true });
        dirCache[cur] = 1;
      } catch (e) {
        try {
          var st = await fs().stat({ path: normPath(cur), directory: DIRECTORY });
          if (st && st.type === 'directory') { dirCache[cur] = 1; continue; }
        } catch (x) {}
        throw e;
      }
    }
  }
  var WRITE_CHUNK = 3 * 1024 * 1024;
  async function fsWriteRaw(p, u8) {
    if (u8.length <= WRITE_CHUNK) {
      await fs().writeFile({ path: p, directory: DIRECTORY, data: b64enc(u8) });
      return;
    }
    await fs().writeFile({ path: p, directory: DIRECTORY, data: b64enc(u8.subarray(0, WRITE_CHUNK)) });
    for (var off = WRITE_CHUNK; off < u8.length; off += WRITE_CHUNK) {
      var part = u8.subarray(off, Math.min(u8.length, off + WRITE_CHUNK));
      await fs().appendFile({ path: p, directory: DIRECTORY, data: b64enc(part) });
    }
  }
  async function fsWrite(path, bytes) {
    var p = normPath(path);
    var u8 = toBytes(bytes);
    await fsEnsureParent(p);
    try {
      await fsWriteRaw(p, u8);
    } catch (e) {
      if (/Missing parent directory|parent directory creation failed/i.test(String(e && e.message || e))) {
        dirCache = Object.create(null);
        await fsEnsureParent(p);
        await fsWriteRaw(p, u8);
      } else {
        throw e;
      }
    }
  }
  async function fsRemove(path) {
    dirCache = Object.create(null);
    try { await fs().rmdir({ path: normPath(path), directory: DIRECTORY, recursive: true }); return true; } catch (e) { return false; }
  }
  async function dirAggregate(path) {
    /* 递归统计文件数与字节数，并确认根目录下存在 extension.js */
    var agg = { files: 0, bytes: 0, hasEntry: false };
    var queue = [{ rel: '', abs: path }];
    while (queue.length) {
      var cur = queue.shift();
      var entries = await fsReaddir(cur.abs);
      for (var i = 0; i < entries.length; i++) {
        var en = entries[i];
        if (en.name.charAt(0) === '.') continue;
        if (en.type === 'directory') {
          queue.push({ rel: cur.rel + en.name + '/', abs: cur.abs + '/' + en.name });
        } else {
          if (!cur.rel && en.name === 'extension.js') agg.hasEntry = true;
          agg.files++;
          var size = en.size;
          if (size == null) {
            var st = await fsStat(cur.abs + '/' + en.name);
            size = st ? st.size : 0;
          }
          agg.bytes += Number(size) || 0;
        }
      }
    }
    return agg;
  }

  /* ======================= ZIP / ZIP64 读取器 ======================= */
  var LBASE = [3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 15, 17, 19, 23, 27, 31, 35, 43, 51, 59, 67, 83, 99, 115, 131, 163, 195, 227, 258];
  var LEXTRA = [0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 0];
  var DBASE = [1, 2, 3, 4, 5, 7, 9, 13, 17, 25, 33, 49, 65, 97, 129, 193, 257, 385, 513, 769, 1025, 1537, 2049, 3073, 4097, 6145, 8193, 12289, 16385, 24577];
  var DEXTRA = [0, 0, 0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 8, 9, 9, 10, 10, 11, 11, 12, 12, 13, 13];
  var CLORDER = [16, 17, 18, 0, 8, 7, 9, 6, 10, 5, 11, 4, 12, 3, 13, 2, 14, 1, 15];

  /* 纯 JS 解压（puff 算法移植，仅在无 DecompressionStream 时兜底） */
  function inflateRawJS(src, usize) {
    var pos = 0, tag = 0, bitcount = 0;
    function bits(need) {
      var val = tag;
      while (bitcount < need) {
        if (pos >= src.length) throw new Error('解压失败：数据截断');
        val |= src[pos++] << bitcount;
        bitcount += 8;
      }
      tag = val >>> need;
      bitcount -= need;
      return val & ((1 << need) - 1);
    }
    function buildHuff(lengths, offset, n) {
      var count = new Uint16Array(16), offs = new Uint16Array(16), symbols = new Uint16Array(n);
      var i;
      for (i = 0; i < n; i++) count[lengths[offset + i]]++;
      count[0] = 0;
      for (i = 1; i < 16; i++) offs[i] = offs[i - 1] + count[i - 1];
      for (i = 0; i < n; i++) { var l = lengths[offset + i]; if (l) symbols[offs[l]++] = i; }
      return { count: count, symbols: symbols };
    }
    function decode(h) {
      var code = 0, first = 0, index = 0, len, count;
      for (len = 1; len <= 15; len++) {
        code |= bits(1);
        count = h.count[len];
        if (code - count < first) return h.symbols[index + (code - first)];
        index += count;
        first += count;
        first <<= 1;
        code <<= 1;
      }
      throw new Error('解压失败：霍夫曼编码损坏');
    }
    var out = new Uint8Array(usize > 0 ? usize : Math.max(1024, src.length * 3));
    var olen = 0;
    function grow(n) {
      if (olen + n > out.length) {
        var nb = new Uint8Array(Math.max(out.length * 2, olen + n));
        nb.set(out.subarray(0, olen));
        out = nb;
      }
    }
    function block(lencode, distcode) {
      for (;;) {
        var sym = decode(lencode);
        if (sym < 256) { grow(1); out[olen++] = sym; }
        else if (sym === 256) return;
        else {
          sym -= 257;
          if (sym >= 29) throw new Error('解压失败：无效长度码');
          var len = LBASE[sym] + bits(LEXTRA[sym]);
          var dsym = decode(distcode);
          if (dsym >= 30) throw new Error('解压失败：无效距离码');
          var dist = DBASE[dsym] + bits(DEXTRA[dsym]);
          if (dist > olen || dist <= 0) throw new Error('解压失败：距离越界');
          grow(len);
          for (var k = 0; k < len; k++) { out[olen] = out[olen - dist]; olen++; }
        }
      }
    }
    var fixedLit = null, fixedDist = null, last;
    do {
      last = bits(1);
      var type = bits(2);
      if (type === 0) {
        var drop = bitcount % 8;
        if (drop) { tag >>>= drop; bitcount -= drop; }
        var len0 = bits(16), nlen = bits(16);
        if (((~len0) & 0xffff) !== nlen) throw new Error('解压失败：存储块长度校验失败');
        grow(len0);
        for (var i = 0; i < len0; i++) out[olen++] = bits(8);
      } else if (type === 1) {
        if (!fixedLit) {
          var fl = new Uint8Array(288), j;
          for (j = 0; j < 144; j++) fl[j] = 8;
          for (; j < 256; j++) fl[j] = 9;
          for (; j < 280; j++) fl[j] = 7;
          for (; j < 288; j++) fl[j] = 8;
          var fd = new Uint8Array(30);
          for (j = 0; j < 30; j++) fd[j] = 5;
          fixedLit = buildHuff(fl, 0, 288);
          fixedDist = buildHuff(fd, 0, 30);
        }
        block(fixedLit, fixedDist);
      } else if (type === 2) {
        var hlit = bits(5) + 257, hdist = bits(5) + 1, hclen = bits(4) + 4;
        var order = new Uint8Array(19), k2;
        for (k2 = 0; k2 < hclen; k2++) order[CLORDER[k2]] = bits(3);
        var clCode = buildHuff(order, 0, 19);
        var total = hlit + hdist, lens = new Uint8Array(total), idx = 0;
        while (idx < total) {
          var s = decode(clCode);
          if (s < 16) lens[idx++] = s;
          else if (s === 16) {
            if (idx === 0) throw new Error('解压失败：长度表损坏');
            var prev = lens[idx - 1], rep = 3 + bits(2);
            while (rep-- && idx < total) lens[idx++] = prev;
          } else if (s === 17) {
            var rep2 = 3 + bits(3);
            while (rep2-- && idx < total) lens[idx++] = 0;
          } else {
            var rep3 = 11 + bits(7);
            while (rep3-- && idx < total) lens[idx++] = 0;
          }
        }
        block(buildHuff(lens, 0, hlit), buildHuff(lens, hlit, hdist));
      } else {
        throw new Error('解压失败：无效块类型');
      }
    } while (!last);
    return out.subarray(0, usize > 0 ? Math.min(olen, usize) : olen);
  }
  async function inflateRaw(data, usize) {
    if (typeof DecompressionStream === 'function') {
      try {
        var ds = new DecompressionStream('deflate-raw');
        var stream = new Blob([data]).stream().pipeThrough(ds);
        var buf = await new Response(stream).arrayBuffer();
        var out = new Uint8Array(buf);
        if (usize > 0 && out.length !== usize) { /* 以实际解压结果为准 */ }
        return out;
      } catch (e) { /* 回退纯 JS */ }
    }
    return inflateRawJS(data, usize);
  }

  function blobSource(blob) {
    return {
      size: blob.size,
      read: async function (off, len) {
        if (len <= 0) return new Uint8Array(0);
        return new Uint8Array(await blob.slice(off, off + len).arrayBuffer());
      }
    };
  }
  function memSource(u8) {
    return {
      size: u8.length,
      read: async function (off, len) {
        if (len <= 0) return new Uint8Array(0);
        return u8.subarray(off, Math.min(u8.length, off + len));
      }
    };
  }
  function subSource(src, base, len) {
    return {
      size: len,
      read: async function (off, l) { return src.read(base + off, l); }
    };
  }

  function dvOf(u8) { return new DataView(u8.buffer, u8.byteOffset, u8.byteLength); }

  async function parseZip(source) {
    var size = source.size;
    if (size < 22) throw new Error('文件过小，不是有效的 ZIP / APK');
    var tailLen = Math.min(size, 65557);
    var tailOff = size - tailLen;
    var tail = await source.read(tailOff, tailLen);
    var eocdPos = -1;
    for (var i = tail.length - 22; i >= 0; i--) {
      if (tail[i] === 0x50 && tail[i + 1] === 0x4b && tail[i + 2] === 0x05 && tail[i + 3] === 0x06) {
        var commentLen = (tail[i + 20] | (tail[i + 21] << 8));
        if (i + 22 + commentLen === tail.length) { eocdPos = i; break; }
      }
    }
    if (eocdPos < 0) throw new Error('未找到 ZIP 结束记录（不是有效的 ZIP / APK）');
    var dt = dvOf(tail);
    var entries = dt.getUint16(eocdPos + 10, true);
    var cdSize = dt.getUint32(eocdPos + 12, true);
    var cdOff = dt.getUint32(eocdPos + 16, true);
    if (entries === 0xffff || cdSize === 0xffffffff || cdOff === 0xffffffff) {
      /* ZIP64：定位 ZIP64 EOCD 定位器（EOCD 前 20 字节） */
      var locPos = eocdPos - 20;
      if (locPos >= 0 && dt.getUint32(locPos, true) === 0x07064b50) {
        var z64off = Number(dt.getBigUint64(locPos + 8, true));
        var z64 = await source.read(z64off, 56);
        var dz = dvOf(z64);
        if (dz.getUint32(0, true) !== 0x06064b50) throw new Error('ZIP64 结束记录损坏');
        entries = Number(dz.getBigUint64(32, true));
        cdSize = Number(dz.getBigUint64(40, true));
        cdOff = Number(dz.getBigUint64(48, true));
      } else {
        /* 分卷/异常 EOCD：尝试读全部中央目录 */
        if (cdOff === 0xffffffff || cdOff === 0xffffffffffff) throw new Error('ZIP64 定位器缺失');
      }
    }
    if (cdOff + cdSize > size) throw new Error('ZIP 中央目录越界');
    var cd = await source.read(cdOff, cdSize);
    var dvc = dvOf(cd);
    var list = [], byName = new Map(), pos = 0;
    var utf8 = new TextDecoder('utf-8');
    var gbk = null;
    try { gbk = new TextDecoder('gbk'); } catch (e) {}
    for (var n = 0; n < entries && pos + 46 <= cd.length; n++) {
      if (dvc.getUint32(pos, true) !== 0x02014b50) break;
      var flags = dvc.getUint16(pos + 8, true);
      var method = dvc.getUint16(pos + 10, true);
      var csize = dvc.getUint32(pos + 20, true);
      var usize = dvc.getUint32(pos + 24, true);
      var nameLen = dvc.getUint16(pos + 28, true);
      var extraLen = dvc.getUint16(pos + 30, true);
      var cmtLen = dvc.getUint16(pos + 32, true);
      var localOff = dvc.getUint32(pos + 42, true);
      var nameBytes = cd.subarray(pos + 46, pos + 46 + nameLen);
      var name;
      if (flags & 0x800) name = utf8.decode(nameBytes);
      else {
        name = utf8.decode(nameBytes);
        if (name.indexOf('\ufffd') >= 0 && gbk) name = gbk.decode(nameBytes);
      }
      /* ZIP64 扩展字段 */
      var ex = cd.subarray(pos + 46 + nameLen, pos + 46 + nameLen + extraLen);
      if (usize === 0xffffffff || csize === 0xffffffff || localOff === 0xffffffff) {
        var ep = 0;
        while (ep + 4 <= ex.length) {
          var eid = ex[ep] | (ex[ep + 1] << 8);
          var esz = ex[ep + 2] | (ex[ep + 3] << 8);
          if (eid === 0x0001) {
            var q = ep + 4, edv = dvOf(ex);
            if (usize === 0xffffffff && q + 8 <= ex.length) { usize = Number(edv.getBigUint64(q, true)); q += 8; }
            if (csize === 0xffffffff && q + 8 <= ex.length) { csize = Number(edv.getBigUint64(q, true)); q += 8; }
            if (localOff === 0xffffffff && q + 8 <= ex.length) { localOff = Number(edv.getBigUint64(q, true)); q += 8; }
            break;
          }
          ep += 4 + esz;
        }
      }
      var entry = { name: name, method: method, csize: csize, usize: usize, localOff: localOff, flags: flags, isDir: /\/$/.test(name) };
      list.push(entry);
      if (!byName.has(name)) byName.set(name, entry);
      pos += 46 + nameLen + extraLen + cmtLen;
    }
    var zip = {
      source: source, size: size, entries: list, byName: byName,
      read: async function (entry) {
        var lh = await source.read(entry.localOff, 30);
        if (lh.length < 30) throw new Error('ZIP 本地头损坏：' + entry.name);
        var dlv = dvOf(lh);
        if (dlv.getUint32(0, true) !== 0x04034b50) throw new Error('ZIP 本地头签名错误：' + entry.name);
        var nl = dlv.getUint16(26, true), el = dlv.getUint16(28, true);
        var dataStart = entry.localOff + 30 + nl + el;
        var comp = await source.read(dataStart, entry.csize);
        if (entry.method === 0) return comp;
        if (entry.method === 8) return await inflateRaw(comp, entry.usize);
        throw new Error('不支持的 ZIP 压缩方式（method=' + entry.method + '）：' + entry.name);
      },
      dataStart: async function (entry) {
        var lh = await source.read(entry.localOff, 30);
        var dlv = dvOf(lh);
        return entry.localOff + 30 + dlv.getUint16(26, true) + dlv.getUint16(28, true);
      }
    };
    return zip;
  }

  /* 打开来源：普通 ZIP / 懒人包 APK（APK 内嵌 assets/*.zip，STORE 零拷贝，DEFLATE 兜底还原） */
  function isPresetName(name) {
    if (!name) return false;
    var n = String(name).trim().toLowerCase();
    var base = n.slice(n.lastIndexOf('/') + 1);
    if (n.indexOf('无名杀 - 数据') === 0 || n.indexOf('无名杀-数据') === 0 || n.indexOf('无名杀_数据') === 0 || n.indexOf('noname - 数据') === 0) return true;
    return base.endsWith('.noname_data') || base.endsWith('.noname-preset') || (n.indexOf('无名杀') >= 0 && n.indexOf('数据') >= 0);
  }
  function isApkName(name) { return /\.apk$/i.test(String(name || '')); }

  async function openPackage(src) {
    var outer = await parseZip(src.source);
    var nested = null, nestedEntry = null;
    if (isApkName(src.name)) {
      var best = null;
      for (var i = 0; i < outer.entries.length; i++) {
        var e = outer.entries[i];
        var low = e.name.toLowerCase();
        if (/^assets\/[^\/]+\.(zip|obb)$/.test(low)) {
          if (!best || /noname-decade\.zip$/.test(low)) best = e;
        }
      }
      if (best) {
        nestedEntry = best;
        if (best.method === 0) {
          var ds = await outer.dataStart(best);
          nested = await parseZip(subSource(src.source, ds, best.csize));
        } else if (best.method === 8) {
          if (best.usize > 1.4 * 1024 * 1024 * 1024) {
            throw new Error('内嵌资源包为 DEFLATE 且超过 1.4 GB，无法在设备内零拷贝解析；请改用「扩展 ZIP」来源导入');
          }
          var raw = await outer.read(best);
          nested = await parseZip(memSource(raw));
        }
      }
    }
    return { outer: outer, nested: nested, nestedEntry: nestedEntry };
  }

  /* 在 zip 中定位 extension/ 段 */
  function scanExtension(zip) {
    var items = new Map(), prefix = null;
    for (var i = 0; i < zip.entries.length; i++) {
      var e = zip.entries[i];
      if (e.isDir) continue;
      var m = /(^|\/)extension\/([^\/]+)\/extension\.js$/.exec(e.name);
      if (!m) continue;
      var pre = e.name.slice(0, e.name.indexOf('extension/'));
      var nm = m[2];
      if (!nm || nm.charAt(0) === '.') continue;
      if (prefix === null) prefix = pre;
      var it = items.get(nm);
      if (!it) { it = { name: nm, bytes: 0, files: 0, hasEntry: true }; items.set(nm, it); }
      if (it.prefix === undefined) it.prefix = pre;
    }
    var out = [];
    items.forEach(function (it) {
      var base = (it.prefix || '') + 'extension/' + it.name + '/';
      for (var i = 0; i < zip.entries.length; i++) {
        var e = zip.entries[i];
        if (e.isDir) continue;
        if (e.name.indexOf(base) === 0 && e.name.length > base.length) {
          it.bytes += e.usize || 0;
          it.files++;
        }
      }
      out.push(it);
    });
    out.sort(function (a, b) { return a.name < b.name ? -1 : 1; });
    return { prefix: prefix == null ? '' : prefix, items: out, hasExtension: out.length > 0 };
  }

  function findPresetInZips(zips) {
    for (var z = 0; z < zips.length; z++) {
      var zip = zips[z];
      if (!zip) continue;
      for (var i = 0; i < zip.entries.length; i++) {
        var e = zip.entries[i];
        if (e.isDir) continue;
        if (isPresetName(e.name)) return { zip: zip, entry: e };
      }
    }
    return null;
  }

  /* ======================= 引擎桥（同源父窗口 lib / game） ======================= */
  function engine() {
    var h = P;
    try { if (h.parent && h.parent !== h && h.parent.lib) h = h.parent; } catch (e) {}
    return { game: h && h.game, lib: h && h.lib };
  }
  function enabledList() {
    try {
      var l = P && P.lib;
      if (!l || !l.config) return [];
      var a = l.config.extensions;
      if (!a) return [];
      var out = [];
      for (var i = 0; i < a.length; i++) out.push(String(a[i]));
      return out;
    } catch (e) { return []; }
  }
  function installedNamesFromCache() {
    return cache.list.map(function (x) { return x.name; });
  }
  function saveExtensions(arr) {
    var en = engine();
    if (!en.lib || !en.lib.config) throw new Error('未找到游戏引擎（lib.config 不可用），无法写入扩展启用列表');
    en.lib.config.extensions = arr;
    if (en.game && typeof en.game.saveConfig === 'function') en.game.saveConfig('extensions', arr);
  }

  /* ======================= 状态缓存 ======================= */
  var cache = { status: { installed: 0, enabled: 0, usedBytes: 0 }, list: [], preset: null, savedTree: false };
  var stateDirty = false;
  async function refreshState() {
    var enabled = enabledList();
    var idx = await readFullIndex();
    var exts = (idx && idx.extensions) || {};
    var list = [], used = 0;
    var names = Object.keys(exts).sort();
    /* 启动一律查 .index.json，不做全目录递归扫描；索引缺失时才按目录重建一次 */
    if (!names.length) {
      var dirs = await fsReaddir(POOL_ROOT + '/extension');
      if (!dirs.length) dirs = await fsReaddir('extension');
      for (var i = 0; i < dirs.length; i++) {
        var d = dirs[i];
        if (d.type !== 'directory' || d.name.charAt(0) === '.') continue;
        var agg = await dirAggregate((await fsStat(poolPath(d.name))) ? poolPath(d.name) : 'extension/' + d.name);
        if (!agg.hasEntry && !agg.files) continue;
        exts[d.name] = { name: d.name, files: agg.files, bytes: agg.bytes, origBytes: agg.bytes,
          entries: {}, source: '本机重建', version: '1.0', status: 'active', installedAt: Date.now(), enabled: true };
        names.push(d.name);
      }
      if (names.length) await writeFullIndex(idx);
    }
    names.sort();
    for (var j = 0; j < names.length; j++) {
      var nm = names[j], e = exts[nm] || {};
      var item = { name: nm, bytes: Number(e.bytes) || 0, files: Number(e.files) || 0,
        enabled: enabled.indexOf(nm) >= 0, active: (perf.activation && perf.activation.extWhitelist || names).indexOf(nm) >= 0 };
      list.push(item);
      used += item.bytes;
    }
    cache.list = list;
    cache.status = {
      installed: list.length,
      enabled: list.filter(function (x) { return x.enabled; }).length,
      usedBytes: used,
      fromIndex: true
    };
    await readActivation();
    stateDirty = false;
    emit('state', cache);
  }
  function scheduleRefresh() {
    if (stateDirty) return;
    stateDirty = true;
    refreshState().catch(function () { stateDirty = false; });
  }

  /* ======================= 选中来源 / 探测 ======================= */
  var ctx = { zip: null, nested: null, extraZips: [], prefix: '', items: [], preset: null, name: '', busy: false, cancel: false };

  function pickFiles(accept) {
    return new Promise(function (resolve) {
      var inp = document.createElement('input');
      inp.type = 'file';
      inp.multiple = true;
      if (accept) inp.accept = accept;
      inp.style.cssText = 'position:fixed;left:-9999px;top:0;width:1px;height:1px;opacity:0';
      document.body.appendChild(inp);
      var done = false;
      function finish(files) { if (done) return; done = true; try { inp.remove(); } catch (e) {} resolve(files); }
      inp.addEventListener('change', function () { finish(Array.prototype.slice.call(inp.files || [])); });
      inp.addEventListener('cancel', function () { finish([]); });
      setTimeout(function () { if (!done) { /* 若用户取消且无事件，延迟释放 */ } }, 60000);
      inp.click();
    });
  }

  async function probeFile(file) {
    var src = { name: file.name, source: blobSource(file) };
    var pkg = await openPackage(src);
    var zips = [pkg.nested, pkg.outer].filter(Boolean);
    ctx.extraZips = zips;
    var scanZip = pkg.nested || pkg.outer;
    var pre = scanExtension(scanZip);
    if (!pre.hasExtension && scanZip !== pkg.outer) pre = scanExtension(pkg.outer);
    var installed = installedNamesFromCache();
    var items = pre.items.map(function (it) {
      return { name: it.name, bytes: it.bytes, files: it.files, hasEntry: !!it.hasEntry, installed: installed.indexOf(it.name) >= 0 };
    });
    ctx.zip = scanZip;
    ctx.prefix = pre.prefix || '';
    ctx.items = items;
    ctx.multi = null;
    ctx.name = file.name || '';
    ctx.preset = findPresetInZips(zips);
    return { hasExtensionSection: !!items.length, prefix: ctx.prefix, items: items, preset: cache.preset || null };
  }

  async function chooseAndProbe(kind) {
    if (ctx.busy) { fail('正在导入中，请先等待完成或取消'); return; }
    var accept;
    if (kind === 'preset') accept = '.json,.txt,.noname_data,.noname-preset,text/plain,application/json';
    else if (kind === 'dir') accept = '.zip,.apk,application/zip,application/vnd.android.package-archive';
    else accept = '.zip,.apk,.txt,application/zip,application/vnd.android.package-archive,text/plain';
    var files = await pickFiles(accept);
    if (!files.length) return;
    var presets = [], packages = [];
    files.forEach(function (f) {
      if (isPresetName(f.name) || (/\.txt$/i.test(String(f.name || '')) && f.size < 16 * 1024 * 1024)
          || (kind === 'preset' && /\.json$/i.test(f.name))) presets.push(f);
      else if (kind === 'preset' && !/\.(zip|apk)$/i.test(f.name)) presets.push(f);
      else packages.push(f);
    });
    for (var pi = 0; pi < presets.length; pi++) {
      try { await applyPresetFromBlob(presets[pi]); } catch (e) { fail('设置预设读取失败：' + errMsg(e)); }
    }
    if (!packages.length) {
      if (presets.length) scheduleRefresh();
      return;
    }
    try {
      if (packages.length === 1) {
        var pr = await probeFile(packages[0]);
        emit('probe', pr);
        return;
      }
      /* 多选：逐个探测合并展示，安装时按勾选名回溯来源 */
      var all = [], prefixes = {}, multi = [];
      for (var i = 0; i < packages.length; i++) {
        var f = packages[i];
        var pkg = await openPackage({ name: f.name, source: blobSource(f) });
        var zips = [pkg.nested, pkg.outer].filter(Boolean);
        var scanZip = pkg.nested || pkg.outer;
        var pre2 = scanExtension(scanZip);
        var inst = installedNamesFromCache();
        pre2.items.forEach(function (it) {
          all.push({ name: it.name, bytes: it.bytes, files: it.files, hasEntry: !!it.hasEntry, installed: inst.indexOf(it.name) >= 0, _file: f, _prefix: it.prefix || '', _zip: scanZip });
        });
        multi.push({ name: f.name, source: blobSource(f), pkg: pkg, zips: zips });
        prefixes[pre2.prefix || ''] = true;
      }
      ctx.multi = multi;
      ctx.items = all;
      ctx.prefix = Object.keys(prefixes)[0] || '';
      emit('probe', { hasExtensionSection: all.length > 0, prefix: ctx.prefix, items: all, preset: cache.preset || null });
    } catch (e) {
      fail('探测失败：' + errMsg(e));
    }
  }

  /* ======================= 设置预设合入 ======================= */
  function parseMaybe(v) {
    if (typeof v !== 'string') return v;
    try { return JSON.parse(v); } catch (e) { return v; }
  }
  function isKeybindKey(k) {
    if (k === 'key' || k === 'noname_inited') return false;
    var low = String(k).toLowerCase();
    return low.indexOf('keybind') >= 0 || low.indexOf('keymap') >= 0 || low.indexOf('hotkey') >= 0
      || low.indexOf('keyboard') >= 0 || /_key$/.test(low) || low.indexOf('键位') >= 0 || low.indexOf('快捷键') >= 0;
  }
  async function applyPresetText(text, mode) {
    var obj = decodePresetObj(text);
    if (!obj || typeof obj !== 'object') throw new Error('设置预设根节点不是对象');
    var flat = {};
    if (obj.config && typeof obj.config === 'object' && obj.data && typeof obj.data === 'object') {
      Object.keys(obj.config).forEach(function (k) {
        var key = k.indexOf('noname_0.9_') === 0 ? k : 'noname_0.9_' + k;
        flat[key] = typeof obj.config[k] === 'string' ? obj.config[k] : JSON.stringify(obj.config[k]);
      });
    } else {
      Object.keys(obj).forEach(function (k) {
        flat[k] = typeof obj[k] === 'string' ? obj[k] : JSON.stringify(obj[k]);
      });
    }
    var en = engine();
    if (!en.game || typeof en.game.saveConfig !== 'function') throw new Error('引擎尚未就绪，无法合入设置预设');
    var keys = 0, keybinds = 0, exts = 0;
    var installedSet = {};
    installedNamesFromCache().forEach(function (n) { installedSet[n] = true; });
    var countKey = function (ck) { keys++; if (isKeybindKey(ck)) keybinds++; };
    var curCfg = (en.lib && en.lib.config) || {};
    var shouldWrite = function (ck) {
      if (mode !== 'merge') return true;
      var v = curCfg[ck];
      return v === undefined || v === null || v === '' || v === false;
    };
    Object.keys(flat).forEach(function (k) {
      if (k === 'noname_0.9_config' || k === 'config') {
        var cfg = parseMaybe(flat[k]);
        if (cfg && typeof cfg === 'object') {
          Object.keys(cfg).forEach(function (ck) {
            if (ck === 'extensions') {
              var arr = cfg[ck];
              if (Array.isArray(arr)) {
                var keep = arr.filter(function (n) { return installedSet[String(n)] || enabledList().indexOf(String(n)) >= 0; });
                if (keep.length) { saveExtensions(Array.from(new Set(enabledList().concat(keep)))); exts = keep.length; }
              }
              return;
            }
            if (ck === 'key' || ck === 'noname_inited') return;
            if (!shouldWrite(ck)) return;
            try { en.game.saveConfig(ck, cfg[ck]); countKey(ck); } catch (e) {}
          });
        }
        return;
      }
      if (k.indexOf('noname_0.9_') === 0) {
        var ck2 = k.slice('noname_0.9_'.length);
        if (ck2 === 'key' || ck2 === 'noname_inited') return;
        if (!shouldWrite(ck2)) return;
        try { en.game.saveConfig(ck2, parseMaybe(flat[k])); countKey(ck2); } catch (e) {}
      }
    });
    cache.preset = { keys: keys, keybindCount: keybinds, extensions: exts };
    emit('preset', { keyCount: keys, keybindCount: keybinds, extensions: exts });
  }
  async function applyPresetFromBlob(blob) {
    if (blob.size > 16 * 1024 * 1024) throw new Error('设置预设超过 16 MB 上限');
    var text = await blob.text();
    await applyPresetText(text);
  }
  async function applyPresetFromEntry(zip, entry, mode) {
    if (entry.usize > 16 * 1024 * 1024) throw new Error('设置预设超过 16 MB 上限');
    var bytes = await zip.read(entry);
    await applyPresetText(utf8dec(bytes), mode);
  }

  /* ======================= 安装 ======================= */
  function safeRel(rel) {
    rel = String(rel || '').replace(/\\/g, '/');
    if (!rel || rel.charAt(0) === '/' || rel.indexOf('..') >= 0) return null;
    return rel;
  }
  async function extractExtension(zip, prefix, name, prog) {
    var base = (prefix || '') + 'extension/' + name + '/';
    var entries = zip.entries.filter(function (e) { return !e.isDir && e.name.indexOf(base) === 0 && e.name.length > base.length; });
    if (!entries.length) throw new Error('来源中找不到扩展目录：' + name);
    for (var i = 0; i < entries.length; i++) {
      if (ctx.cancel) throw new Error('用户已取消导入');
      var e = entries[i];
      var rel = safeRel(e.name.slice(base.length));
      if (!rel) continue;
      var dest = 'extension/' + name + '/' + rel;
      var bytes = await zip.read(e);
      await fsMkdir(dest.slice(0, dest.lastIndexOf('/')));
      await fsWrite(dest, bytes);
      prog.done += e.usize || bytes.length;
      prog.files++;
      if (prog.onStep) prog.onStep();
    }
    return entries.length;
  }
  function registerExtension(name) {
    if (!name) return;
    var arr = enabledList();
    if (arr.indexOf(name) < 0) arr.push(name);
    saveExtensions(arr);
    var en = engine();
    try { if (en.game && typeof en.game.saveConfig === 'function') en.game.saveConfig('extension_' + name + '_enable', true); } catch (e) {}
  }

  async function doInstall(namesCsv) {
    var names = String(namesCsv || '').split(',').map(function (s) { return s.trim(); }).filter(Boolean);
    if (!names.length) { fail('请先勾选至少一个扩展'); return; }
    if (ctx.busy) { fail('正在导入中，请稍候'); return; }
    ctx.busy = true; ctx.cancel = false;
    try {
      var plan = [];
      if (ctx.multi && ctx.multi.length) {
        names.forEach(function (nm) {
          for (var i = 0; i < ctx.multi.length; i++) {
            var m = ctx.multi[i];
            var z = m.pkg.nested || m.pkg.outer;
            var pre = scanExtension(z);
            var hit = pre.items.filter(function (x) { return x.name === nm; })[0];
            if (hit) { plan.push({ name: nm, zip: z, prefix: hit.prefix || pre.prefix || '' }); return; }
            if (!m.pkg.nested) {
              var pre3 = scanExtension(m.pkg.outer);
              var hit3 = pre3.items.filter(function (x) { return x.name === nm; })[0];
              if (hit3) plan.push({ name: nm, zip: m.pkg.outer, prefix: hit3.prefix || pre3.prefix || '' });
            }
          }
        });
      } else {
        if (!ctx.zip) { fail('请先在上方选择扩展包（ZIP / 懒人包 APK）'); return; }
        names.forEach(function (nm) {
          plan.push({ name: nm, zip: ctx.zip, prefix: ctx.prefix || '' });
        });
      }
      if (!plan.length) { fail('勾选的扩展不在当前来源中，请重新选择来源'); return; }
      var total = 0;
      plan.forEach(function (p) {
        var it = ctx.items.filter(function (x) { return x.name === p.name; })[0];
        total += it ? (it.bytes || 0) : 0;
      });
      emit('progress', { name: plan[0].name, done: 0, total: total, files: 0 });
      var prog = {
        done: 0, files: 0,
        onStep: function () {
          if (prog._last && Date.now() - prog._last < 120) return;
          prog._last = Date.now();
          emit('progress', { name: plan[0].name, done: prog.done, total: total, files: prog.files });
        }
      };
      for (var i = 0; i < plan.length; i++) {
        if (ctx.cancel) throw new Error('用户已取消导入');
        emit('progress', { name: plan[i].name, done: prog.done, total: total, files: 0 });
        await extractExtension(plan[i].zip, plan[i].prefix, plan[i].name, prog);
        registerExtension(plan[i].name);
        prog.onStep();
      }
      /* 设置预设（随包附带则自动合入） */
      var presetRec = ctx.preset || findPresetInZips(ctx.extraZips || []);
      var installedAll = names.slice();
      var presetInfo = null;
      if (presetRec) {
        emit('progress', { name: '设置预设', done: prog.done, total: total, files: prog.files });
        try { await applyPresetFromEntry(presetRec.zip, presetRec.entry); presetInfo = cache.preset; } catch (e) { fail('设置预设合入失败：' + errMsg(e)); }
      }
      cache.preset = presetInfo || cache.preset;
      emit('progress', { name: plan[0].name, done: total, total: total, files: prog.files });
      emit('done', { installed: installedAll });
      ctx.busy = false;
      await refreshState();
      setTimeout(function () { reloadEngine(); }, 1400);
    } catch (e) {
      ctx.busy = false;
      fail(errMsg(e));
    }
  }

  function reloadEngine() {
    try {
      var h = P;
      if (h.parent && h.parent !== h && h.parent.game) h = h.parent;
      if (h && h.game && typeof h.game.reload === 'function') { h.game.reload(); return; }
    } catch (e) {}
    try {
      if (P && P.game && typeof P.game.reload === 'function') { P.game.reload(); return; }
    } catch (e) {}
    try { if (P && P.location && typeof P.location.reload === 'function') { P.location.reload(); return; } } catch (e) {}
    try { if (window.location && typeof window.location.reload === 'function') window.location.reload(); } catch (e) {}
  }

  /* ======================= M40 · 多源批量导入（含本体段筛选） =======================
     核心纪律：
       1) 只列、只写 extension/<名>/ 段；game/ character/ mode/ src/ audio/ config /
          image/character/ noname.js index.html 等本体段既不进清单也不落盘；
       2) 按「基础 → 全量 → 更新 → 键位」排序，同名扩展后者覆盖前者，冲突先备份；
       3) 按最终落盘增量预检空间；逐包流式写入 .tmp_<名>/ 后原子改名，失败零残留；
       4) 全程应用私有目录，规避鸿蒙 7 SAF 目录授权。 */
  var BODY_TOP_DIRS = ['game', 'character', 'mode', 'src', 'audio', 'config', 'noname', 'lib', 'editor', 'context', 'test', 'node_modules', 'assets', 'androidmanifest.xml', 'classes.dex', 'resources.arsc'];
  var BODY_TOP_FILES = ['noname.js', 'index.html', 'config.js', 'config.json', 'game.js', 'main.js', 'package.json', 'manifest.json'];
  var BODY_SUB_DIRS = ['image/character/', 'image/card/', 'audio/'];

  function isBodyRel(rel) {
    var r = String(rel || '').replace(/\\/g, '/').replace(/^\/+/, '');
    var parts = r.split('/').filter(Boolean);
    if (!parts.length) return true;
    var top = parts[0].toLowerCase();
    if (!top || top.charAt(0) === '.') return true;
    if (BODY_TOP_DIRS.indexOf(top) >= 0) return true;
    if (parts.length === 1 && BODY_TOP_FILES.indexOf(top) >= 0) return true;
    if (parts.length >= 2 && BODY_SUB_DIRS.indexOf(parts.slice(0, 2).join('/').toLowerCase() + '/') >= 0) return true;
    return false;
  }

  function stripPrefix(name, prefix) {
    var p = String(prefix || '');
    var n = String(name || '').replace(/\\/g, '/');
    if (p && n.indexOf(p) === 0) return n.slice(p.length);
    return n;
  }

  /* 扫描某 ZIP 的 extension/ 段；item 的 files/bytes 只统计过滤后的实际落盘文件 */
  function scanExtensionFiltered(zip, prefix) {
    var groups = new Map(), bodySegs = {};
    var pre = String(prefix || '');
    for (var i = 0; i < zip.entries.length; i++) {
      var e = zip.entries[i];
      if (e.isDir) continue;
      var rel = stripPrefix(e.name, pre);
      var m = /^extension\/([^\/]+)\/(.+)$/.exec(rel);
      if (m) {
        var nm = m[1];
        if (!nm || nm.charAt(0) === '.') continue;
        var inner = m[2];
        var it = groups.get(nm);
        if (!it) { it = { name: nm, bytes: 0, files: 0, skipped: 0, skippedBytes: 0, hasEntry: false, entries: [] }; groups.set(nm, it); }
        if (inner === 'extension.js') it.hasEntry = true;
        if (isBodyRel(inner)) {
          it.skipped++; it.skippedBytes += (e.usize || 0);
          bodySegs['extension/' + nm + '/' + inner.split('/')[0]] = true;
        } else {
          var sr = safeRel(inner);
          if (sr) {
            it.bytes += (e.usize || 0);
            it.files++;
            it.entries.push({ entry: e, rel: sr });
          }
        }
        continue;
      }
      var top = rel.split('/')[0].toLowerCase();
      if (top && isBodyRel(rel)) bodySegs[top] = true;
    }
    var out = [];
    groups.forEach(function (it) {
      it.entries.sort(function (a, b) { return a.entry.localOff - b.entry.localOff; });
      out.push(it);
    });
    out.sort(function (a, b) { return a.name < b.name ? -1 : 1; });
    return { items: out, bodySegments: Object.keys(bodySegs).sort(), hasExtension: out.length > 0 };
  }

  function sourcePriority(name, kind, nestedDecade) {
    var n = String(name || '').toLowerCase();
    if (kind === 'preset' || /无名杀\s*[-－—_ ]\s*数据|noname\s*[-－—_ ]\s*数据|\.noname_data$|\.noname-preset$/.test(n)) return 3;
    if (/更新包|增量|patch|update|3\.05/.test(n)) return 2;
    if (/30g|带皮肤语音|全量|资源|29g|29\.0|完整包|皮肤包|最后导入/.test(n)) return 1;
    if (/\.apk$/i.test(n) || nestedDecade || /懒人包|decade/.test(n)) return 0;
    return 1;
  }
  function priorityLabel(p) {
    return ['基础扩展包', '全量资源包', '增量更新包', '键位与设置预设'][p] || '扩展来源';
  }

  var batch = {
    sources: [], nextId: 1, busy: false, cancel: false,
    results: [], indexEntries: {}, freeBytes: null, freeKnown: false,
    presetMode: 'merge', presetConflictKeys: 0,
    startedAt: 0, report: { sources: 0, files: 0, dedupHits: 0, bodySkipped: 0, bytes: 0, elapsedMs: 0 }
  };

  /* ======================= M37 · 数据地基（清单 / 激活 / 挂载） =======================
     全量资源库只落应用私有目录 geweisha_pool/extension/<名>/；内核可见的 extension/
     通过 .index.json + activation.json 清单挂载暴露，启动查表，禁止递归扫描。
     全部仅壳层实现，不修改任何上游内核源文件。 */
  var POOL_ROOT = 'geweisha_pool';
  var INDEX_PATH = 'extension/.index.json';
  var ACTIVATION_PATH = 'extension/activation.json';
  var ASSETINFO_PATH = 'extension/assetInfo.json';
  var GOVERNANCE_LOG = 'extension/.governance.log';
  var KERNEL_VERSION = '1.11.7';
  var TIERS = {
    original: { label: '原画质', maxBytes: 34359738368, lruBytes: 536870912, virtualize: false, skinPolicy: 'original', desc: '全量 30G 原画质，不做转码，受 WebView 位图内存上限约束' },
    balanced: { label: '均衡', maxBytes: 5368709120, lruBytes: 268435456, virtualize: true, skinPolicy: 'static', desc: '静态皮肤 + 压缩图，虚拟将池 + 256MB 图片 LRU' },
    smooth:   { label: '流畅', maxBytes: 3221225472, lruBytes: 134217728, virtualize: true, skinPolicy: 'auto', desc: '常用牌池 1~3G，紧凑 LRU + 可视区头像渲染' }
  };
  var perf = { tier: 'original', activation: null, cacheHits: 0, cacheMisses: 0, cacheEvictions: 0,
               dedupRate: 0, governance: { enabled: false, savedBytes: 0, converted: 0, failed: 0, deduped: 0,
                 audioNote: '音频不转码：WebView 无原生音频编码器，仅做 SHA256 去重与索引，不静默转码',
                 backupDir: 'geweisha_pool/.bak_governance/' },
               bootMs: 0, lastImport: null };

  async function readJsonFile(path) {
    try {
      var r = await fs().readFile({ path: normPath(path), directory: DIRECTORY });
      var o = JSON.parse(utf8dec(toBytes(r && r.data ? r.data : '')));
      return o && typeof o === 'object' ? o : null;
    } catch (e) { return null; }
  }
  async function writeJsonAtomic(path, obj) {
    var tmp = path + '.tmp_' + Date.now();
    await fsWrite(tmp, utf8enc(JSON.stringify(obj, null, 2)));
    try { await fsRename(tmp, path); }
    catch (e) { await fsRemove(path); await fsRename(tmp, path); }
  }
  function poolPath(extName, rel) {
    return POOL_ROOT + '/extension/' + extName + (rel ? '/' + rel : '');
  }
  function assetType(rel) {
    var n = String(rel || '').toLowerCase();
    if (/\.js$|\.ts$|\.json$|\.css$/.test(n)) return '代码';
    if (/(skin|动态|dynamic|animate|spine|effect|particle)/.test(n) && /\.(png|webp|gif|apng|json|atlas)$/.test(n)) return '动态皮肤';
    if (/\.(png|jpe?g|webp|gif|bmp|svg|apng)$/.test(n)) return '图片';
    if (/\.(mp3|ogg|wav|m4a|aac|flac|opus)$/.test(n)) return '音频';
    return '其他';
  }
  function versionOfSource(name) {
    var m = /(\d{4}[.\-]\d{1,2}[.\-]\d{1,2}|v?\d+\.\d+(?:\.\d+)?)/i.exec(String(name || ''));
    return m ? m[1] : '1.0';
  }
  async function sha256Hex(bytes) {
    if (P && P.crypto && P.crypto.subtle && P.crypto.subtle.digest) {
      try {
        var buf = await P.crypto.subtle.digest('SHA-256', bytes);
        return hexOf(new Uint8Array(buf));
      } catch (e) {}
    }
    return hexOf(await extDigestStep(new Uint8Array(32), '', toBytes(bytes)));
  }
  async function readFullIndex() {
    var o = await readJsonFile(INDEX_PATH);
    if (!o || typeof o !== 'object') return { indexVersion: 2, kernel: KERNEL_VERSION, extensions: {} };
    if (!o.extensions || typeof o.extensions !== 'object') {
      /* 兼容 M40 扁平索引：原位升级为 v2 */
      var exts = {};
      Object.keys(o).forEach(function (k) {
        if (o[k] && typeof o[k] === 'object' && o[k].name) exts[k] = o[k];
      });
      return { indexVersion: 2, kernel: KERNEL_VERSION, extensions: exts };
    }
    return o;
  }
  async function writeFullIndex(idx) {
    idx.indexVersion = 2;
    idx.kernel = KERNEL_VERSION;
    idx.updatedAt = Date.now();
    await writeJsonAtomic(INDEX_PATH, idx);
    emit('perfStatus', perfStatusSync(idx));
  }
  function activeExtentNames(idx, act) {
    if (act && Array.isArray(act.extWhitelist)) return act.extWhitelist.slice();
    return Object.keys((idx && idx.extensions) || {});
  }
  async function readActivation() {
    var a = await readJsonFile(ACTIVATION_PATH);
    var idx = await readFullIndex();
    var allNames = Object.keys(idx.extensions || {});
    var tier = a && TIERS[a.tier] ? a.tier : 'original';
    var cfg = TIERS[tier];
    /* 档位白名单：原画质/均衡=全部；流畅=按体积与常用牌池优先，上限约 3G */
    var white = a && Array.isArray(actWhitelistOf(a)) ? actWhitelistOf(a) : null;
    if (!white) {
      if (tier === 'smooth') {
        var ranked = allNames.map(function (nm) {
          var e = idx.extensions[nm] || {};
          var common = /^(core|standard|legal|key|ui|skin|decadeui|夜雨|基础|常用)/i.test(nm);
          return { name: nm, bytes: Number(e.bytes) || 0, common: common ? 0 : 1 };
        }).sort(function (x, y) { return x.common - y.common || x.bytes - y.bytes; });
        white = []; var used = 0;
        for (var i = 0; i < ranked.length; i++) {
          if (white.length && used + ranked[i].bytes > cfg.maxBytes) break;
          white.push(ranked[i].name); used += ranked[i].bytes;
        }
        if (!white.length && allNames.length) white = [allNames[0]];
      } else white = allNames.slice();
    }
    var act = {
      version: 1, tier: tier, kernel: KERNEL_VERSION, updatedAt: a ? a.updatedAt : Date.now(),
      extWhitelist: white, maxBytes: cfg.maxBytes, lruBytes: cfg.lruBytes,
      virtualize: cfg.virtualize, skinPolicy: cfg.skinPolicy,
      mountRoot: POOL_ROOT + '/extension', indexVersion: 2
    };
    perf.tier = tier;
    perf.activation = act;
    try {
      if (rt() && typeof rt().applyActivation === 'function') {
        rt().applyActivation(act, idx);
      }
    } catch (e) {}
    emit('perfStatus', perfStatusSync(idx));
    return act;
  }
  function actWhitelistOf(a) { return a && a.extWhitelist; }
  async function applyTier(tier) {
    if (!TIERS[tier]) throw new Error('未知画质档位：' + tier);
    var idx = await readFullIndex();
    var white;
    if (tier === 'smooth') {
      var ranked = Object.keys(idx.extensions || {}).map(function (nm) {
        var e = idx.extensions[nm] || {};
        var common = /^(core|standard|legal|key|ui|skin|decadeui|夜雨|基础|常用)/i.test(nm);
        return { name: nm, bytes: Number(e.bytes) || 0, common: common ? 0 : 1 };
      }).sort(function (x, y) { return x.common - y.common || x.bytes - y.bytes; });
      white = []; var used = 0;
      for (var i = 0; i < ranked.length; i++) {
        if (white.length && used + ranked[i].bytes > TIERS[tier].maxBytes) break;
        white.push(ranked[i].name); used += ranked[i].bytes;
      }
    } else white = Object.keys(idx.extensions || {});
    var act = {
      version: 1, tier: tier, kernel: KERNEL_VERSION, updatedAt: Date.now(),
      extWhitelist: white, maxBytes: TIERS[tier].maxBytes, lruBytes: TIERS[tier].lruBytes,
      virtualize: TIERS[tier].virtualize, skinPolicy: TIERS[tier].skinPolicy,
      mountRoot: POOL_ROOT + '/extension', indexVersion: 2
    };
    await writeJsonAtomic(ACTIVATION_PATH, act);
    /* 档位切换只改 activation.json 与挂载，不搬原文件、不重复导入 */
    try {
      if (rt() && typeof rt().applyActivation === 'function') {
        rt().applyActivation(act, idx);
      }
    } catch (e) {}
    emit('perfTier', { tier: tier, label: TIERS[tier].label, whitelist: white, activation: act });
    emit('perfStatus', perfStatusSync(idx));
    return act;
  }
  /* F2：把空闲预取条数与已解码 LRU 上限改为用户可配置（持久化在 activation.json） */
  async function applyPerfConfig(cfg) {
    var o = {};
    try { o = typeof cfg === 'string' ? JSON.parse(cfg) : (cfg || {}); } catch (e) { throw new Error('配置不是合法 JSON'); }
    var act = await readActivation();
    if (!act) act = { version: 1, tier: perf.tier, kernel: KERNEL_VERSION,
      extWhitelist: enabledList(), maxBytes: TIERS[perf.tier].maxBytes,
      lruBytes: TIERS[perf.tier].lruBytes, virtualize: TIERS[perf.tier].virtualize,
      skinPolicy: TIERS[perf.tier].skinPolicy, mountRoot: POOL_ROOT + '/extension', indexVersion: 2 };
    if (o.idleWarmLimit != null) {
      var n = Math.max(0, Math.min(200, Math.round(Number(o.idleWarmLimit))));
      act.idleWarmLimit = isFinite(n) ? n : 24;
    }
    if (o.lruBytes != null) {
      var v = Number(o.lruBytes);
      if (o.lruMB != null) v = Number(o.lruMB) * 1024 * 1024;
      if (!isFinite(v) || v <= 0) throw new Error('LRU 上限无效');
      act.lruBytes = Math.max(64 * 1024 * 1024, Math.min(1024 * 1024 * 1024, Math.round(v)));
    }
    if (o.autoDowngrade != null) act.autoDowngrade = !!o.autoDowngrade;
    act.updatedAt = Date.now();
    await writeJsonAtomic(ACTIVATION_PATH, act);
    try {
      if (rt() && typeof rt().applyActivation === 'function') rt().applyActivation(act, await readFullIndex());
    } catch (e) {}
    emit('perfStatus', perfStatusSync());
    return act;
  }
  function perfStatusSync(idx) {
    idx = idx || null;
    var exts = (idx && idx.extensions) || {};
    var names = Object.keys(exts);
    var bytes = 0, files = 0, totalOrig = 0, deduped = 0;
    for (var i = 0; i < names.length; i++) {
      var e = exts[names[i]] || {};
      bytes += Number(e.bytes) || 0;
      files += Number(e.files) || 0;
      totalOrig += Number(e.origBytes != null ? e.origBytes : e.bytes) || 0;
      deduped += Number(e.dedupHits) || 0;
    }
    var hit = perf.cacheHits + perf.cacheMisses;
    return {
      kernel: KERNEL_VERSION, tier: perf.tier, tierLabel: TIERS[perf.tier].label,
      tiers: Object.keys(TIERS).map(function (k) {
        return { key: k, label: TIERS[k].label, desc: TIERS[k].desc, maxBytes: TIERS[k].maxBytes, lruBytes: TIERS[k].lruBytes };
      }),
      installed: names.length, enabled: enabledList().length,
      activeExts: (perf.activation && perf.activation.extWhitelist || names).length,
      indexFiles: files, indexVersion: 2,
      diskBytes: bytes, originalBytes: totalOrig,
      dedupedFiles: deduped, dedupRate: totalOrig > 0 ? Math.max(0, 1 - bytes / totalOrig) : perf.dedupRate,
      cacheHits: perf.cacheHits, cacheMisses: perf.cacheMisses, cacheEvictions: perf.cacheEvictions,
      cacheHitRate: hit > 0 ? perf.cacheHits / hit : 0,
      governance: perf.governance, lastImport: perf.lastImport,
      activation: perf.activation, poolRoot: POOL_ROOT,
      sw: (rt() && rt().swStatus) ? rt().swStatus() : null,
      device: (rt() && rt().deviceMetrics) ? rt().deviceMetrics() : null,
      preload: (rt() && rt().preloadStats) ? rt().preloadStats() : null,
      migrate: migrateSummary(),
      note: '全量动态皮肤原画质无法承诺达到官方 1.3G 的冷启动速度；这是 WebView 位图内存与 DOM 架构的硬上限，非调参问题。'
    };
  }
  async function perfStatus() {
    /* M43 修复：perfStatus → readActivation → rt().applyActivation → detectKernel
       → extPerfStatus 重入链路的防重复闸门（与 runtime detectKernel 侧双保险） */
    if (perf._busy) return JSON.stringify(perfStatusSync());
    perf._busy = true;
    try {
      var idx = await readFullIndex();
      await readActivation();
      return JSON.stringify(perfStatusSync(idx));
    } finally { perf._busy = false; }
  }

  function sourceById(id) {
    for (var i = 0; i < batch.sources.length; i++) if (batch.sources[i].id === id) return batch.sources[i];
    return null;
  }
  function orderedSources() {
    return batch.sources.slice().sort(function (a, b) {
      if (a.priority !== b.priority) return a.priority - b.priority;
      return a.order - b.order;
    });
  }

  async function fsFreeSpace() {
    try {
      if (fs() && typeof fs().getFreeSpace === 'function') {
        var r = await fs().getFreeSpace({ directory: DIRECTORY });
        var v = Number(r && (r.free != null ? r.free : r.bytes));
        if (isFinite(v) && v >= 0) { batch.freeBytes = v; batch.freeKnown = true; return v; }
      }
    } catch (e) {}
    try {
      if (navigator.storage && navigator.storage.estimate) {
        var est = await navigator.storage.estimate();
        if (est && est.quota) {
          var v2 = Math.max(0, Number(est.quota) - Number(est.usage || 0));
          batch.freeBytes = v2; batch.freeKnown = true; return v2;
        }
      }
    } catch (e) {}
    batch.freeBytes = null; batch.freeKnown = false; return null;
  }
  async function fsRename(from, to) {
    await fs().rename({ from: normPath(from), to: normPath(to), directory: DIRECTORY });
  }
  async function readIndexJson() {
    try {
      var r = await fs().readFile({ path: 'extension/.index.json', directory: DIRECTORY });
      var o = JSON.parse(utf8dec(toBytes(r && r.data ? r.data : '')));
      return o && typeof o === 'object' ? o : {};
    } catch (e) { return {}; }
  }
  async function writeIndexJson() {
    var idx = await readFullIndex();
    Object.keys(batch.indexEntries).forEach(function (k) { idx.extensions[k] = batch.indexEntries[k]; });
    await writeFullIndex(idx);
  }
  async function extDigestStep(prev, rel, bytes) {
    var acc = new Uint8Array(prev.length + rel.length + 1 + bytes.length);
    acc.set(prev, 0);
    for (var i = 0; i < rel.length; i++) acc[prev.length + i] = rel.charCodeAt(i) & 0xff;
    acc[prev.length + rel.length] = 0;
    acc.set(bytes, prev.length + rel.length + 1);
    if (P && P.crypto && P.crypto.subtle && P.crypto.subtle.digest) {
      var buf = await P.crypto.subtle.digest('SHA-256', acc);
      return new Uint8Array(buf);
    }
    var h = 2166136261;
    for (var j = 0; j < acc.length; j++) { h ^= acc[j]; h = Math.imul(h, 16777619) >>> 0; }
    var out = new Uint8Array(32);
    for (var k = 0; k < 8; k++) out[k] = (h >>> (k * 4)) & 0xff;
    return out;
  }
  function hexOf(u8) {
    var s = '';
    for (var i = 0; i < u8.length; i++) s += ('0' + u8[i].toString(16)).slice(-2);
    return s;
  }

  /* 宽容解析键位/设置预设：JSON 对象 → base64(JSON) → key=value / key: value 纯文本
     覆盖 .noname_data / .noname-preset 与夜雨等整合包附带的 keydata.txt */
  function decodePresetObj(text) {
    if (!text) throw new Error('设置预设为空');
    if (text.charCodeAt(0) === 0xFEFF) text = text.slice(1);
    text = text.trim();
    if (!text) throw new Error('设置预设为空');
    if (text.charAt(0) === '{') {
      try { var o = JSON.parse(text); if (o && typeof o === 'object') return o; } catch (e) {}
    }
    try {
      var clean = text.replace(/\s+/g, '');
      var bin = atob(clean);
      var bytes = new Uint8Array(bin.length);
      for (var i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
      var s = utf8dec(bytes).trim();
      if (s.charAt(0) === '{') {
        var o2 = JSON.parse(s);
        if (o2 && typeof o2 === 'object') return o2;
      }
    } catch (e) {}
    var flat = {}, lines = text.split(/\r?\n/), hit = 0;
    for (var j = 0; j < lines.length; j++) {
      var ln = lines[j].trim();
      if (!ln || ln.charAt(0) === '#' || ln.charAt(0) === ';') continue;
      var eq = ln.search(/[=:]/);
      if (eq <= 0) continue;
      var k = ln.slice(0, eq).trim(), v = ln.slice(eq + 1).trim();
      if (!k) continue;
      flat[k] = v; hit++;
    }
    if (hit) return flat;
    throw new Error('设置预设格式未识别（既非 JSON / base64，也非 key=value 文本）');
  }
  function parsePresetObject(text) {
    var obj = decodePresetObj(text);
    if (!obj || typeof obj !== 'object') throw new Error('设置预设根节点不是对象');
    var flat = {};
    if (obj.config && typeof obj.config === 'object' && obj.data && typeof obj.data === 'object') {
      Object.keys(obj.config).forEach(function (k) {
        var key = k.indexOf('noname_0.9_') === 0 ? k : 'noname_0.9_' + k;
        flat[key] = typeof obj.config[k] === 'string' ? obj.config[k] : JSON.stringify(obj.config[k]);
      });
    } else {
      Object.keys(obj).forEach(function (k) {
        flat[k] = typeof obj[k] === 'string' ? obj[k] : JSON.stringify(obj[k]);
      });
    }
    var keys = 0, keybinds = 0, conflicts = 0;
    var cfg = P && P.lib && P.lib.config ? P.lib.config : {};
    Object.keys(flat).forEach(function (k) {
      var ck = k.indexOf('noname_0.9_') === 0 ? k.slice('noname_0.9_'.length) : k;
      if (ck === 'key' || ck === 'noname_inited') return;
      var targets = ck === 'config' || ck === 'noname_0.9_config'
        ? (function () { try { var o = parseMaybe(flat[k]); return o && typeof o === 'object' ? Object.keys(o) : []; } catch (e) { return []; } })()
        : [ck];
      targets.forEach(function (t) {
        if (t === 'key' || t === 'noname_inited' || t === 'extensions') return;
        keys++;
        if (isKeybindKey(t)) keybinds++;
        if (cfg[t] !== undefined && cfg[t] !== null && cfg[t] !== '' && cfg[t] !== false) conflicts++;
      });
    });
    return { flat: flat, keys: keys, keybinds: keybinds, conflicts: conflicts };
  }

  async function registerBatchSource(file, kind) {
    var id = 'S' + (batch.nextId++);
    var rec = {
      id: id, name: file.name || '未命名来源', kind: kind,
      size: Number(file.size) || 0, order: batch.sources.length,
      status: 'parsing', items: [], bodySegments: [], bodySkipped: false,
      hasExtension: false, preset: null, error: '', zip: null, prefix: '',
      nestedDecade: false, coverage: [], skippedReasons: []
    };
    batch.sources.push(rec);
    emit('batchChange', batchSummary());
    try {
      if (kind === 'preset' || isPresetName(rec.name) || (/\.txt$/i.test(String(rec.name || '')) && file.size < 16 * 1024 * 1024)) {
        if (file.size > 16 * 1024 * 1024) throw new Error('设置预设超过 16 MB 上限');
        var txt = await file.text();
        var parsed = parsePresetObject(txt);
        rec.kind = 'preset';
        rec.preset = { text: txt, keys: parsed.keys, keybinds: parsed.keybinds, conflicts: parsed.conflicts };
        rec.items = [{ key: 'preset', name: '键位与设置预设', files: 1, bytes: txt.length, hasEntry: true, checked: true, autoMerge: true, coveredBy: '' }];
        rec.hasExtension = true;
        rec.status = 'ready';
        batch.presetConflictKeys = Math.max(batch.presetConflictKeys, parsed.conflicts);
      } else {
        var src = { name: rec.name, source: blobSource(file) };
        var pkg = await openPackage(src);
        rec.nestedDecade = !!(pkg.nestedEntry && /noname-decade\.zip$/i.test(pkg.nestedEntry.name));
        var zips = [pkg.nested, pkg.outer].filter(Boolean);
        var scanZip = pkg.nested || pkg.outer;
        var pre = scanExtensionFiltered(scanZip, '');
        if (!pre.hasExtension && scanZip !== pkg.outer) pre = scanExtensionFiltered(pkg.outer, '');
        var inst = installedNamesFromCache();
        rec.zip = scanZip;
        rec.prefix = '';
        rec.bodySegments = pre.bodySegments;
        rec.bodySkipped = pre.bodySegments.length > 0;
        rec.hasExtension = pre.hasExtension;
        rec.items = pre.items.map(function (it) {
          return {
            key: 'ext:' + it.name, name: it.name, files: it.files, bytes: it.bytes,
            skipped: it.skipped, skippedBytes: it.skippedBytes,
            hasEntry: !!it.hasEntry, checked: true, autoMerge: false,
            installed: inst.indexOf(it.name) >= 0, coveredBy: '', entries: it.entries
          };
        });
        if (!rec.hasExtension) {
          var pr = findPresetInZips(zips);
          if (pr) {
            var pb = await pr.zip.read(pr.entry);
            var pp = parsePresetObject(utf8dec(pb));
            rec.preset = { zip: pr.zip, entry: pr.entry, text: utf8dec(pb), keys: pp.keys, keybinds: pp.keybinds, conflicts: pp.conflicts };
            rec.items = [{ key: 'preset', name: '键位与设置预设（随包）', files: 1, bytes: pb.length, hasEntry: true, checked: true, autoMerge: true, coveredBy: '' }];
            rec.hasExtension = true;
          }
        }
        rec.priority = sourcePriority(rec.name, kind, rec.nestedDecade);
        if (!rec.hasExtension) {
          rec.status = 'invalid';
          rec.error = '不是无名杀扩展包（未发现 extension/<名>/extension.js）';
        } else {
          rec.status = 'ready';
          if (rec.bodySkipped) rec.skippedReasons.push('本体段已跳过，不覆盖官网本体');
        }
      }
      if (rec.priority === undefined) rec.priority = sourcePriority(rec.name, kind, rec.nestedDecade);
    } catch (e) {
      rec.status = 'error'; rec.error = errMsg(e);
    }
    recomputeBatchPlan();
    emit('batchChange', batchSummary());
    return rec;
  }

  function pickDirFiles() {
    return new Promise(function (resolve) {
      var inp = document.createElement('input');
      inp.type = 'file';
      inp.multiple = true;
      inp.webkitdirectory = true;
      inp.directory = true;
      inp.style.cssText = 'position:fixed;left:-9999px;top:0;width:1px;height:1px;opacity:0';
      document.body.appendChild(inp);
      var done = false;
      function finish(files) { if (done) return; done = true; try { inp.remove(); } catch (e) {} resolve(files); }
      inp.addEventListener('change', function () { finish(Array.prototype.slice.call(inp.files || [])); });
      inp.addEventListener('cancel', function () { finish([]); });
      inp.click();
    });
  }

  async function batchAdd(kind) {
    if (batch.busy) { fail('正在批量导入中，请先等待完成或取消'); return; }
    var accept = kind === 'preset'
      ? '.json,.txt,.noname_data,.noname-preset,text/plain,application/json'
      : '.zip,.apk,.obb,.json,.txt,.noname_data,.noname-preset,text/plain,application/zip,application/vnd.android.package-archive';
    var files = kind === 'dir' ? await pickDirFiles() : await pickFiles(accept);
    if (!files.length) return;
    /* 文件夹选择：按 webkitRelativePath 归组 extension/<名>/ */
    if (kind === 'dir') {
      var groups = new Map(), presetFiles = [];
      files.forEach(function (f) {
        var rp = String(f.webkitRelativePath || f.name || '').replace(/\\/g, '/');
        var m = /(^|\/)extension\/([^\/]+)\/(.+)$/.exec(rp);
        if (m) {
          var nm = m[2];
          if (!groups.has(nm)) groups.set(nm, { name: nm, files: [] });
          groups.get(nm).files.push({ entry: { name: m[2] + '/' + m[3], usize: f.size, localOff: 0, method: 0 }, rel: m[3], file: f });
        } else if (isPresetName(f.name) || /\.json$/i.test(f.name)) presetFiles.push(f);
      });
      var dirRec = {
        id: 'S' + (batch.nextId++), name: (files[0].webkitRelativePath || '文件夹').split('/')[0] || '文件夹',
        kind: 'dir', size: files.reduce(function (a, f) { return a + (f.size || 0); }, 0),
        order: batch.sources.length, status: 'parsing', items: [], bodySegments: [],
        bodySkipped: false, hasExtension: false, preset: null, error: '', dirGroups: groups, priority: 1
      };
      batch.sources.push(dirRec);
      var inst = installedNamesFromCache();
      groups.forEach(function (g, nm) {
        var valid = [], skipped = 0, bytes = 0, hasEntry = false;
        g.files.forEach(function (x) {
          if (x.rel === 'extension.js') hasEntry = true;
          if (isBodyRel(x.rel)) { skipped++; return; }
          var sr = safeRel(x.rel);
          if (sr) { valid.push(x); bytes += (x.entry.usize || 0); }
        });
        if (valid.length || hasEntry) {
          dirRec.items.push({ key: 'ext:' + nm, name: nm, files: valid.length, bytes: bytes,
            skipped: skipped, skippedBytes: 0, hasEntry: hasEntry, checked: hasEntry,
            autoMerge: false, installed: inst.indexOf(nm) >= 0, coveredBy: '', entries: valid });
        }
      });
      dirRec.hasExtension = dirRec.items.length > 0;
      dirRec.status = dirRec.hasExtension ? 'ready' : 'invalid';
      dirRec.error = dirRec.hasExtension ? '' : '不是无名杀扩展包（文件夹下未发现 extension/<名>/extension.js）';
      dirRec.bodySkipped = dirRec.items.some(function (x) { return x.skipped > 0; });
      if (dirRec.bodySkipped) dirRec.bodySegments = ['本体段（文件夹内）'];
      for (var pi = 0; pi < presetFiles.length; pi++) {
        var pf = presetFiles[pi];
        try {
          var ptext = await pf.text();
          var pp = parsePresetObject(ptext);
          batch.sources.push({
            id: 'S' + (batch.nextId++), name: pf.name, kind: 'preset', size: pf.size || 0,
            order: batch.sources.length, status: 'ready', items: [{ key: 'preset', name: '键位与设置预设', files: 1,
              bytes: ptext.length, hasEntry: true, checked: true, autoMerge: true, coveredBy: '' }],
            bodySegments: [], bodySkipped: false, hasExtension: true,
            preset: { text: ptext, keys: pp.keys, keybinds: pp.keybinds, conflicts: pp.conflicts }, error: '', priority: 3
          });
        } catch (e) { fail('预设读取失败：' + errMsg(e)); }
      }
      recomputeBatchPlan();
      emit('batchChange', batchSummary());
      return;
    }
    for (var i = 0; i < files.length; i++) {
      await registerBatchSource(files[i], kind === 'preset' ? 'preset' : (/\.apk$/i.test(files[i].name) ? 'apk' : 'zip'));
    }
  }

  function recomputeBatchPlan() {
    var ordered = orderedSources();
    var fileWinners = new Map();
    var emitPlan = {}, bakBytes = 0, seenBytes = new Map();
    var extWinners = {};
    ordered.forEach(function (s) {
      s.coverage = [];
      s.bakBytes = 0;
      (s.items || []).forEach(function (it) { it.coveredBy = ''; });
      if (s.status !== 'ready') return;
      (s.items || []).forEach(function (it) {
        if (!it.checked || it.key === 'preset') return;
        var prevExt = extWinners[it.name];
        if (prevExt) {
          prevExt.item.coveredBy = s.name;
          s.coverage.push({ name: it.name, overwrites: prevExt.source.name });
        }
        extWinners[it.name] = { source: s, item: it };
        (it.entries || []).forEach(function (rec) {
          var usize = rec.entry ? (rec.entry.usize || 0) : (rec.file ? (rec.file.size || 0) : 0);
          var wk = it.name + '/' + rec.rel;
          /* 同名文件在前序包已落盘：后者覆盖前需备份，计入备份增量 */
          if (seenBytes.has(wk)) { bakBytes += seenBytes.get(wk); s.bakBytes += seenBytes.get(wk); }
          seenBytes.set(wk, usize);
          fileWinners.set(wk, { source: s, item: it, name: it.name, rel: rec.rel, rec: rec, usize: usize });
          if (!emitPlan[s.id]) emitPlan[s.id] = [];
          emitPlan[s.id].push({ source: s, item: it, name: it.name, rel: rec.rel, rec: rec, usize: usize });
        });
      });
    });
    var keepBySource = {}, delta = 0;
    fileWinners.forEach(function (v) {
      delta += v.usize;
      if (!keepBySource[v.source.id]) keepBySource[v.source.id] = 0;
      keepBySource[v.source.id] += v.usize;
    });
    Object.keys(emitPlan).forEach(function (k) {
      emitPlan[k].sort(function (a, b) { return a.name < b.name ? -1 : 1; });
    });
    batch.plan = extWinners;
    batch.filePlan = fileWinners;
    batch.emitPlan = emitPlan;
    batch.keepBySource = keepBySource;
    batch.bakBytes = bakBytes;
    batch.deltaBytes = delta + bakBytes;
  }

  function batchSummary() {
    recomputeBatchPlan();
    var ordered = orderedSources();
    var selSources = 0, selItems = 0, presets = 0;
    ordered.forEach(function (s) {
      var n = (s.items || []).filter(function (it) { return it.checked; }).length;
      if (n) selSources++;
      selItems += n;
      if (s.kind === 'preset' || (s.preset && s.items.some(function (it) { return it.checked && it.key === 'preset'; }))) presets++;
    });
    return {
      sources: ordered.map(function (s, idx) {
        return {
          id: s.id, name: s.name, kind: s.kind, size: s.size, order: s.order,
          seq: idx + 1, priority: s.priority === undefined ? sourcePriority(s.name, s.kind, s.nestedDecade) : s.priority,
          priorityLabel: priorityLabel(s.priority === undefined ? sourcePriority(s.name, s.kind, s.nestedDecade) : s.priority),
          status: s.status, error: s.error, bodySkipped: s.bodySkipped,
          bodySegments: s.bodySegments, hasExtension: s.hasExtension,
          coverage: s.coverage || [],
          deltaBytes: (batch.keepBySource && batch.keepBySource[s.id] || 0) + (s.bakBytes || 0),
          items: (s.items || []).map(function (it) {
            return {
              key: it.key, name: it.name, files: it.files, bytes: it.bytes,
              skipped: it.skipped || 0, skippedBytes: it.skippedBytes || 0,
              hasEntry: it.hasEntry, checked: it.checked, autoMerge: it.autoMerge,
              installed: it.installed, coveredBy: it.coveredBy
            };
          })
        };
      }),
      selectedSources: selSources,
      selectedExts: Object.keys(batch.plan).length,
      selectedPresets: presets,
      deltaBytes: batch.deltaBytes,
      freeBytes: batch.freeBytes,
      freeKnown: batch.freeKnown,
      lackBytes: batch.freeKnown && batch.freeBytes != null ? Math.max(0, batch.deltaBytes - batch.freeBytes) : 0,
      presetConflictKeys: batch.presetConflictKeys,
      presetMode: batch.presetMode,
      busy: batch.busy,
      results: batch.results.slice()
    };
  }

  /* 夜雨整包预设：把已添加的来源按四件套顺序排好并全选；若尚未加齐则唤起多选一次选齐 */
  async function batchPreset() {
    if (batch.busy) { fail('正在批量导入中'); return; }
    var kinds = { 0: false, 1: false, 2: false, 3: false };
    batch.sources.forEach(function (s) {
      var p = s.priority === undefined ? sourcePriority(s.name, s.kind, s.nestedDecade) : s.priority;
      if (p >= 0 && p <= 3) kinds[p] = true;
    });
    if (!kinds[0] || !kinds[1] || !kinds[2] || !kinds[3]) {
      emit('batchHint', { message: '请在系统文件选择器中一次勾选夜雨四件套（夜雨手杀懒人包26.12.29.apk / 30G手杀懒人包（带皮肤语音）.zip / 夜雨手杀懒人包更新包26.12.29.zip / 无名杀 - 数据 - by夜雨触花开），添加后将自动按「基础 → 全量 → 更新 → 键位」排好' });
      await batchAdd('all');
    }
    batch.sources.sort(function (a, b) {
      var pa = a.priority === undefined ? sourcePriority(a.name, a.kind, a.nestedDecade) : a.priority;
      var pb = b.priority === undefined ? sourcePriority(b.name, b.kind, b.nestedDecade) : b.priority;
      if (pa !== pb) return pa - pb;
      return a.order - b.order;
    });
    batch.sources.forEach(function (s, i) {
      s.order = i;
      (s.items || []).forEach(function (it) { it.checked = true; });
    });
    recomputeBatchPlan();
    emit('batchChange', batchSummary());
    emit('batchHint', { message: '夜雨整包预设已按「基础 → 全量 → 更新 → 键位」排好并全选，可自由增删勾选' });
  }

  function batchToggle(sourceId, key, on) {
    var s = sourceById(sourceId);
    if (!s) return;
    var hit = null;
    for (var i = 0; i < (s.items || []).length; i++) if (s.items[i].key === key) { hit = s.items[i]; break; }
    if (hit) hit.checked = !!on;
    recomputeBatchPlan();
    emit('batchChange', batchSummary());
  }
  function batchToggleSource(sourceId, on) {
    var s = sourceById(sourceId);
    if (!s) return;
    (s.items || []).forEach(function (it) { if (it.hasEntry) it.checked = !!on; });
    recomputeBatchPlan();
    emit('batchChange', batchSummary());
  }
  function batchRemove(sourceId) {
    batch.sources = batch.sources.filter(function (s) { return s.id !== sourceId; });
    batch.sources.forEach(function (s, i) { s.order = i; });
    recomputeBatchPlan();
    emit('batchChange', batchSummary());
  }
  function batchMove(sourceId, delta) {
    var arr = orderedSources();
    var idx = -1;
    for (var i = 0; i < arr.length; i++) if (arr[i].id === sourceId) { idx = i; break; }
    if (idx < 0) return;
    var to = Math.max(0, Math.min(arr.length - 1, idx + delta));
    if (to === idx) return;
    var moved = arr.splice(idx, 1)[0];
    arr.splice(to, 0, moved);
    arr.forEach(function (s, i) { s.order = i; });
    recomputeBatchPlan();
    emit('batchChange', batchSummary());
  }
  function batchReorder(sourceId, targetId) {
    if (sourceId === targetId) return;
    var arr = orderedSources();
    var fi = -1, ti = -1;
    for (var i = 0; i < arr.length; i++) {
      if (arr[i].id === sourceId) fi = i;
      if (arr[i].id === targetId) ti = i;
    }
    if (fi < 0 || ti < 0) return;
    var moved = arr.splice(fi, 1)[0];
    arr.splice(ti, 0, moved);
    arr.forEach(function (s, i) { s.order = i; });
    recomputeBatchPlan();
    emit('batchChange', batchSummary());
  }

  async function collectRelFiles(root) {
    var out = [];
    async function walk(pre) {
      var es = await fsReaddir(root + (pre ? '/' + pre : ''));
      for (var i = 0; i < es.length; i++) {
        var rel = pre ? pre + '/' + es[i].name : es[i].name;
        if (es[i].type === 'directory') await walk(rel);
        else if (es[i].name.charAt(0) !== '.') out.push(rel);
      }
    }
    await walk('');
    return out;
  }
  /* 文件级冲突合并：前者包独有文件保留，同名文件覆盖前备份到池内 .bak_<名>/（保留首次覆盖前版本） */
  async function commitExtension(name, tmpDir) {
    var dest = poolPath(name), bak = POOL_ROOT + '/.bak_' + name;
    var files = await collectRelFiles(tmpDir);
    if (!(await fsStat(dest))) { await fsRename(tmpDir, dest); return; }
    for (var i = 0; i < files.length; i++) {
      var rel = files[i], dp = dest + '/' + rel, bp = bak + '/' + rel;
      if ((await fsStat(dp)) && !(await fsStat(bp))) {
        var old = await fs().readFile({ path: normPath(dp), directory: DIRECTORY });
        await fsWrite(bp, toBytes(old && old.data ? old.data : ''));
      }
      var neu = await fs().readFile({ path: normPath(tmpDir + '/' + rel), directory: DIRECTORY });
      await fsWrite(dp, toBytes(neu && neu.data ? neu.data : ''));
    }
    await fsRemove(tmpDir);
  }
  async function saveCheckpoint(sourceId, extName, nextIndex, total) {
    await writeJsonAtomic('extension/.import_checkpoint.json', {
      sourceId: sourceId, extName: extName, nextIndex: nextIndex, total: total, at: Date.now()
    });
  }

  async function extractOneSource(s, resumeCp) {
    var todos = (batch.emitPlan && batch.emitPlan[s.id]) || [];
    var st = { id: s.id, name: s.name, status: 'done', installed: [], bytes: 0, error: '', skipped: 0, dedupHits: 0, files: 0, elapsedMs: 0 };
    var t0 = Date.now();
    emit('batchProgress', { phase: '读取中央目录', source: s.name, id: s.id, done: 0, total: todos.length || 1 });
    if (!todos.length) {
      st.status = 'skipped';
      st.error = (s.kind === 'preset' || s.preset)
        ? '键位与设置预设将在最后一步单独合入，无需逐包落盘'
        : '所选扩展的最终版本已由后续包提供，无需重复落盘';
      return st;
    }
    emit('batchProgress', { phase: '剔除本体段', source: s.name, id: s.id, done: 0, total: todos.length, bodySegments: s.bodySegments });
    var idx = await readFullIndex();
    var groups = new Map();
    todos.forEach(function (v) {
      if (!groups.has(v.name)) groups.set(v.name, []);
      groups.get(v.name).push(v);
    });
    var names = Array.from(groups.keys()), gi = 0;
    for (var ni = 0; ni < names.length; ni++) {
      if (batch.cancel) throw new Error('用户已取消导入');
      gi++;
      var nm = names[ni], items = groups.get(nm);
      var tmp = POOL_ROOT + '/.tmp_' + nm;
      var prev = idx.extensions[nm] || null;
      var entries = (prev && prev.entries && typeof prev.entries === 'object') ? prev.entries : {};
      var origBytes = prev && prev.origBytes != null ? prev.origBytes : (prev ? prev.bytes : 0);
      var digest = new Uint8Array(32), wrote = 0, skippedHere = 0, dedupHere = 0, writtenFiles = 0;
      var resumeAt = (resumeCp && resumeCp.sourceId === s.id && resumeCp.extName === nm) ? (resumeCp.nextIndex || 0) : 0;
      await fsRemove(tmp);
      await fsMkdir(tmp);
      try {
        for (var j = 0; j < items.length; j++) {
          if (batch.cancel) throw new Error('用户已取消导入');
          var v = items[j];
          if (isBodyRel(v.rel)) { skippedHere++; st.skipped++; continue; }
          if (j < resumeAt) continue; /* 断点续传：已完成的文件跳过重写 */
          var sha = entries[v.rel] && entries[v.rel].sha256;
          var bytes = v.rec.file
            ? new Uint8Array(await v.rec.file.arrayBuffer())
            : await s.zip.read(v.rec.entry);
          var actualSha = await sha256Hex(bytes);
          var fk = nm + '/' + v.rel;
          var last = batch.seenKeys && batch.seenKeys.get(fk);
          /* 去重键＝扩展名＋相对路径＋SHA256；命中且未变则增量跳过 */
          if (sha && sha === actualSha && (await fsStat(poolPath(nm, v.rel)))) {
            dedupHere++; st.dedupHits++;
            entries[v.rel] = { size: bytes.length, sha256: actualSha, type: assetType(v.rel),
              source: s.name, version: versionOfSource(s.name), status: 'active' };
            if (last) batch.seenKeys.set(fk, { sha: actualSha });
            continue;
          }
          if (last && last.sha === actualSha) { dedupHere++; st.dedupHits++; continue; }
          batch.seenKeys.set(fk, { sha: actualSha });
          await fsWrite(tmp + '/' + v.rel, bytes);
          digest = await extDigestStep(digest, v.rel, bytes);
          wrote += bytes.length;
          writtenFiles++;
          entries[v.rel] = { size: bytes.length, sha256: actualSha, type: assetType(v.rel),
            source: s.name, version: versionOfSource(s.name), status: 'active' };
          origBytes += bytes.length;
          if (writtenFiles % 25 === 0) await saveCheckpoint(s.id, nm, j + 1, items.length);
          if (writtenFiles % 12 === 0) await sleep(0); /* 后台分批让出主线程，导入期间游戏保持可玩 */
          emit('batchProgress', { phase: '抽取 extension/', source: s.name, id: s.id, name: nm,
            done: (gi - 1) + (j + 1) / Math.max(1, items.length), total: names.length, bytes: wrote,
            dedupHits: st.dedupHits, bodySkipped: st.skipped });
        }
        emit('batchProgress', { phase: '冲突合并', source: s.name, id: s.id, name: nm, done: gi, total: names.length });
        emit('batchProgress', { phase: '原子生效', source: s.name, id: s.id, name: nm, done: gi, total: names.length });
        if (writtenFiles) await commitExtension(nm, tmp);
        else await fsRemove(tmp);
        var entryCount = Object.keys(entries).length, totalBytes = 0;
        Object.keys(entries).forEach(function (k) { totalBytes += Number(entries[k].size) || 0; });
        batch.indexEntries[nm] = {
          name: nm, source: s.name, installedAt: Date.now(),
          files: entryCount, bytes: totalBytes, origBytes: origBytes,
          dedupHits: dedupHere, sha256: hexOf(digest), version: versionOfSource(s.name),
          status: 'active', enabled: true, entries: entries
        };
        registerExtension(nm);
        st.installed.push(nm);
        st.bytes += wrote;
        st.files += writtenFiles;
      } catch (e) {
        await fsRemove(tmp);
        throw e;
      }
    }
    st.elapsedMs = Date.now() - t0;
    batch.report.sources++;
    batch.report.files += st.files;
    batch.report.dedupHits += st.dedupHits;
    batch.report.bodySkipped += st.skipped;
    batch.report.bytes += st.bytes;
    return st;
  }

  async function batchStart(onlyIds) {
    if (batch.busy) { fail('正在批量导入中，请稍候'); return; }
    recomputeBatchPlan();
    var todo = orderedSources().filter(function (s) {
      if (onlyIds && onlyIds.indexOf(s.id) < 0) return false;
      return s.status === 'ready' && (s.items || []).some(function (it) { return it.checked && it.key !== 'preset'; });
    });
    if (!todo.length) { fail('请先勾选至少一个来源中的扩展或预设'); return; }
    if (!onlyIds) {
      await fsFreeSpace();
      emit('batchChange', batchSummary());
      if (batch.freeKnown && batch.freeBytes != null && batch.deltaBytes > batch.freeBytes) {
        emit('batchSpaceError', { need: batch.deltaBytes, free: batch.freeBytes, lack: batch.deltaBytes - batch.freeBytes });
        return;
      }
    }
    batch.busy = true; batch.cancel = false;
    batch.seenKeys = new Map();
    batch.startedAt = Date.now();
    if (!onlyIds) {
      batch.results = [];
      batch.report = { sources: todo.length, files: 0, dedupHits: 0, bodySkipped: 0, bytes: 0, elapsedMs: 0 };
    }
    var resumeCp = onlyIds ? await readJsonFile('extension/.import_checkpoint.json') : null;
    var finishAll = false;
    try {
      for (var i = 0; i < todo.length; i++) {
        if (batch.cancel) throw new Error('用户已取消导入');
        var s = todo[i];
        emit('batchRun', { id: s.id, name: s.name, index: i + 1, total: todo.length });
        try {
          var st = await extractOneSource(s, resumeCp);
          batch.results.push(st);
          emit('batchResult', st);
        } catch (e) {
          var fs2 = { id: s.id, name: s.name, status: 'failed', installed: [], bytes: 0, error: errMsg(e) };
          batch.results.push(fs2);
          emit('batchResult', fs2);
        }
      }
      /* 键位与设置预设最后合入；冲突默认合入，可切换覆盖 */
      var presets = orderedSources().filter(function (s) {
        return s.status === 'ready' && (s.items || []).some(function (it) { return it.key === 'preset' && it.checked; })
          && (onlyIds ? onlyIds.indexOf(s.id) >= 0 : true);
      });
      var presetInfo = null;
      for (var pi = 0; pi < presets.length; pi++) {
        if (batch.cancel) throw new Error('用户已取消导入');
        var ps = presets[pi];
        if (!ps.preset) continue;
        emit('batchProgress', { phase: '合入键位预设', source: ps.name, id: ps.id, done: pi, total: presets.length });
        try {
          if (ps.preset.text) await applyPresetText(ps.preset.text, batch.presetMode);
          else if (ps.preset.zip && ps.preset.entry) await applyPresetFromEntry(ps.preset.zip, ps.preset.entry, batch.presetMode);
          presetInfo = cache.preset;
        } catch (e) {
          /* 预设仅影响键位/配置，格式不识别或引擎未就绪不得判为整批导入失败 */
          batch.results.push({ id: ps.id, name: ps.name, status: 'skipped', installed: [], bytes: 0,
            error: '预设未合入（扩展导入不受影响）：' + errMsg(e) });
          emit('batchResult', batch.results[batch.results.length - 1]);
        }
      }
      await writeIndexJson();
      await fsRemove('extension/.import_checkpoint.json');
      batch.report.elapsedMs = Date.now() - batch.startedAt;
      perf.lastImport = Object.assign({}, batch.report);
      try { console.info('[GWPERF] import=' + JSON.stringify({ status: 'done', report: batch.report, results: batch.results.map(function (r) { return { name: r.name, status: r.status, bytes: r.bytes, installed: (r.installed || []).length, error: r.error || '' }; }) })); } catch (e) {}
      await applyTier(perf.tier);
      finishAll = true;
      emit('batchDone', {
        results: batch.results.slice(),
        installed: batch.results.reduce(function (a, r) { return a.concat(r.installed || []); }, []),
        failed: batch.results.filter(function (r) { return r.status === 'failed'; }),
        deltaBytes: batch.deltaBytes, preset: presetInfo, canceled: false,
        report: perf.lastImport
      });
    } catch (e) {
      try { console.info('[GWPERF] import=' + JSON.stringify({ status: 'canceled', reason: errMsg(e), report: batch.report, results: batch.results.map(function (r) { return { name: r.name, status: r.status, bytes: r.bytes, error: r.error || '' }; }) })); } catch (x) {}
      emit('batchDone', { results: batch.results.slice(), installed: [], failed: [], canceled: true, error: errMsg(e) });
    } finally {
      batch.busy = false;
      await fsFreeSpace();
      emit('batchChange', batchSummary());
      if (finishAll) {
        await refreshState();
        setTimeout(function () { reloadEngine(); }, 1400);
      }
    }
  }

  async function extRollbackName(name) {
    var bak = POOL_ROOT + '/.bak_' + name, cur = poolPath(name);
    var files = await collectRelFiles(bak);
    if (!files.length) throw new Error('未找到「' + name + '」的覆盖前备份，无法回退');
    for (var i = 0; i < files.length; i++) {
      var old = await fs().readFile({ path: normPath(bak + '/' + files[i]), directory: DIRECTORY });
      await fsWrite(cur + '/' + files[i], toBytes(old && old.data ? old.data : ''));
    }
    var arr = enabledList();
    if (arr.indexOf(String(name)) < 0) { arr.push(String(name)); saveExtensions(arr); }
    await refreshState();
    emit('batchRollback', { name: String(name) });
  }

  /* ======================= 扩展市场 ======================= */
  async function marketFetch() {
    var urls = [MANIFEST_URL, MANIFEST_FALLBACK];
    var lastErr = null;
    for (var i = 0; i < urls.length; i++) {
      try {
        var txt = await httpText(urls[i], { timeout: 15000 });
        var data = JSON.parse(txt);
        if (!data || !Array.isArray(data.items)) throw new Error('清单格式错误');
        emit('market', data);
        return;
      } catch (e) { lastErr = e; }
    }
    emit('marketError', { message: errMsg(lastErr) });
  }
  async function marketDownload(url) {
    if (!/^https?:\/\//i.test(String(url || ''))) { fail('下载地址无效：' + url); return; }
    if (ctx.busy) { fail('正在导入中，请稍候'); return; }
    var base = String(url).split('?')[0];
    var nm = base.slice(base.lastIndexOf('/') + 1) || '扩展包';
    ctx.busy = true; ctx.cancel = false;
    try {
      emit('progress', { name: nm, done: 0, total: 0, files: 0 });
      var bytes = await httpBytes(url, {}, function (done, total) {
        emit('progress', { name: nm, done: done, total: total || 0, files: 0 });
      });
      if (ctx.cancel) throw new Error('用户已取消下载');
      var pkg = await openPackage({ name: /\.apk$/i.test(nm) ? nm : nm + '.zip', source: memSource(bytes) });
      var zips = [pkg.nested, pkg.outer].filter(Boolean);
      var scanZip = pkg.nested || pkg.outer;
      var pre = scanExtension(scanZip);
      if (!pre.hasExtension && scanZip !== pkg.outer) pre = scanExtension(pkg.outer);
      if (!pre.items.length) throw new Error('该下载地址不是可导入的无名杀扩展包（未找到 extension/<名>/extension.js）');
      ctx.zip = scanZip; ctx.prefix = pre.prefix || ''; ctx.items = pre.items; ctx.extraZips = zips;
      ctx.preset = findPresetInZips(zips); ctx.multi = null; ctx.name = nm;
      var installed = installedNamesFromCache();
      var names = pre.items.map(function (x) { return x.name; });
      ctx.items = pre.items.map(function (it) { return { name: it.name, bytes: it.bytes, files: it.files, hasEntry: true, installed: installed.indexOf(it.name) >= 0 }; });
      ctx.busy = false;
      await doInstall(names.join(','));
    } catch (e) {
      ctx.busy = false;
      fail(errMsg(e));
    }
  }
  function marketCopy(text) {
    try {
      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(String(text));
        return 'ok';
      }
    } catch (e) {}
    try {
      var ta = document.createElement('textarea');
      ta.value = String(text);
      ta.style.cssText = 'position:fixed;left:-9999px;top:0';
      document.body.appendChild(ta); ta.select();
      var ok = document.execCommand('copy');
      ta.remove();
      return ok ? 'ok' : 'fail';
    } catch (e) { return 'fail'; }
  }

  /* ======================= 联机辅助 ======================= */
  function extRoster() {
    var out = [];
    var en = engine();
    var packs = (en.lib && en.lib.extensionPack) || {};
    enabledList().forEach(function (n) {
      var ver = packs[n] && packs[n].version ? String(packs[n].version) : '1.0';
      var kind = /皮肤|语音|音效|立绘|背景|主题|外观|skin|voice|audio|bgm|sound|theme|ui/i.test(n) ? 'cosmetic' : 'content';
      out.push({ name: n, version: ver, kind: kind });
    });
    return JSON.stringify(out);
  }
  function onlineInfo() {
    var key = '', server = '';
    try { key = P.localStorage.getItem('noname_0.9_key') || ''; } catch (e) {}
    try { server = P.localStorage.getItem(LS_SERVER) || ''; } catch (e) {}
    if (!key) { key = 'gw' + Math.random().toString(36).slice(2, 14); try { P.localStorage.setItem('noname_0.9_key', key); } catch (e) {} }
    return JSON.stringify({ onlineKey: key, server: server || DEFAULT_WS, bodyInstalled: true });
  }
  function cosmeticName(n) {
    return /皮肤|语音|音效|立绘|背景|主题|外观|skin|voice|audio|bgm|sound|theme|ui/i.test(String(n || ''));
  }
  function extOnlineDiff(remoteRosterJson) {
    var local = [];
    try { local = JSON.parse(extRoster()); } catch (e) {}
    var remote = [];
    try { remote = typeof remoteRosterJson === 'string' ? JSON.parse(remoteRosterJson) : (remoteRosterJson || []); } catch (e) {}
    var lm = new Map(), rm = new Map();
    (local || []).forEach(function (x) { lm.set(x.name, x); });
    (remote || []).forEach(function (x) { if (x && x.name) rm.set(x.name, x); });
    var onlyLocal = [], onlyRemote = [], ver = [], ignored = [], warn = false;
    lm.forEach(function (l, n) {
      var r = rm.get(n);
      if (!r) { if (cosmeticName(n)) ignored.push(n); else { onlyLocal.push(n + '@' + l.version); warn = true; } }
      else if (!cosmeticName(n)) { if (l.version !== r.version) { ver.push(n + '（本地 ' + l.version + ' / 对方 ' + r.version + '）'); warn = true; } }
      else ignored.push(n);
    });
    rm.forEach(function (r, n) {
      if (!lm.has(n)) { if (cosmeticName(n)) ignored.push(n); else { onlyRemote.push(n + '@' + r.version); warn = true; } }
    });
    var message = '';
    if (warn) {
      message = '双方扩展不同，武将可能无法互选';
      if (onlyLocal.length) message += '\n仅本端有：' + onlyLocal.join('、');
      if (onlyRemote.length) message += '\n仅对方有：' + onlyRemote.join('、');
      if (ver.length) message += '\n版本不同：' + ver.join('、');
    }
    return JSON.stringify({ warn: warn, message: message, onlyLocal: onlyLocal, onlyRemote: onlyRemote, versionMismatch: ver, ignoredCosmetic: ignored });
  }

  /* ======================= M30 网盘连接器（百度网盘官方 OAuth 设备码） ======================= */
  var ND = {
    access: '', refresh: '', expires: 0, deviceCode: '', interval: 5, pollTimer: null,
    authorizing: false, creds: { ak: '', sk: '' }, dir: '/', tmpBytes: 0
  };
  var BAIDU_UA = 'pan.baidu.com';
  function ndLoadCreds() {
    try { var s = P.localStorage.getItem(LS_M30); if (s) ND.creds = JSON.parse(s); } catch (e) {}
    try { var t = P.localStorage.getItem(LS_M30 + '_token'); if (t) { var o = JSON.parse(t); ND.access = o.access || ''; ND.refresh = o.refresh || ''; ND.expires = o.expires || 0; } } catch (e) {}
  }
  function ndSaveCreds() { try { P.localStorage.setItem(LS_M30, JSON.stringify(ND.creds)); } catch (e) {} }
  function ndSaveToken() { try { P.localStorage.setItem(LS_M30 + '_token', JSON.stringify({ access: ND.access, refresh: ND.refresh, expires: ND.expires }));
    /* M30：token 仅落地在本机应用私有 WebView 存储，不写入任何远程服务 */ } catch (e) {} }
  function ndClearToken() { ND.access = ''; ND.refresh = ''; ND.expires = 0; try { P.localStorage.removeItem(LS_M30 + '_token'); } catch (e) {} }
  function ndStatus() {
    return JSON.stringify({
      connected: !!ND.access && Date.now() < ND.expires,
      authorizing: ND.authorizing,
      configured: !!ND.access,
      credentialsConfigured: !!(ND.creds && ND.creds.ak && ND.creds.sk),
      scopes: 'basic,netdisk',
      notice: '文件内容归其所有者，本功能仅为用户自用下载通道；仅读取你授权范围内的文件，不经过、不缓存、不上传到我们的任何服务器；我们不分发、不镜像任何网盘内容。只用官方开放平台 API 与用户主动 OAuth 授权，不收集账号密码、不存储 Cookie、不做任何破解。'
    });
  }
  async function baiduGet(url, params, raw) {
    var u = new URL(url);
    Object.keys(params || {}).forEach(function (k) { if (params[k] != null) u.searchParams.set(k, String(params[k])); });
    var txt = await httpText(u.toString(), { headers: { 'User-Agent': BAIDU_UA, 'Accept': 'application/json' }, nativeOnly: !raw });
    try { return JSON.parse(txt); } catch (e) { return txt; }
  }
  function ndClassify(name) {
    var low = String(name || '').toLowerCase();
    if (low.endsWith('.zip')) return 'zip';
    if (low.endsWith('.apk')) return 'apk';
    if (low.endsWith('.7z')) return '7z';
    if (isPresetName(name) || low.endsWith('.json')) return 'preset';
    return 'other';
  }
  function ndCancel() {
    ND.authorizing = false;
    if (ND.pollTimer) { clearTimeout(ND.pollTimer); ND.pollTimer = null; }
  }
  async function ndConnect() {
    if (!ND.creds.ak || !ND.creds.sk) { emit('error', null, '请先填写并保存百度网盘开放平台的 AppKey 与 SecretKey'); return; }
    ndCancel();
    ND.authorizing = true;
    try {
      var r = await baiduGet('https://openapi.baidu.com/oauth/2.0/device/code', {
        response_type: 'device_code', client_id: ND.creds.ak, scope: 'basic,netdisk'
      }, true);
      if (r.error) throw new Error(r.error_description || r.error);
      ND.deviceCode = r.device_code || '';
      ND.interval = Math.max(2, Number(r.interval) || 5);
      if (!ND.deviceCode) throw new Error('设备码响应缺少 device_code');
      emit('m30Auth', {
        userCode: r.user_code || '', verificationUrl: r.verification_url || 'https://openapi.baidu.com/oauth/2.0/device',
        qrcodeUrl: r.qrcode_url || ''
      });
      ndPoll();
    } catch (e) {
      ND.authorizing = false;
      emit('error', null, '申请设备码失败：' + errMsg(e));
    }
  }
  function ndPoll() {
    if (!ND.authorizing) return;
    ND.pollTimer = setTimeout(async function () {
      if (!ND.authorizing) return;
      try {
        var r = await baiduGet('https://openapi.baidu.com/oauth/2.0/token', {
          grant_type: 'device_token', code: ND.deviceCode, client_id: ND.creds.ak, client_secret: ND.creds.sk
        }, true);
        if (r && r.access_token) {
          ND.access = r.access_token;
          ND.refresh = r.refresh_token || '';
          ND.expires = Date.now() + Math.max(60, Number(r.expires_in) || 2592000) * 1000;
          ND.authorizing = false;
          ndSaveToken();
          emit('m30Connected', JSON.parse(ndStatus()));
          return;
        }
        var err = r && r.error;
        if (err === 'authorization_pending' || err === 'slow_down' || err === 'expired_token') {
          if (err === 'slow_down') ND.interval += 2;
          if (err === 'expired_token') { ND.authorizing = false; emit('error', null, '授权已过期，请重新点击连接'); return; }
          ndPoll(); return;
        }
        ND.authorizing = false;
        emit('error', null, '授权失败：' + (r && (r.error_description || r.error) || '未知错误'));
      } catch (e) {
        ND.authorizing = false;
        emit('error', null, '轮询授权失败：' + errMsg(e));
      }
    }, ND.interval * 1000);
  }
  async function ndRefresh() {
    if (!ND.refresh || !ND.creds.ak || !ND.creds.sk) return false;
    try {
      var r = await baiduGet('https://openapi.baidu.com/oauth/2.0/token', {
        grant_type: 'refresh_token', refresh_token: ND.refresh, client_id: ND.creds.ak, client_secret: ND.creds.sk
      }, true);
      if (r && r.access_token) {
        ND.access = r.access_token;
        if (r.refresh_token) ND.refresh = r.refresh_token;
        ND.expires = Date.now() + Math.max(60, Number(r.expires_in) || 2592000) * 1000;
        ndSaveToken();
        return true;
      }
    } catch (e) {}
    return false;
  }
  async function ndEnsure() {
    if (!ND.access || Date.now() > ND.expires - 60000) {
      if (ND.refresh) { if (await ndRefresh()) return true; }
      ndClearToken();
      return false;
    }
    return true;
  }
  function ndEntryFromDiag(m) {
    var name = String(m.server_filename || m.filename || '');
    var dir = Number(m.isdir) === 1;
    var kind = dir ? 'folder' : ndClassify(name);
    var importable = kind === 'zip' || kind === 'apk' || kind === 'preset';
    return { id: String(m.fs_id || ''), name: name, path: String(m.path || (ND.dir.replace(/\/$/, '') + '/' + name)), size: Number(m.size) || 0, dir: dir, kind: kind, importable: importable };
  }
  async function ndBrowse(dir, keyword, start) {
    try {
      if (!(await ndEnsure())) { emit('error', null, '尚未连接百度网盘，请先完成授权'); return; }
      var path = dir || '/';
      if (path.charAt(0) !== '/') path = '/' + path;
      var r, hasMore = false;
      if (keyword) {
        r = await baiduGet('https://pan.baidu.com/rest/2.0/xpan/file', {
          method: 'search', access_token: ND.access, dir: path, keyword: keyword, page: 1
        });
      } else {
        r = await baiduGet('https://pan.baidu.com/rest/2.0/xpan/file', {
          method: 'list', access_token: ND.access, dir: path, order: 'name', desc: 0, start: Math.max(0, Number(start) || 0), limit: 200
        });
      }
      if (r && r.errno && Number(r.errno) !== 0) {
        if (Number(r.errno) === -6) { ndClearToken(); emit('error', null, '授权已失效，请重新连接网盘'); return; }
        throw new Error('百度网盘返回错误码 ' + r.errno + (r.errmsg ? '：' + r.errmsg : ''));
      }
      var list = (r && r.list) || [];
      var entries = list.map(ndEntryFromDiag);
      entries.sort(function (a, b) { if (a.dir !== b.dir) return a.dir ? -1 : 1; return a.name < b.name ? -1 : 1; });
      hasMore = !keyword && Number(r && r.has_more) === 1;
      ND.dir = path;
      emit('m30List', { dir: path, entries: entries, hasMore: hasMore });
    } catch (e) {
      emit('m30Error', errMsg(e));
    }
  }
  async function ndDownload(itemsJson, cleanAfter) {
    var items;
    try { items = typeof itemsJson === 'string' ? JSON.parse(itemsJson) : itemsJson; } catch (e) { items = []; }
    if (!Array.isArray(items) || !items.length) { emit('m30Error', '请先勾选至少一个可导入文件'); return; }
    try {
      if (!(await ndEnsure())) { emit('m30Error', '尚未连接百度网盘，请先完成授权'); return; }
      var ids = items.map(function (x) { return String(x.id || '').replace(/[^0-9]/g, ''); }).filter(Boolean);
      if (!ids.length) throw new Error('所选文件缺少 fs_id');
      var meta = await baiduGet('https://pan.baidu.com/rest/2.0/xpan/multimedia', {
        method: 'filemetas', access_token: ND.access, fsids: JSON.stringify(ids.map(Number)), dlink: 1
      });
      if (meta && meta.errno && Number(meta.errno) !== 0) throw new Error('获取下载地址失败：错误码 ' + meta.errno);
      var links = {};
      (meta && meta.list || []).forEach(function (e) { links[String(e.fs_id)] = String(e.dlink || ''); });
      var doneAll = 0, totalAll = 0;
      items.forEach(function (it) { totalAll += Number(it.size) || 0; });
      var lastPicked = null;
      for (var i = 0; i < items.length; i++) {
        var it = items[i];
        var name = String(it.name || 'file');
        var kind = ndClassify(name);
        if (kind === '7z') { emit('m30Progress', { phase: '7z-need-unpack', name: name }); continue; }
        if (kind === 'other') { emit('m30Progress', { phase: 'unsupported', name: name }); continue; }
        var dlink = links[String(it.id)];
        if (!dlink) throw new Error('未取到官方下载直链：' + name);
        var url = dlink + (dlink.indexOf('?') >= 0 ? '&' : '?') + 'access_token=' + encodeURIComponent(ND.access);
        var total = Number(it.size) || 0;
        emit('m30Progress', { phase: 'downloading', name: name, done: doneAll, total: totalAll, doneAll: doneAll, totalAll: totalAll });
        var bytes;
        if (kind === 'preset') {
          bytes = await httpBytes(url, { 'User-Agent': BAIDU_UA }, function (d) {
            emit('m30Progress', { phase: 'downloading', name: name, done: doneAll + d, total: totalAll, doneAll: doneAll + d, totalAll: totalAll });
          });
          var txt = utf8dec(bytes);
          await applyPresetText(txt);
          emit('m30Preset', { keyCount: cache.preset ? cache.preset.keys : 0, keybindCount: cache.preset ? cache.preset.keybindCount : 0 });
          doneAll += total || bytes.length;
          continue;
        }
        bytes = await httpBytes(url, { 'User-Agent': BAIDU_UA }, function (d) {
          emit('m30Progress', { phase: 'downloading', name: name, done: doneAll + d, total: totalAll, doneAll: doneAll + d, totalAll: totalAll });
        });
        doneAll += total || bytes.length;
        ND.tmpBytes += bytes.length;
        emit('m30Downloaded', [name]);
        var pkg = await openPackage({ name: /\.apk$/i.test(name) ? name : name + '.zip', source: memSource(bytes) });
        var zips = [pkg.nested, pkg.outer].filter(Boolean);
        var scanZip = pkg.nested || pkg.outer;
        var pre = scanExtension(scanZip);
        if (!pre.hasExtension && scanZip !== pkg.outer) pre = scanExtension(pkg.outer);
        if (!pre.items.length) { emit('m30Progress', { phase: 'unsupported', name: name }); continue; }
        var installed = installedNamesFromCache();
        ctx.zip = scanZip; ctx.prefix = pre.prefix || ''; ctx.extraZips = zips; ctx.multi = null; ctx.name = name;
        ctx.preset = findPresetInZips(zips);
        ctx.items = pre.items.map(function (x) { return { name: x.name, bytes: x.bytes, files: x.files, hasEntry: true, installed: installed.indexOf(x.name) >= 0 }; });
        lastPicked = { name: name, items: pre.items };
        emit('m30Probe', { hasExtensionSection: true, prefix: ctx.prefix, items: ctx.items, preset: cache.preset || null });
        emit('m30Ready', { name: name, path: 'memory://' + name, deleteAfterImport: !!cleanAfter });
        return;
      }
      emit('m30Progress', { phase: 'done', name: lastPicked ? lastPicked.name : '', done: totalAll, total: totalAll, doneAll: totalAll, totalAll: totalAll });
    } catch (e) {
      emit('m30Error', errMsg(e));
    }
  }
  function ndDisconnect() {
    ndCancel();
    ndClearToken();
    emit('m30Status', JSON.parse(ndStatus()));
  }

  /* ======================= M32 云账号 / 云存档 / 房间聊天 ======================= */
  var ACCT = { session: null, info: { loggedIn: false } };
  async function cbCall(method, path, token, body, prefer) {
    var headers = { 'Accept': 'application/json', 'Content-Type': 'application/json' };
    if (token) headers['Authorization'] = 'Bearer ' + token;
    if (prefer) headers['Prefer'] = prefer;
    var txt = await httpText(CLOUDBASE_API + path, {
      method: method, headers: headers, body: body == null ? undefined : JSON.stringify(body), timeout: 15000
    });
    if (!txt) return null;
    try { return JSON.parse(txt); } catch (e) { return txt; }
  }
  async function m32RefreshAccount() {
    var s = ACCT.session;
    if (!s) {
      ACCT.info = { loggedIn: false };
      emit('m32Account', ACCT.info);
      return;
    }
    try {
      var q = 'select=*&limit=20';
      var out = { loggedIn: true, uid: s.uid };
      out.profiles = await cbCall('GET', '/v1/rdb/rest/profiles?select=*&limit=1', s.token);
      out.saves = await cbCall('GET', '/v1/rdb/rest/saves?select=*&limit=1', s.token);
      out.matches = await cbCall('GET', '/v1/rdb/rest/matches?select=*&limit=20', s.token);
      out.friends = await cbCall('GET', '/v1/rdb/rest/friends?select=*&limit=20', s.token);
      ['profiles', 'saves', 'matches', 'friends'].forEach(function (k) { if (!Array.isArray(out[k])) out[k] = []; });
      ACCT.info = out;
    } catch (e) {
      ACCT.info = { loggedIn: true, uid: s.uid, error: errMsg(e), profiles: [], saves: [], matches: [], friends: [] };
    }
    emit('m32Account', ACCT.info);
  }
  async function m32SignIn(user, pass) {
    try {
      if (!user || !pass) throw new Error('请输入用户名 / 邮箱与密码');
      var r = await cbCall('POST', '/auth/v1/signin', null, { username: String(user).trim(), password: String(pass) });
      if (!r || r.error || r.error_description) throw new Error('登录失败：' + String(r && (r.error_description || r.error)));
      if (!r.access_token) throw new Error('登录响应缺少 access_token');
      ACCT.session = { uid: String(r.sub || ''), token: String(r.access_token), expires: Date.now() + Math.max(60, Number(r.expires_in) || 2592000) * 1000 };
      await m32RefreshAccount();
    } catch (e) {
      emit('m32AccountError', errMsg(e));
    }
  }
  async function m32SaveSync() {
    try {
      var s = ACCT.session;
      if (!s) throw new Error('请先登录 CloudBase');
      var en = engine();
      var now = Date.now();
      var keybinds = {};
      try {
        Object.keys(en.lib.config || {}).forEach(function (k) {
          if (isKeybindKey(k)) keybinds[k] = en.lib.config[k];
        });
      } catch (e) {}
      var data = { enabledExtensions: enabledList(), keybinds: JSON.stringify(keybinds) };
      await cbCall('POST', '/v1/rdb/rest/saves', s.token,
        { user_id: s.uid, data: data, updated_at: now }, 'resolution=merge-duplicates,return=representation');
      await cbCall('POST', '/v1/rdb/rest/profiles', s.token,
        { user_id: s.uid, last_sync: now }, 'resolution=merge-duplicates,return=representation');
      await m32RefreshAccount();
      emit('m32Synced', { at: now });
    } catch (e) {
      emit('m32AccountError', errMsg(e));
    }
  }
  async function m32ChatFetch(roomKey) {
    try {
      var s = ACCT.session;
      if (!s) throw new Error('请先登录 CloudBase 后拉取聊天');
      var rk = String(roomKey || '').trim();
      var q = rk ? ('select=*&room_id=eq.' + encodeURIComponent(JSON.stringify(rk)) + '&order=created_at.asc&limit=50')
        : 'select=*&order=created_at.asc&limit=50';
      var rows = await cbCall('GET', '/v1/rdb/rest/room_messages?' + q, s.token);
      emit('m32Chat', Array.isArray(rows) ? rows : []);
    } catch (e) {
      emit('m32ChatError', errMsg(e));
    }
  }
  async function m32ChatSend(roomKey, text) {
    try {
      var s = ACCT.session;
      if (!s) throw new Error('请先登录 CloudBase 后发送聊天');
      var rk = String(roomKey || '').trim(), msg = String(text || '').trim();
      if (!rk || !msg) throw new Error('请输入房号与消息内容');
      await cbCall('POST', '/v1/rdb/rest/room_messages', s.token,
        { room_id: rk, sender_id: s.uid, sender_name: '戈帷玩家', content: msg }, 'return=representation');
      await m32ChatFetch(rk);
    } catch (e) {
      emit('m32ChatError', errMsg(e));
    }
  }

  /* ======================= M37 L2 · 可选资产治理（默认关闭，保留原图可回滚） ======================= */
  function governanceEnabled() {
    try { return P.localStorage.getItem('geweisha_governance') === '1'; } catch (e) { return false; }
  }
  function governanceToggle(on) {
    var v = !!on;
    try { P.localStorage.setItem('geweisha_governance', v ? '1' : '0'); } catch (e) {}
    perf.governance.enabled = v;
    emit('perfGovernance', perf.governance);
    return v;
  }
  function maxEdgeFor(rel) {
    var t = assetType(rel);
    if (t === '动态皮肤') return 1024;
    if (/avatar|头像|character|武将|hero/i.test(rel)) return 256;
    if (/card|牌面/i.test(rel)) return 512;
    return 1024;
  }
  async function transcodeImage(bytes, rel, maxEdge) {
    if (!P.createImageBitmap || !P.OffscreenCanvas) return null;
    var blob = new Blob([bytes], { type: /\.png$/i.test(rel) ? 'image/png' : 'image/jpeg' });
    var bmp = await P.createImageBitmap(blob);
    try {
      var scale = Math.min(1, maxEdge / Math.max(bmp.width || 1, bmp.height || 1));
      var w = Math.max(1, Math.round(bmp.width * scale)), h = Math.max(1, Math.round(bmp.height * scale));
      var cv = new P.OffscreenCanvas(w, h);
      var ctx = cv.getContext('2d');
      ctx.drawImage(bmp, 0, 0, w, h);
      var out = await cv.convertToBlob({ type: 'image/webp', quality: 0.82 });
      return new Uint8Array(await out.arrayBuffer());
    } finally {
      if (bmp && bmp.close) bmp.close();
    }
  }
  function isAnimatedImage(rel, bytes) {
    if (/\.gif$/i.test(rel)) return true;
    if (/\.webp$/i.test(rel)) {
      /* RIFF....WEBP 后 VP8X 标志位 0x02 = animation */
      if (bytes.length > 30 && String.fromCharCode.apply(null, bytes.subarray(0, 4)) === 'RIFF'
        && String.fromCharCode.apply(null, bytes.subarray(8, 12)) === 'WEBP'
        && String.fromCharCode.apply(null, bytes.subarray(12, 16)) === 'VP8X') return !!(bytes[20] & 0x02);
    }
    return false;
  }
  async function logGovernance(line) {
    try {
      var prev = '';
      try { var r = await fs().readFile({ path: GOVERNANCE_LOG, directory: DIRECTORY }); prev = utf8dec(toBytes(r.data)) || ''; } catch (e) {}
      await fsWrite(GOVERNANCE_LOG, utf8enc(prev + new Date().toISOString() + ' ' + line + '\n'));
    } catch (e) {}
  }
  async function governanceRun() {
    if (!governanceEnabled()) throw new Error('资产治理默认关闭，请先主动开启开关');
    if (batch.busy) throw new Error('正在导入中，请稍候');
    var idx = await readFullIndex();
    var names = Object.keys(idx.extensions || {});
    var g = { enabled: true, savedBytes: 0, converted: 0, failed: 0, deduped: 0,
      audioNote: '音频不转码：WebView 无原生音频编码器，仅做 SHA256 去重与索引，不静默转码',
      backupDir: 'geweisha_pool/.bak_governance/' };
    var bySha = new Map(), assetInfo = { version: 1, generatedAt: Date.now(), files: 0, byType: {}, dedupeTable: {} };
    var dedupeTable = {};
    for (var ni = 0; ni < names.length; ni++) {
      var nm = names[ni], ext = idx.extensions[nm];
      if (!ext || !ext.entries) continue;
      var rels = Object.keys(ext.entries);
      for (var ri = 0; ri < rels.length; ri++) {
        var rel = rels[ri], rec = ext.entries[rel];
        var t = assetType(rel);
        assetInfo.files++;
        assetInfo.byType[t] = (assetInfo.byType[t] || 0) + 1;
        var key = String(rec.sha256 || '') + '/' + String(rec.size || 0);
        if (rec.sha256) {
          if (bySha.has(key)) {
            /* SHA256 完全相同 → 合并为单副本（去重表指向规范路径），不删除用户原文件 */
            dedupeTable[nm + '/' + rel] = bySha.get(key);
            bySha.set(key, bySha.get(key));
            g.deduped++; g.savedBytes += Number(rec.size) || 0;
            rec.status = 'deduped';
            continue;
          }
          bySha.set(key, nm + '/' + rel);
        }
        if (t !== '图片' && t !== '动态皮肤') continue;
        var p = poolPath(nm, rel);
        var old = await fsStat(p);
        if (!old) continue;
        try {
          var r = await fs().readFile({ path: normPath(p), directory: DIRECTORY });
          var bytes = toBytes(r && r.data ? r.data : '');
          var edge = maxEdgeFor(rel);
          var animated = isAnimatedImage(rel, bytes);
          if (bytes.length < 4096 && !animated) { rec.status = 'active'; continue; }
          var out = await transcodeImage(bytes, rel, edge);
          if (!out || out.length >= bytes.length) { rec.status = 'active'; continue; }
          /* 保留原图可回滚：备份至池内 .bak_governance/ */
          var bp = POOL_ROOT + '/.bak_governance/' + nm + '/' + rel;
          if (!(await fsStat(bp))) await fsWrite(bp, bytes);
          await fsWrite(p, out);
          var newSha = await sha256Hex(out);
          rec.size = out.length; rec.sha256 = newSha;
          rec.governance = { webp: true, maxEdge: edge, staticFirstFrame: animated, origBytes: bytes.length };
          g.savedBytes += bytes.length - out.length;
          g.converted++;
          ext.origBytes = Math.max(Number(ext.origBytes) || 0, bytes.length);
        } catch (e) {
          g.failed++;
          rec.status = 'active';
          await logGovernance('SKIP ' + nm + '/' + rel + ' : ' + errMsg(e));
        }
      }
      var used = 0;
      Object.keys(ext.entries || {}).forEach(function (k) { used += Number(ext.entries[k].size) || 0; });
      ext.bytes = used;
      ext.governance = { converted: g.converted, deduped: g.deduped };
    }
    assetInfo.dedupeTable = dedupeTable;
    await writeJsonAtomic(ASSETINFO_PATH, assetInfo);
    await writeFullIndex(idx);
    perf.governance = g;
    emit('perfGovernance', g);
    emit('perfStatus', perfStatusSync(idx));
    return JSON.stringify(g);
  }
  async function governanceRollback() {
    var bdir = POOL_ROOT + '/.bak_governance';
    var files = await collectRelFiles(bdir);
    for (var i = 0; i < files.length; i++) {
      var r = await fs().readFile({ path: normPath(bdir + '/' + files[i]), directory: DIRECTORY });
      await fsWrite(poolPath('', '') + '/' + files[i], toBytes(r && r.data ? r.data : ''));
    }
    if (files.length) await fsRemove(bdir);
    await fsRemove(ASSETINFO_PATH);
    perf.governance = { enabled: governanceEnabled(), savedBytes: 0, converted: 0, failed: 0, deduped: 0,
      audioNote: '音频不转码：WebView 无原生音频编码器，仅做 SHA256 去重与索引，不静默转码',
      backupDir: 'geweisha_pool/.bak_governance/' };
    var idx = await readFullIndex();
    Object.keys(idx.extensions || {}).forEach(function (nm) {
      var e = idx.extensions[nm];
      if (!e || !e.entries) return;
      Object.keys(e.entries).forEach(function (k) {
        e.entries[k].governance = undefined;
        if (e.entries[k].status === 'deduped') e.entries[k].status = 'active';
      });
    });
    await writeFullIndex(idx);
    emit('perfGovernance', perf.governance);
    return JSON.stringify({ restored: files.length });
  }
  async function cacheClearAndReindex() {
    try {
      if (rt() && typeof rt().clearCache === 'function') {
        await rt().clearCache();
      }
    } catch (e) {}
    perf.cacheHits = 0; perf.cacheMisses = 0; perf.cacheEvictions = 0;
    /* 清理缓存并从 .index.json 重建 assetInfo.json（不遍历全目录） */
    var idx = await readFullIndex();
    var info = { version: 1, rebuiltAt: Date.now(), files: 0, byType: {} };
    Object.keys(idx.extensions || {}).forEach(function (nm) {
      var e = idx.extensions[nm];
      Object.keys((e && e.entries) || {}).forEach(function (rel) {
        var t = assetType(rel);
        info.files++;
        info.byType[t] = (info.byType[t] || 0) + 1;
      });
    });
    await writeJsonAtomic(ASSETINFO_PATH, info);
    emit('perfStatus', perfStatusSync(idx));
    return JSON.stringify({ cleared: true, files: info.files });
  }

  /* ======================= M37-F2 · 旧版 extension/ 一次性迁移 =======================
     旧版（M36-M40）直接落在 Documents/extension/<名>/；M37 起全量库在
     Documents/geweisha_pool/extension/<名>/。升级不要求用户重导 30G：
       - 自动扫描旧目录；迁移前把清单快照备份到 geweisha_pool/.migrate/backup/；
       - 优先同分区硬链接（探测 Filesystem.link）；不支持时优先原子 rename（同分区零复制），
         仅当两者皆失败才退化为逐文件复制；绝不在校验通过前删旧目录，避免 30G 双倍空间撑爆；
       - 逐文件写 journal（journal.files["<扩展>/<相对路径>"]），中断后幂等续迁，已校验文件不重做；
       - 目标已存在且内容不同时写 _migrate_conflicts.json，设置页提示「保留新 / 保留旧 / 手动选择」；
         未决冲突默认保留新（全量库）并把旧文件另存 .bak_migrate_legacy_<名>/，旧目录暂不删除；
       - 迁移期间运行时只读回退旧路径，保证游戏可正常进入。 */
  var MIGRATE_ROOT = POOL_ROOT + '/.migrate';
  var MIGRATE_JOURNAL = MIGRATE_ROOT + '/journal.json';
  var MIGRATE_CONFLICTS = MIGRATE_ROOT + '/_migrate_conflicts.json';
  var migrate = {
    phase: 'idle', total: 0, done: 0, failed: 0, bytes: 0, files: 0,
    legacy: 0, pool: 0, lastError: '', startedAt: 0, finishedAt: 0,
    results: [], running: false, auto: false, backedUp: [],
    linkSupported: false, linkCount: 0, renameCount: 0, copyCount: 0,
    conflicts: [], conflictPending: 0
  };
  function migrateSummary() {
    return {
      phase: migrate.phase, total: migrate.total, done: migrate.done, failed: migrate.failed,
      bytes: migrate.bytes, files: migrate.files, legacy: migrate.legacy, pool: migrate.pool,
      lastError: migrate.lastError, startedAt: migrate.startedAt, finishedAt: migrate.finishedAt,
      running: migrate.running, backedUp: migrate.backedUp.slice(),
      linkSupported: migrate.linkSupported, linkCount: migrate.linkCount,
      renameCount: migrate.renameCount, copyCount: migrate.copyCount,
      conflictPending: migrate.conflictPending, conflicts: migrate.conflicts.slice(0, 20),
      needsDecision: migrate.conflictPending > 0,
      results: migrate.results.slice(-20)
    };
  }
  async function readConflicts() {
    var o = {};
    try {
      var r = await fs().readFile({ path: normPath(MIGRATE_CONFLICTS), directory: DIRECTORY });
      o = JSON.parse(utf8dec(toBytes(r && r.data ? r.data : '')));
    } catch (e) {}
    return {
      version: 1, updatedAt: o.updatedAt || 0, conflicts: Array.isArray(o.conflicts) ? o.conflicts : [],
      pending: (o.conflicts || []).filter(function (c) { return !c.decision || c.decision === 'pending'; }).length
    };
  }
  async function saveConflicts(obj) {
    obj.updatedAt = Date.now();
    obj.pending = (obj.conflicts || []).filter(function (c) { return !c.decision || c.decision === 'pending'; }).length;
    await writeJsonAtomic(MIGRATE_CONFLICTS, obj);
    migrate.conflicts = obj.conflicts.slice();
    migrate.conflictPending = obj.pending;
    return obj;
  }
  async function migrateProbeLink() {
    try {
      await fsMkdir(MIGRATE_ROOT);
      var a = MIGRATE_ROOT + '/.link_probe_a', b = MIGRATE_ROOT + '/.link_probe_b';
      await fsWrite(a, utf8enc('probe'));
      await fsRemove(b);
      var f = fs();
      for (var i = 0; i < 2; i++) {
        var link = i === 0 ? (f && f.link) : (f && f.Filesystem && f.Filesystem.link);
        if (typeof link !== 'function') continue;
        try {
          await link(i === 0
            ? { path: normPath(a), toPath: normPath(b), directory: DIRECTORY }
            : { from: normPath(a), to: normPath(b), directory: DIRECTORY });
          if (await fsStat(b)) { await fsRemove(b); await fsRemove(a); return true; }
        } catch (e) {}
      }
      await fsRemove(a);
    } catch (e) {}
    return false;
  }
  async function migrateHardlink(from, to) {
    if (!migrate.linkSupported) return false;
    var f = fs();
    for (var i = 0; i < 2; i++) {
      var link = i === 0 ? (f && f.link) : (f && f.Filesystem && f.Filesystem.link);
      if (typeof link !== 'function') continue;
      try {
        await link(i === 0
          ? { path: normPath(from), toPath: normPath(to), directory: DIRECTORY }
          : { from: normPath(from), to: normPath(to), directory: DIRECTORY });
        if (await fsStat(to)) { migrate.linkCount++; return true; }
      } catch (e) {}
    }
    return false;
  }
  async function fsReadBytes(path) {
    var r = await fs().readFile({ path: normPath(path), directory: DIRECTORY });
    return toBytes(r && r.data ? r.data : '');
  }
  async function migrateSameContent(from, to, size) {
    var sf = await fsStat(from), st = await fsStat(to);
    if (!sf || !st || sf.size !== st.size) return false;
    if (size != null && st.size !== size) return false;
    if (st.size > 2 * 1024 * 1024) return true; /* 大文件以精确字节数校验，避免 30G 全量重读 */
    var a = await fsReadBytes(from), b = await fsReadBytes(to);
    if (a.length !== b.length) return false;
    for (var i = 0; i < a.length; i++) if (a[i] !== b[i]) return false;
    return true;
  }
  /* 单文件落盘：硬链接 → 同分区 rename → 复制；每步校验通过才写 journal */
  async function migratePutFile(from, to, expectBytes, journal, jkey) {
    var toDone = await fsStat(to);
    if (journal.files && journal.files[jkey] && journal.files[jkey].state === 'done'
        && toDone && (expectBytes == null || toDone.size === expectBytes)) return 'resume-skip';
    var parent = to.split('/').slice(0, -1).join('/');
    if (parent) await fsMkdir(parent);
    await fsRemove(to);
    var mode = '';
    if (await migrateHardlink(from, to)) mode = 'hardlink';
    if (!mode) {
      try {
        await fsRename(from, to);
        migrate.renameCount++;
        mode = 'rename';
      } catch (e) { mode = ''; }
    }
    if (mode) {
      var st = await fsStat(to);
      if (!st || (expectBytes != null && st.size !== expectBytes)) {
        await fsRemove(to);
        throw new Error('校验失败：目标字节数不一致 ' + (st ? st.size : 'none') + ' vs ' + expectBytes);
      }
    } else {
      var bytes = await fsReadBytes(from);
      if (expectBytes != null && bytes.length !== expectBytes) throw new Error('源文件字节数变化');
      await fsWrite(to, bytes);
      migrate.copyCount++;
      mode = 'copy';
      if (!(await migrateSameContent(from, to, bytes.length))) {
        await fsRemove(to);
        throw new Error('复制后内容校验失败');
      }
    }
    if (!journal.files) journal.files = {};
    journal.files[jkey] = { state: 'done', bytes: expectBytes || 0, mode: mode, at: Date.now() };
    await writeJsonAtomic(MIGRATE_JOURNAL, journal);
    return mode;
  }
  async function migrateBackupFile(destPath, backupPath) {
    if (await fsStat(backupPath)) return;
    var parent = backupPath.split('/').slice(0, -1).join('/');
    if (parent) await fsMkdir(parent);
    await fsWrite(backupPath, await fsReadBytes(destPath));
  }
  async function migrateScan() {
    var es = await fsReaddir('extension');
    var legacy = [];
    for (var i = 0; i < es.length; i++) {
      var e = es[i];
      if (!e || e.type !== 'directory') continue;
      if (!e.name || e.name.charAt(0) === '.') continue;
      legacy.push(e.name);
    }
    var pes = await fsReaddir(POOL_ROOT + '/extension');
    var pool = [];
    for (var j = 0; j < pes.length; j++) {
      var x = pes[j];
      if (x && x.type === 'directory' && x.name && x.name.charAt(0) !== '.') pool.push(x.name);
    }
    migrate.legacy = legacy.length;
    migrate.pool = pool.length;
    return { legacy: legacy, pool: pool };
  }
  async function migrateBackupManifests() {
    var done = [];
    await fsMkdir(MIGRATE_ROOT + '/backup');
    var maps = [['extension/.index.json', 'index.json'], ['extension/activation.json', 'activation.json'],
                ['extension/assetInfo.json', 'assetInfo.json']];
    for (var i = 0; i < maps.length; i++) {
      try {
        var r = await fs().readFile({ path: maps[i][0], directory: DIRECTORY });
        if (r && r.data != null) {
          await fsWrite(MIGRATE_ROOT + '/backup/' + maps[i][1], toBytes(r.data));
          done.push(maps[i][1]);
        }
      } catch (e) { /* 该清单不存在则跳过 */ }
    }
    migrate.backedUp = done;
    return done;
  }
  async function migrateOne(name, journal, conflicts) {
    var legacy = 'extension/' + name, dest = poolPath(name), tmp = POOL_ROOT + '/extension/.tmp_migrate_' + name;
    var aggLegacy = await dirAggregate(legacy);
    if (!aggLegacy.files && !aggLegacy.hasEntry) throw new Error('旧目录为空或无法读取');
    var prev = journal.exts[name];
    if (prev && prev.state === 'done' && !(await fsStat(legacy))) return { name: name, files: 0, bytes: 0, mode: 'already-done' };
    journal.exts[name] = { state: 'migrating', from: legacy, to: dest,
      files: aggLegacy.files, bytes: aggLegacy.bytes, at: Date.now(),
      doneFiles: prev && prev.doneFiles || 0 };
    await writeJsonAtomic(MIGRATE_JOURNAL, journal);
    var destExists = !!(await fsStat(dest));
    var mode = 'move';
    var pending = 0;
    if (destExists) {
      mode = 'merge';
      var files = await collectRelFiles(legacy);
      for (var i = 0; i < files.length; i++) {
        var rel = files[i], from = legacy + '/' + rel, to = dest + '/' + rel, key = name + '/' + rel;
        var fromStat = await fsStat(from), toStat = await fsStat(to);
        if (!fromStat) continue;
        var jdone = journal.files && journal.files[key] && journal.files[key].state === 'done';
        var conflict = null;
        for (var c = 0; c < conflicts.conflicts.length; c++) {
          if (conflicts.conflicts[c].name === name && conflicts.conflicts[c].rel === rel) { conflict = conflicts.conflicts[c]; break; }
        }
        if (toStat) {
          var same = await migrateSameContent(from, to, fromStat.size);
          if (!same) {
            var decision = conflict ? (conflict.decision || 'pending') : 'pending';
            if (!conflict) {
              conflict = { id: key, name: name, rel: rel, legacyPath: from, poolPath: to,
                legacyBytes: fromStat.size, poolBytes: toStat.size, decision: 'pending', detectedAt: Date.now() };
              conflicts.conflicts.push(conflict);
            }
            conflict.poolBytes = toStat.size;
            conflict.legacyBytes = fromStat.size;
            if (decision === 'pending' || decision === 'keep_new') {
              /* 默认保护新包：保留全量库文件，旧文件另存以便用户日后找回 */
              await migrateBackupFile(from, POOL_ROOT + '/.bak_migrate_legacy_' + name + '/' + rel);
              if (decision === 'pending') { conflict.decision = 'pending'; pending++; }
              continue;
            }
            if (decision === 'keep_old') {
              await migrateBackupFile(to, POOL_ROOT + '/.bak_migrate_' + name + '/' + rel);
              await migratePutFile(from, to, fromStat.size, journal, key);
              conflict.decision = 'keep_old'; conflict.resolvedAt = Date.now();
              continue;
            }
            if (decision === 'manual') {
              var target = conflict.manualRel ? (dest + '/' + String(conflict.manualRel).replace(/^\/+/, '')) : to;
              if (target !== to) {
                await fsMkdir(target.split('/').slice(0, -1).join('/'));
                await migratePutFile(from, target, fromStat.size, journal, key);
              }
              conflict.decision = 'manual'; conflict.resolvedAt = Date.now();
              continue;
            }
          } else if (jdone) continue;
        }
        await migratePutFile(from, to, fromStat.size, journal, key);
        journal.exts[name].doneFiles = (journal.exts[name].doneFiles || 0) + 1;
        await writeJsonAtomic(MIGRATE_JOURNAL, journal);
      }
      if (pending) {
        await saveConflicts(conflicts);
        journal.exts[name] = Object.assign({}, journal.exts[name], { state: 'awaiting-conflict-resolution',
          pending: pending, updatedAt: Date.now() });
        await writeJsonAtomic(MIGRATE_JOURNAL, journal);
        return { name: name, files: aggLegacy.files, bytes: aggLegacy.bytes, mode: 'conflicts', pending: pending };
      }
      var aggDest = await dirAggregate(dest);
      if (aggDest.files + countBackedUpLegacy(name) < aggLegacy.files) throw new Error('目标校验失败：文件数不足');
      await fsRemove(legacy);
    } else {
      await fsMkdir(POOL_ROOT + '/extension');
      var aggTmp = await fsStat(tmp) ? await dirAggregate(tmp) : null;
      if (aggTmp && aggTmp.files === aggLegacy.files && aggTmp.bytes === aggLegacy.bytes) {
        /* 中断后续迁：上次已把旧目录挪进 .tmp_migrate_，直接校验落地 */
        mode = 'resume-rename';
      } else if (migrate.linkSupported) {
        /* 优先同分区硬链接进 .tmp_：旧目录仍完整，校验通过后删旧目录并原子改名 */
        await fsRemove(tmp);
        var list = await collectRelFiles(legacy);
        for (var k = 0; k < list.length; k++) {
          var fr = legacy + '/' + list[k];
          var fs0 = await fsStat(fr);
          await migratePutFile(fr, tmp + '/' + list[k], fs0 ? fs0.size : null, journal, name + '/' + list[k]);
        }
        mode = 'hardlink';
        aggTmp = await dirAggregate(tmp);
        if (aggTmp.files !== aggLegacy.files || aggTmp.bytes !== aggLegacy.bytes) {
          await fsRemove(tmp);
          throw new Error('硬链接校验不一致，保留旧目录');
        }
      } else {
        /* 无 link 能力：同分区原子 rename 零复制；失败才逐文件复制，
           若 .tmp_migrate_ 已存在则从 journal 幂等续迁已完成文件 */
        if (await fsStat(tmp)) {
          mode = 'copy-resume';
        } else {
          await fsMkdir(POOL_ROOT + '/extension');
          try {
            await fsRename(legacy, tmp);
            migrate.renameCount++;
            mode = 'rename';
          } catch (e) { mode = 'copy'; }
        }
        if (mode !== 'rename') {
          var l2 = await collectRelFiles(legacy);
          for (var m = 0; m < l2.length; m++) {
            var f2 = legacy + '/' + l2[m], st2 = await fsStat(f2);
            await migratePutFile(f2, tmp + '/' + l2[m], st2 ? st2.size : null, journal, name + '/' + l2[m]);
          }
        }
        aggTmp = await dirAggregate(tmp);
        if (aggTmp.files !== aggLegacy.files || aggTmp.bytes !== aggLegacy.bytes) {
          try { if (mode === 'rename') await fsRename(tmp, legacy); } catch (e) {}
          await fsRemove(tmp);
          throw new Error('源/目标校验不一致：' + aggTmp.files + '/' + aggTmp.bytes + ' vs ' + aggLegacy.files + '/' + aggLegacy.bytes);
        }
      }
      try { await fsRename(tmp, dest); }
      catch (e2) {
        mode = 'merge';
        /* 从 .tmp_ 合并到最终 dest：清除 staging 阶段的 journal 键，确保逐文件真实落地并校验 */
        Object.keys(journal.files || {}).forEach(function (k) {
          if (k.indexOf(name + '/') === 0) delete journal.files[k];
        });
        await writeJsonAtomic(MIGRATE_JOURNAL, journal);
        var l3 = await collectRelFiles(tmp);
        for (var n = 0; n < l3.length; n++) {
          var f3 = tmp + '/' + l3[n], st3 = await fsStat(f3);
          await migratePutFile(f3, dest + '/' + l3[n], st3 ? st3.size : null, journal, name + '/' + l3[n]);
        }
        await fsRemove(tmp);
      }
      /* 校验通过后才删旧目录；复制模式下 legacy 仍完整 */
      if (await fsStat(legacy)) await fsRemove(legacy);
    }
    var idx = await readFullIndex();
    if (!idx.extensions[name]) {
      var agg = await dirAggregate(dest);
      idx.extensions[name] = { name: name, source: '旧版扩展自动迁移', files: agg.files, bytes: agg.bytes,
        origBytes: agg.bytes, entries: {}, version: '1.0', status: 'active', installedAt: Date.now(), enabled: true };
      await writeFullIndex(idx);
    }
    journal.exts[name].state = 'done';
    journal.exts[name].mode = mode;
    journal.exts[name].finishedAt = Date.now();
    await writeJsonAtomic(MIGRATE_JOURNAL, journal);
    return { name: name, files: aggLegacy.files, bytes: aggLegacy.bytes, mode: mode };
  }
  async function countBackedUpLegacy(name) {
    var files = await collectRelFiles(POOL_ROOT + '/.bak_migrate_legacy_' + name);
    return files.length;
  }
  async function loadMigrateJournal() {
    try {
      var r = await fs().readFile({ path: normPath(MIGRATE_JOURNAL), directory: DIRECTORY });
      var o = JSON.parse(utf8dec(toBytes(r && r.data ? r.data : '')));
      if (o && o.version === 1 && o.exts) return o;
    } catch (e) {}
    return { version: 1, startedAt: Date.now(), status: 'running', exts: {}, files: {} };
  }
  async function migrateRun(isAuto) {
    if (migrate.running) return migrateSummary();
    migrate.running = true; migrate.auto = !!isAuto; migrate.phase = 'scan';
    migrate.startedAt = Date.now(); migrate.finishedAt = 0; migrate.lastError = '';
    migrate.results = []; migrate.done = 0; migrate.failed = 0; migrate.bytes = 0; migrate.files = 0;
    migrate.linkCount = 0; migrate.renameCount = 0; migrate.copyCount = 0;
    emit('perfMigrate', migrateSummary());
    try {
      var scan = await migrateScan();
      var conflicts = await readConflicts();
      migrate.conflicts = conflicts.conflicts.slice();
      migrate.conflictPending = conflicts.pending;
      if (!scan.legacy.length) {
        migrate.phase = migrate.conflictPending ? 'conflicts' : 'idle';
        migrate.finishedAt = Date.now();
        emit('perfMigrate', migrateSummary());
        return migrateSummary();
      }
      migrate.total = scan.legacy.length;
      await fsMkdir(MIGRATE_ROOT + '/backup');
      await migrateBackupManifests();
      migrate.linkSupported = await migrateProbeLink();
      var journal = await loadMigrateJournal(); /* 保留历史 journal，实现中断幂等续迁 */
      journal.status = 'running';
      await writeJsonAtomic(MIGRATE_JOURNAL, journal);
      for (var i = 0; i < scan.legacy.length; i++) {
        var name = scan.legacy[i];
        migrate.phase = 'running';
        emit('perfMigrate', migrateSummary());
        try {
          var res = await migrateOne(name, journal, conflicts);
          if (res.mode === 'conflicts') {
            migrate.done++;
            migrate.results.push(Object.assign({ status: 'conflicts' }, res));
          } else {
            migrate.done++; migrate.files += res.files; migrate.bytes += res.bytes;
            migrate.results.push(Object.assign({ status: 'done' }, res));
          }
        } catch (e) {
          migrate.failed++;
          var msg = errMsg(e);
          migrate.lastError = name + '：' + msg;
          journal.exts[name] = Object.assign({}, journal.exts[name] || {}, { state: 'failed', error: msg, at: Date.now() });
          await writeJsonAtomic(MIGRATE_JOURNAL, journal);
          migrate.results.push({ name: name, status: 'failed', error: msg });
          await logGovernance('MIGRATE FAIL ' + name + ' : ' + msg);
        }
        emit('perfMigrate', migrateSummary());
      }
      await saveConflicts(conflicts);
      journal.status = migrate.failed ? 'partial' : (migrate.conflictPending ? 'conflicts' : 'done');
      journal.finishedAt = Date.now();
      await writeJsonAtomic(MIGRATE_JOURNAL, journal);
      migrate.phase = migrate.failed ? 'partial' : (migrate.conflictPending ? 'conflicts' : 'done');
      migrate.finishedAt = Date.now();
      if (migrate.done > 0) {
        try { await refreshState(); } catch (e) {}
      }
      emit('perfMigrate', migrateSummary());
      /* 仅在所有扩展 journal 完成后清理残留的 .tmp_migrate_*（仅壳层临时目录） */
      if (!migrate.failed && !migrate.conflictPending) {
        try {
          var dirs = await fsReaddir(POOL_ROOT + '/extension');
          for (var d = 0; d < dirs.length; d++) {
            if (dirs[d].type === 'directory' && dirs[d].name.indexOf('.tmp_migrate_') === 0) {
              await fsRemove(POOL_ROOT + '/extension/' + dirs[d].name);
            }
          }
        } catch (e) {}
      }
      return migrateSummary();
    } catch (e) {
      migrate.phase = 'failed'; migrate.lastError = errMsg(e); migrate.finishedAt = Date.now();
      emit('perfMigrate', migrateSummary());
      return migrateSummary();
    } finally {
      migrate.running = false;
    }
  }
  async function migrateConflictResolve(spec) {
    var conflicts = await readConflicts();
    var s = String(spec || '');
    try {
      var parsed = JSON.parse(s);
      var arr = Array.isArray(parsed) ? parsed : (parsed.decisions || []);
      arr.forEach(function (d) {
        conflicts.conflicts.forEach(function (c) {
          if ((d.id && c.id === d.id) || (c.name === d.name && c.rel === d.rel)) {
            c.decision = ['keep_new', 'keep_old', 'manual'].indexOf(d.decision) >= 0 ? d.decision : 'pending';
            if (c.decision === 'manual' && d.manualRel) c.manualRel = String(d.manualRel).replace(/^\/+|\.\./g, '');
            c.resolvedAt = Date.now();
          }
        });
      });
    } catch (e) {
      var m = /^(all|([^:]+)):(keep_new|keep_old)$/.exec(s);
      if (m) {
        conflicts.conflicts.forEach(function (c) {
          if (m[1] === 'all' || c.id === m[2] || c.name === m[2]) {
            c.decision = m[3]; c.resolvedAt = Date.now();
          }
        });
      }
    }
    await saveConflicts(conflicts);
    return migrateRun(false);
  }
  async function migrateAuto() {
    try {
      var scan = await migrateScan();
      var conflicts = await readConflicts();
      if (scan.legacy.length || conflicts.pending) return migrateRun(true);
      migrate.conflicts = conflicts.conflicts.slice();
      migrate.conflictPending = conflicts.pending;
      emit('perfMigrate', migrateSummary());
    } catch (e) {}
    return migrateSummary();
  }

  /* ======================= 对外 API（与旧薄壳原生桥 1:1） ======================= */
  perf.governance.enabled = governanceEnabled();
  /* ======================= M42 · 双通道更新中心 =======================
     通道一「无名杀上游官方更新」：libnoname/noname（GPL-3.0）公开 release，
       GitHub Releases API 多源检测（GitHub / 社区镜像 / 自建缓存 / 用户自定义），
       只取官方 noname.full.zip / noname.core.zip（严禁 sourcecode / pr-branch），
       按 path+sha256 与本地内核副本差量比对，只下变化文件（HTTP Range），
       逐文件 SHA256 校验 + .tmp 原子改名 + 断点续传 + 暂停取消 + 空间预检，
       仅覆盖本体路径（extension/、存档、键位、壳层文件一律不动），
       应用前整批备份 .bak_upstream/<版本>/，任一失败整批回滚；
       更新落 geweisha_pool/upstream/files/，运行时/SW 路由优先该目录再回退 APK assets。
     通道二「戈帷杀第三方额外更新」：local-manifest.json 独立版本、独立备份
       .bak_update/、独立回滚，内容仅限壳层自有文件（geweisha_*、credits.js），
       与通道一完全隔离，UI 明确标注，互不污染清单。
     口径：不连三国杀官方（游卡）服务器与商业服务；上游官方更新检测属于
       GPL-3.0 开源项目的正常上游同步，与三国杀官方（游卡）毫无关系。 */
  var UP_DIR = 'geweisha_pool/upstream';
  var UP_FILES = UP_DIR + '/files';
  var UP_MANIFEST = UP_DIR + '/manifest.json';
  var UP_JOURNAL = UP_DIR + '/journal.json';
  var UP_BAK = 'geweisha_pool/.bak_upstream';
  var UP_SHELL_DIR = 'geweisha_pool/shell';
  var UP_SHELL_FILES = UP_SHELL_DIR + '/files';
  var UP_SHELL_MANIFEST = UP_SHELL_DIR + '/local-manifest.json';
  var UP_SHELL_JOURNAL = UP_SHELL_DIR + '/journal.json';
  var UP_SHELL_BAK = 'geweisha_pool/.bak_update';
  var UP_KERNEL_COPYRIGHT = 'libnoname/noname（GPL-3.0 开源项目，保留许可证与原作者致谢）';
  /* 上游本体路径白名单：仅这些前缀/文件允许被上游更新覆盖 */
  var UP_BODY_ALLOW = ['noname.js', 'service-worker.js', 'game/', 'character/', 'mode/', 'src/',
    'library/', 'image/', 'audio/', 'font/', 'theme/', 'layout/', 'config/', 'code/'];
  /* 壳层自有文件（含 M37 补丁过的 preload.js / index.html）：上游更新严禁覆盖 */
  var UP_SHELL_OWNED = ['index.html', 'preload.js', 'credits.js', 'geweisha_bridge.js',
    'geweisha_runtime.js', 'geweisha_sw.js', 'geweisha_lobby.js', 'geweisha_settings.html',
    'geweisha_bundle_index.json', 'extension/', 'save/'];
  var LS_UP_SOURCE = 'gw.upSource', LS_UP_AUTO = 'gw.upAutoCheck', LS_UP_LAST = 'gw.upLastCheck',
      LS_UP_IGNORE = 'gw.upIgnoreTag';
  var UP_BASE_SOURCES = [
    { id: 'github', label: 'GitHub 官方 API',
      api: 'https://api.github.com/repos/libnoname/noname/releases/latest',
      dl: 'https://github.com/libnoname/noname/releases/download/' },
    { id: 'ghproxy', label: '社区镜像（ghproxy.net）',
      api: 'https://ghproxy.net/https://api.github.com/repos/libnoname/noname/releases/latest',
      dl: 'https://ghproxy.net/https://github.com/libnoname/noname/releases/download/' },
    { id: 'selfcache', label: '戈帷杀自建缓存',
      api: (location.origin || '') + '/upstream-cache/latest.json',
      dl: (location.origin || '') + '/upstream-cache/' }
  ];
  var up = {
    phase: 'idle', channel: null, running: false, paused: false, cancelReq: false,
    local: null, remote: null, shellLocal: null, shellRemote: null,
    progress: { totalBytes: 0, doneBytes: 0, fileIndex: 0, fileCount: 0, speedBps: 0, etaSec: 0, currentFile: '' },
    lastError: '', startedAt: 0, finishedAt: 0, sourceUsed: '', plan: null, autoNote: ''
  };
  function upSources() {
    var arr = UP_BASE_SOURCES.slice();
    try {
      var c = P.localStorage.getItem(LS_UP_SOURCE);
      if (c) {
        var o = JSON.parse(c);
        /* M43：用户自定义源优先（插到最前），便于自建缓存与镜像排障 */
        if (o && o.api) arr.unshift({ id: 'custom', label: '自定义更新源', api: String(o.api), dl: String(o.dl || o.api) });
      }
    } catch (e) {}
    return arr;
  }
  function upSummary() {
    return {
      phase: up.phase, channel: up.channel, running: up.running, paused: up.paused,
      local: up.local, remote: up.remote, shellLocal: up.shellLocal, shellRemote: up.shellRemote,
      progress: up.progress, lastError: up.lastError, sourceUsed: up.sourceUsed,
      autoCheck: P.localStorage.getItem(LS_UP_AUTO) !== '0',
      lastCheckAt: Number(P.localStorage.getItem(LS_UP_LAST)) || 0,
      ignoreTag: P.localStorage.getItem(LS_UP_IGNORE) || '',
      sources: upSources().map(function (s) { return { id: s.id, label: s.label, api: s.api }; }),
      plan: up.plan,
      kernelCopyright: UP_KERNEL_COPYRIGHT,
      shellVersion: 'M42（第三方增量）',
      compliance: '不连三国杀官方（游卡）服务器与商业服务；本体上游为 libnoname/noname（GPL-3.0），上游官方更新通过该项目公开 release 获取，属正常上游开源同步'
    };
  }
  function upPush() { emit('upStatus', upSummary()); }
  function upSemver(v) {
    var m = /(\d+)\.(\d+)\.(\d+)/.exec(String(v || ''));
    return m ? [+m[1], +m[2], +m[3]] : [0, 0, 0];
  }
  function upNewer(remoteTag, localV) {
    var r = upSemver(remoteTag), l = upSemver(localV);
    for (var i = 0; i < 3; i++) { if (r[i] !== l[i]) return r[i] > l[i]; }
    return false;
  }
  function isUpstreamBodyPath(name) {
    var n = String(name || '').replace(/\\/g, '/');
    if (n.charAt(0) === '/') n = n.slice(1);
    if (!n || /(^|\/)\./.test(n) || /\/$/.test(n)) return false;
    for (var i = 0; i < UP_SHELL_OWNED.length; i++) {
      var o = UP_SHELL_OWNED[i];
      if (o.slice(-1) === '/' ? n.indexOf(o) === 0 : n === o || n.indexOf(o) === 0 && n.charAt(o.length) === '.') return false;
    }
    if (n.indexOf('extension/') === 0 || n.indexOf('save/') === 0) return false;
    for (var j = 0; j < UP_BODY_ALLOW.length; j++) {
      var a = UP_BODY_ALLOW[j];
      if (a.slice(-1) === '/' ? n.indexOf(a) === 0 : n === a) return true;
    }
    return false;
  }
  async function upLocalBytes(path) {
    /* 优先更新后的内核副本，再回退 APK assets（WebViewAssetLoader 同源 fetch） */
    try {
      var d = await fs().readFile({ path: normPath(UP_FILES + '/' + path), directory: DIRECTORY });
      if (d && d.data != null) return toBytes(d.data);
    } catch (e) {}
    try {
      var r = await fetch(path, { cache: 'no-store' });
      if (r && r.ok) return new Uint8Array(await r.arrayBuffer());
    } catch (e) {}
    return null;
  }
  async function upParseLocalVersion() {
    /* 依次：更新副本 manifest.json → game/update.js → package.json → 默认 1.11.7 */
    var m = await readJsonFile(UP_MANIFEST);
    if (m && m.version) return { version: String(m.version).replace(/^v/, ''), updated: true, tag: m.version };
    for (var i = 0; i < ['game/update.js', 'package.json', 'game.js']; i++) {
      try {
        var r = await fetch(['game/update.js', 'package.json', 'game.js'][i], { cache: 'no-store' });
        if (!r || !r.ok) continue;
        var txt = await r.text();
        var mv = /version["']?\s*[:=]\s*["'](\d+\.\d+(?:\.\d+)?)/.exec(txt) || /["']?(\d+\.\d+\.\d+)["']?/.exec(txt);
        if (mv) return { version: mv[1], updated: false, from: ['game/update.js', 'package.json', 'game.js'][i] };
      } catch (e) {}
    }
    return { version: KERNEL_VERSION, updated: false, from: '默认（内核随包 v' + KERNEL_VERSION + '）' };
  }
  async function upFetchRelease(source, timeoutMs) {
    var ctl = typeof AbortController === 'function' ? new AbortController() : null;
    var t = setTimeout(function () { try { if (ctl) ctl.abort(); } catch (e) {} }, timeoutMs || 15000);
    try {
      var r = await fetch(source.api + (source.api.indexOf('?') >= 0 ? '&' : '?') + '_t=' + Date.now(),
        { cache: 'no-store', headers: { Accept: 'application/vnd.github+json' }, signal: ctl ? ctl.signal : undefined });
      if (!r || !r.ok) throw new Error('HTTP ' + (r ? r.status : '无响应'));
      var d = await r.json();
      if (!d || !d.tag_name) throw new Error('响应缺少 tag_name');
      var assets = {};
      (d.assets || []).forEach(function (a) {
        assets[a.name] = { name: a.name, size: a.size, url: a.browser_download_url || (source.dl + d.tag_name + '/' + a.name) };
      });
      return {
        tag: String(d.tag_name), version: String(d.tag_name).replace(/^v/, ''),
        publishedAt: d.published_at || '', body: String(d.body || ''),
        htmlUrl: d.html_url || ('https://github.com/libnoname/noname/releases/tag/' + d.tag_name),
        fullZip: assets['noname.full.zip'] || null, coreZip: assets['noname.core.zip'] || null,
        fullSha: assets['noname.full.zip.sha256'] || null, coreSha: assets['noname.core.zip.sha256'] || null,
        sourceId: source.id
      };
    } finally { clearTimeout(t); }
  }
  async function upCheck(isManual) {
    if (up.running) return upSummary();
    up.phase = 'checking'; up.lastError = ''; up.remote = null; upPush();
    var srcs = upSources();
    for (var i = 0; i < srcs.length; i++) {
      try {
        var rel = await upFetchRelease(srcs[i]);
        rel.local = await upParseLocalVersion();
        rel.hasUpdate = upNewer(rel.tag, rel.local.version);
        rel.ignored = P.localStorage.getItem(LS_UP_IGNORE) === rel.tag;
        up.remote = rel; up.sourceUsed = srcs[i].label;
        P.localStorage.setItem(LS_UP_LAST, String(Date.now()));
        up.phase = 'checked'; upPush();
        await logGovernance('UP CHECK ' + rel.tag + ' via ' + srcs[i].id + (rel.hasUpdate ? ' (hasUpdate)' : ''));
        return upSummary();
      } catch (e) {
        up.lastError = srcs[i].label + '：' + errMsg(e);
        await logGovernance('UP CHECK FAIL ' + srcs[i].id + ' : ' + errMsg(e)).catch(function () {});
      }
    }
    up.phase = 'check-failed'; upPush();
    /* 网络失败静默记日志，不弹错误、不阻塞进入游戏 */
    return upSummary();
  }
  async function upDailyCheck() {
    if (P.localStorage.getItem(LS_UP_AUTO) === '0') return;
    var last = Number(P.localStorage.getItem(LS_UP_LAST)) || 0;
    if (Date.now() - last < 86400000) return;
    try { await upCheck(false); } catch (e) { /* 静默 */ }
  }
  function upBytesHuman(n) {
    if (n >= 1073741824) return (n / 1073741824).toFixed(2) + ' GB';
    if (n >= 1048576) return (n / 1048576).toFixed(1) + ' MB';
    if (n >= 1024) return (n / 1024).toFixed(1) + ' KB';
    return n + ' B';
  }
  /* HTTP Range 只读源：中央目录与单个文件按 Range 拉取，只下变化部分。
     暂停＝两次 read 之间挂起；取消＝立即抛出；速度/剩余时间实时回传。 */
  function upHttpSource(url, tracker) {
    var size = null, ranged = null;
    async function probe() {
      if (size != null) return;
      var r = await fetch(url + (url.indexOf('?') >= 0 ? '&' : '?') + '_t=' + Date.now(), { cache: 'no-store', headers: { Range: 'bytes=0-0' } });
      if (r.status === 206) {
        ranged = true;
        var cr = r.headers.get('Content-Range') || '';
        var m = /\/(\d+)$/.exec(cr);
        if (!m) throw new Error('更新源未返回 Content-Range 总长');
        size = Number(m[1]);
      } else if (r.status === 200) {
        var cl = r.headers.get('Content-Length');
        if (!cl) throw new Error('更新源既不支持 Range 也未返回总长，无法安全差量更新；请在设置中更换更新源');
        ranged = false; size = Number(cl);
      } else throw new Error('HTTP ' + r.status);
      try { if (r.body && r.body.cancel) await r.body.cancel(); } catch (e) {}
    }
    return {
      probe: probe,
      get size() { return size; },
      get ranged() { return ranged; },
      read: async function (off, len) {
        await probe();
        if (up.cancelReq) throw new Error('已取消');
        while (up.paused) { await new Promise(function (r) { setTimeout(r, 220); }); if (up.cancelReq) throw new Error('已取消'); }
        var r = await fetch(url + (url.indexOf('?') >= 0 ? '&' : '?') + '_t=' + Date.now(),
          { cache: 'no-store', headers: ranged ? { Range: 'bytes=' + off + '-' + (off + len - 1) } : {} });
        if (ranged && r.status !== 206) throw new Error('Range 请求被拒（HTTP ' + r.status + '）');
        if (!r.ok) throw new Error('HTTP ' + r.status);
        var buf = new Uint8Array(await r.arrayBuffer());
        if (buf.length !== Math.min(len, size - off)) throw new Error('读取长度不符：' + url);
        if (tracker) { tracker.doneBytes += buf.length; up.progress.doneBytes = tracker.doneBytes; upProgressTick(); }
        return buf;
      }
    };
  }
  function upProgressTick() {
    var p = up.progress;
    var now = Date.now();
    if (!up._tickAt) { up._tickAt = now; up._tickBytes = p.doneBytes; return; }
    var dt = (now - up._tickAt) / 1000;
    if (dt >= 0.7) {
      p.speedBps = Math.max(0, Math.round((p.doneBytes - up._tickBytes) / dt));
      up._tickAt = now; up._tickBytes = p.doneBytes;
      p.etaSec = p.speedBps > 0 ? Math.max(0, Math.round((p.totalBytes - p.doneBytes) / p.speedBps)) : 0;
      upPush();
    }
  }
  function upGuardRunning() { if (up.running) throw new Error('已有更新任务在进行'); }
  async function upSpacePrecheck(needBytes) {
    /* 备份 + 新文件双份余量粗检：以已有 pool 备份目录惯例估计可用空间 */
    try {
      if (navigator.storage && navigator.storage.estimate) {
        var est = await navigator.storage.estimate();
        var free = (est.quota || 0) - (est.usage || 0);
        if (free && free < needBytes * 1.6) throw new Error('空间预检不足：需约 ' + upBytesHuman(needBytes * 1.6) + '（含备份余量），可用约 ' + upBytesHuman(free));
      }
    } catch (e) { if (/空间预检不足/.test(String(e.message || e))) throw e; }
    return true;
  }
  async function upReadRemoteSha(url) {
    try {
      var r = await fetch(url, { cache: 'no-store' });
      if (!r || !r.ok) return '';
      var t = await r.text();
      var m = /[0-9a-f]{64}/i.exec(t);
      return m ? m[0].toLowerCase() : '';
    } catch (e) { return ''; }
  }
  /* 差量计划：Range 读 full.zip / core.zip 中央目录（仅几十 KB），
     与本地内核副本逐文件比 sha256，得到变化清单；变化文件都能被 core.zip
     覆盖时优先小包，否则用 full.zip。严禁使用 sourcecode / pr-branch 包。 */
  async function upBuildPlan(rel) {
    if (!rel.coreZip && !rel.fullZip) throw new Error('该 release 未提供 noname.full.zip / noname.core.zip，禁止用 sourcecode 包更新');
    up.phase = 'planning'; upPush();
    var cdFetch = async function (asset) {
      var src = upHttpSource(asset.url, null);
      await src.probe();
      if (!src.ranged) return { asset: asset, src: src, zip: null, noRange: true };
      var zip = await parseZip(src);
      return { asset: asset, src: src, zip: zip, noRange: false };
    };
    var full = await cdFetch(rel.fullZip || rel.coreZip);
    if (full.noRange) throw new Error('更新源不支持 Range 断点取段；请更换更新源（GitHub 官方或镜像）');
    var core = rel.coreZip ? await cdFetch(rel.coreZip) : null;
    var changed = [], scanned = 0, fullZipChosen = false;
    var cand = full.zip.entries;
    for (var i = 0; i < cand.length; i++) {
      var e = cand[i];
      if (e.isDir || !isUpstreamBodyPath(e.name)) continue;
      scanned++;
      var local = await upLocalBytes(e.name);
      var lsize = local ? local.length : -1;
      if (lsize === e.usize) {
        var lh = await sha256Hex(local);
        var zipBytes = await full.zip.read(e);
        var zh = await sha256Hex(zipBytes);
        if (lh === zh) continue;
        changed.push({ name: e.name, entry: e, size: e.usize, from: 'zip' });
      } else {
        changed.push({ name: e.name, entry: e, size: e.usize, from: 'zip' });
      }
    }
    if (!changed.length) return { changed: [], asset: null, zip: null, scanned: scanned, note: '本地已是该版本，无需更新' };
    if (core && core.zip) {
      var allInCore = changed.every(function (c) { return !!core.zip.byName.get(c.name); });
      if (allInCore) return { changed: changed, asset: core.asset, zip: core.zip, scanned: scanned, note: '变化文件全部在 noname.core.zip 内，按上游要求仅下载小包差量' };
    }
    fullZipChosen = true;
    return { changed: changed, asset: full.asset, zip: full.zip, scanned: scanned,
      note: '变化文件含 core.zip 未覆盖内容（如图片/音频），按上游要求使用 noname.full.zip 差量' + (fullZipChosen ? '' : '') };
  }
  async function upBackupOne(path, targetTag) {
    var local = await upLocalBytes(path);
    if (local == null) return null;
    var dst = UP_BAK + '/' + targetTag + '/' + path;
    await fsMkdir(dst.slice(0, dst.lastIndexOf('/')));
    await fsWrite(dst, local);
    return dst;
  }
  async function upApply(opts) {
    opts = opts || {};
    upGuardRunning();
    var rel = up.remote;
    if (opts.channel === 'shell') return upShellApply(opts);
    if (!rel) throw new Error('请先检查上游更新');
    if (!rel.hasUpdate && !opts.force) throw new Error('当前已是最新版本 ' + rel.local.version);
    if (P.localStorage.getItem(LS_UP_IGNORE) === rel.tag && !opts.force) throw new Error('该版本已被忽略，可在更新中心恢复提示');
    up.running = true; up.channel = 'upstream'; up.paused = false; up.cancelReq = false;
    up.phase = 'confirm'; up.lastError = ''; up.startedAt = Date.now(); up.finishedAt = 0;
    up.progress = { totalBytes: 0, doneBytes: 0, fileIndex: 0, fileCount: 0, speedBps: 0, etaSec: 0, currentFile: '' };
    upPush();
    try {
      var plan = await upBuildPlan(rel);
      up.plan = { changed: plan.changed.map(function (c) { return { name: c.name, size: c.size }; }),
        note: plan.note, scanned: plan.scanned, tag: rel.tag };
      if (!plan.changed.length) {
        up.phase = 'uptodate'; up.finishedAt = Date.now(); upPush();
        return upSummary();
      }
      await upSpacePrecheck(plan.changed.reduce(function (s, c) { return s + c.size; }, 0));
      var journal = (await readJsonFile(UP_JOURNAL)) || { version: 2, channel: 'upstream', target: rel.tag, files: {} };
      if (journal.target !== rel.tag) journal = { version: 2, channel: 'upstream', target: rel.tag, files: {} };
      await writeJsonAtomic(UP_JOURNAL, journal);
      up.phase = 'downloading';
      up.progress.fileCount = plan.changed.length;
      up.progress.totalBytes = plan.changed.reduce(function (s, c) { return s + c.size; }, 0);
      var applied = [];
      up._applied = applied;
      var tracker = { doneBytes: up.progress.doneBytes };
      for (var i = 0; i < plan.changed.length; i++) {
        var c = plan.changed[i];
        up.progress.fileIndex = i + 1; up.progress.currentFile = c.name;
        var jk = journal.files[c.name];
        if (jk && jk.state === 'done') { applied.push({ name: c.name, resumed: true }); continue; }
        var bytes = await plan.zip.read(c.entry);
        if (bytes.length !== c.size) throw new Error('解压长度不符：' + c.name);
        var h = await sha256Hex(bytes);
        if (jk && jk.sha256 && jk.sha256 !== h) { delete journal.files[c.name]; throw new Error('断点校验不一致，已重置：' + c.name); }
        await upSpacePrecheck(c.size);
        if (!jk || jk.state !== 'backed') {
          var bak = await upBackupOne(c.name, rel.tag);
          journal.files[c.name] = { state: 'backed', bak: bak, sha256: h, size: c.size, at: Date.now() };
          await writeJsonAtomic(UP_JOURNAL, journal);
        }
        await fsMkdir(normPath(UP_FILES + '/' + c.name).slice(0, normPath(UP_FILES + '/' + c.name).lastIndexOf('/')) || UP_FILES);
        var tmp = UP_FILES + '/' + c.name + '.tmp_m42';
        await fsWrite(tmp, bytes);
        await fsRename(tmp, UP_FILES + '/' + c.name);
        var verify = await upLocalBytes(c.name);
        var vh = await sha256Hex(verify);
        if (vh !== h) throw new Error('落盘校验失败：' + c.name);
        journal.files[c.name] = { state: 'done', sha256: h, size: c.size, at: Date.now() };
        await writeJsonAtomic(UP_JOURNAL, journal);
        applied.push({ name: c.name, resumed: false });
      }
      /* 应用成功：写内核副本 manifest，同步 .index.json kernel 字段，清理 SW 缓存 */
      var manifest = { version: rel.tag, kernel: rel.version, upstream: UP_KERNEL_COPYRIGHT,
        releaseUrl: rel.htmlUrl, publishedAt: rel.publishedAt, appliedAt: Date.now(),
        updatedFiles: applied.map(function (a) { return a.name; }),
        files: journal.files, shell: false };
      await writeJsonAtomic(UP_MANIFEST, manifest);
      try {
        var idx = await readFullIndex();
        if (idx.kernel !== rel.version) { idx.kernel = rel.version; await writeJsonAtomic(INDEX_PATH, idx); }
      } catch (e) {}
      await upPurgeCaches();
      try { if (rt() && rt().applyKernelManifest) await rt().applyKernelManifest(manifest); } catch (e) {}
      P.localStorage.removeItem(LS_UP_IGNORE);
      up.phase = 'done'; up.finishedAt = Date.now();
      up.progress.currentFile = '';
      await logGovernance('UP APPLY OK ' + rel.tag + ' files=' + applied.length);
      upPush();
      return upSummary();
    } catch (e) {
      up.lastError = errMsg(e);
      up.phase = /已取消/.test(up.lastError) ? 'cancelled' : (up.paused ? 'paused' : 'failed');
      await logGovernance('UP APPLY FAIL : ' + up.lastError).catch(function () {});
      /* 任一文件校验或应用失败即整批回滚，保证「更新失败仍可正常进游戏」 */
      try {
        if (up._applied && up._applied.length) await upRollback(up._applied.map(function (a) { return a.name; }), rel.tag);
      } catch (e2) {}
      upPush();
      return upSummary();
    } finally {
      up.running = false; up.channel = null;
    }
  }
  async function upRollback(appliedNames, tag) {
    /* 任一文件校验或应用失败即整批回滚，保证「更新失败仍可正常进游戏」 */
    var jk = (await readJsonFile(UP_JOURNAL)) || { files: {} };
    for (var i = 0; i < appliedNames.length; i++) {
      var name = appliedNames[i], rec = jk.files[name];
      try {
        if (rec && rec.bak) {
          var b = await fs().readFile({ path: normPath(rec.bak), directory: DIRECTORY }).catch(function () { return null; });
          if (b && b.data != null) await fsWrite(UP_FILES + '/' + name, toBytes(b.data));
          else await fsRemove(UP_FILES + '/' + name);
        } else {
          await fsRemove(UP_FILES + '/' + name);
        }
        if (jk.files[name]) jk.files[name].state = 'rolled-back';
      } catch (e) {}
    }
    await writeJsonAtomic(UP_JOURNAL, jk);
    try { await fsRemove(UP_MANIFEST); } catch (e) {}
    try { if (rt() && rt().applyKernelManifest) await rt().applyKernelManifest(null); } catch (e) {}
    await upPurgeCaches();
    await logGovernance('UP ROLLBACK ' + tag + ' files=' + appliedNames.length);
  }
  async function upRestore() {
    /* 一键还原到 v1.11.7 上游本体：删除更新副本与 manifest（APK 内置即 1.11.7 基线），
       .bak_upstream 备份保留；不动 extension/、存档、键位与壳层文件。 */
    upGuardRunning();
    var m = await readJsonFile(UP_MANIFEST);
    try { await fsRemove(UP_DIR); } catch (e) {}
    try { await fsRemove(UP_JOURNAL); } catch (e) {}
    try {
      var idx = await readFullIndex();
      if (idx.kernel !== KERNEL_VERSION) { idx.kernel = KERNEL_VERSION; await writeJsonAtomic(INDEX_PATH, idx); }
    } catch (e) {}
    await upPurgeCaches();
    try { if (rt() && rt().applyKernelManifest) await rt().applyKernelManifest(null); } catch (e) {}
    up.local = await upParseLocalVersion();
    up.phase = 'restored'; up.lastError = '';
    await logGovernance('UP RESTORE from ' + (m && m.version ? m.version : 'unknown'));
    upPush();
    return upSummary();
  }
  async function upPurgeCaches() {
    /* 清理 SW CacheStorage 与相关 WebView 缓存，防止 M37 旧 SW 缓存盖住新内核 */
    try {
      if (typeof navigator !== 'undefined' && navigator.serviceWorker && navigator.serviceWorker.controller) {
        navigator.serviceWorker.controller.postMessage({ type: 'gw-cache-purge' });
      }
    } catch (e) {}
    try { if (rt() && rt().clearCache) rt().clearCache(); } catch (e) {}
    try { if (typeof caches !== 'undefined' && caches.keys) { (await caches.keys()).forEach(function (k) { if (k.indexOf('gw-') === 0) caches.delete(k); }); } } catch (e) {}
  }
  /* ---------- 通道二：戈帷杀第三方额外更新（local-manifest.json，完全隔离） ---------- */
  async function upShellRemote() {
    var urls = [(location.origin || '') + '/shell-manifest.json'];
    try {
      var c = P.localStorage.getItem(LS_UP_SOURCE);
      if (c) { var o = JSON.parse(c); if (o && o.shell) urls.unshift(String(o.shell)); }
    } catch (e) {}
    for (var i = 0; i < urls.length; i++) {
      try {
        var r = await fetch(urls[i] + (urls[i].indexOf('?') >= 0 ? '&' : '?') + '_t=' + Date.now(), { cache: 'no-store' });
        if (!r || !r.ok) continue;
        var d = await r.json();
        if (d && d.version && Array.isArray(d.items)) { d.from = urls[i]; return d; }
      } catch (e) {}
    }
    return null;
  }
  async function upShellApply(opts) {
    opts = opts || {};
    upGuardRunning();
    var remote = up.shellRemote || await upShellRemote();
    if (remote) up.shellRemote = remote;
    if (!remote) throw new Error('未获取到戈帷杀第三方额外更新清单（shell-manifest.json）');
    var local = await readJsonFile(UP_SHELL_MANIFEST);
    if (local && local.version === remote.version && !opts.force) {
      up.shellRemote = remote; up.phase = 'shell-uptodate'; upPush();
      return upSummary();
    }
    for (var i = 0; i < remote.items.length; i++) {
      var it = remote.items[i];
      if (!UP_SHELL_OWNED.some(function (o) { return it.path === o || (o.slice(-1) === '/' && it.path.indexOf(o) === 0); })
          && !/^geweisha_/.test(it.path) && it.path !== 'credits.js') {
        throw new Error('第三方更新清单包含非壳层文件，已拒绝：' + it.path);
      }
    }
    up.running = true; up.channel = 'shell'; up.paused = false; up.cancelReq = false;
    up.phase = 'downloading'; up.lastError = ''; up.startedAt = Date.now();
    up.progress = { totalBytes: 0, doneBytes: 0, fileIndex: 0, fileCount: remote.items.length, speedBps: 0, etaSec: 0, currentFile: '' };
    upPush();
    var journal = (await readJsonFile(UP_SHELL_JOURNAL)) || { version: 1, channel: 'shell', files: {} };
    if (journal.target !== remote.version) journal = { version: 1, channel: 'shell', target: remote.version, files: {} };
    var applied = [];
    try {
      for (var k = 0; k < remote.items.length; k++) {
        var item = remote.items[k];
        up.progress.currentFile = item.path; up.progress.fileIndex = k + 1;
        if (up.cancelReq) throw new Error('已取消');
        while (up.paused) { await new Promise(function (r) { setTimeout(r, 220); }); if (up.cancelReq) throw new Error('已取消'); }
        var jr = journal.files[item.path];
        if (jr && jr.state === 'done' && jr.sha256 === item.sha256) { applied.push(item.path); continue; }
        var r2 = await fetch(item.url || item.path, { cache: 'no-store' });
        if (!r2 || !r2.ok) throw new Error('下载失败 HTTP ' + (r2 ? r2.status : '?') + '：' + item.path);
        var bytes = new Uint8Array(await r2.arrayBuffer());
        up.progress.doneBytes += bytes.length; up.progress.totalBytes += bytes.length; upProgressTick();
        var h = await sha256Hex(bytes);
        if (item.sha256 && h !== String(item.sha256).toLowerCase()) throw new Error('SHA256 校验失败：' + item.path);
        if (!jr || jr.state !== 'backed') {
          var old = await upLocalBytes(item.path);
          if (old != null) {
            var bd = UP_SHELL_BAK + '/' + remote.version + '/' + item.path;
            await fsMkdir(bd.slice(0, bd.lastIndexOf('/')));
            await fsWrite(bd, old);
          }
          journal.files[item.path] = { state: 'backed', sha256: h, at: Date.now() };
          await writeJsonAtomic(UP_SHELL_JOURNAL, journal);
        }
        await fsMkdir(normPath(UP_SHELL_FILES + '/' + item.path).slice(0, normPath(UP_SHELL_FILES + '/' + item.path).lastIndexOf('/')) || UP_SHELL_FILES);
        var tmp = UP_SHELL_FILES + '/' + item.path + '.tmp_m42';
        await fsWrite(tmp, bytes);
        await fsRename(tmp, UP_SHELL_FILES + '/' + item.path);
        journal.files[item.path] = { state: 'done', sha256: h, size: bytes.length, category: item.category || '更新', at: Date.now() };
        await writeJsonAtomic(UP_SHELL_JOURNAL, journal);
        applied.push(item.path);
      }
      var manifest = { version: remote.version, updatedAt: remote.updatedAt || Date.now(),
        appliedAt: Date.now(), channel: 'geweisha-third-party', items: remote.items, shell: true };
      await writeJsonAtomic(UP_SHELL_MANIFEST, manifest);
      await upPurgeCaches();
      try { if (rt() && rt().applyKernelManifest) await rt().applyKernelManifest(manifest); } catch (e) {}
      up.phase = 'shell-done'; up.finishedAt = Date.now();
      await logGovernance('SHELL APPLY OK ' + remote.version + ' files=' + applied.length);
      upPush();
      return upSummary();
    } catch (e) {
      up.lastError = errMsg(e);
      up.phase = /已取消/.test(up.lastError) ? 'cancelled' : 'failed';
      /* 独立回滚：仅回滚本通道已应用文件，不触碰上游通道 */
      for (var r3 = 0; r3 < applied.length; r3++) {
        var rr = journal.files[applied[r3]];
        try {
          if (rr && rr.state === 'done') {
            var bd2 = UP_SHELL_BAK + '/' + remote.version + '/' + applied[r3];
            var ob = await fs().readFile({ path: normPath(bd2), directory: DIRECTORY }).catch(function () { return null; });
            if (ob && ob.data != null) await fsWrite(UP_SHELL_FILES + '/' + applied[r3], toBytes(ob.data));
            else await fsRemove(UP_SHELL_FILES + '/' + applied[r3]);
            journal.files[applied[r3]].state = 'rolled-back';
          }
        } catch (e2) {}
      }
      await writeJsonAtomic(UP_SHELL_JOURNAL, journal);
      upPush();
      return upSummary();
    } finally { up.running = false; up.channel = null; }
  }
  function upPause(on) {
    up.paused = !!on;
    up.phase = on ? 'paused' : (up.running ? 'downloading' : up.phase);
    upPush(); return upSummary();
  }
  function upCancel() {
    up.cancelReq = true; up.paused = false;
    return upSummary();
  }
  function upSetSource(json) {
    try {
      var o = typeof json === 'string' ? JSON.parse(json) : json;
      if (!o || !o.api) { P.localStorage.removeItem(LS_UP_SOURCE); }
      else P.localStorage.setItem(LS_UP_SOURCE, JSON.stringify({ api: String(o.api), dl: String(o.dl || ''), shell: String(o.shell || '') }));
      upPush(); return upSummary();
    } catch (e) { throw new Error('更新源格式错误：' + errMsg(e)); }
  }
  function upAutoSet(on) {
    P.localStorage.setItem(LS_UP_AUTO, on ? '1' : '0');
    upPush(); return upSummary();
  }
  function upIgnoreTag(tag) {
    if (tag) P.localStorage.setItem(LS_UP_IGNORE, String(tag));
    else P.localStorage.removeItem(LS_UP_IGNORE);
    upPush(); return upSummary();
  }

  /* ======================= M43 上游公开扩展源 + 分层定向合成 =======================
   * 定位与边界：只做「公开仓库索引 + 跳转/按需拉取」——不把第三方扩展打包进一体包、
   * 不镜像托管、不修改其源码、不替原作者分发；素材版权归原作者所有，保留原仓库
   * README 的侵权联系与免责说明。全部条目标注「上游公开扩展 · 兼容性未由本壳验证」。
   * 分层模型：L0 上游内核本体 / L1 已导入资源池 / L2 定向覆盖层，L2 > L1 > L0；
   * L2 只覆盖白名单内的 UI 与效果路径，不整包替换 L1、不要求重导 30G。 */
  var M43_CATALOG_VERSION = 'M43.1';
  var PUBLIC_CATALOG = [
    { id: '10thjl', name: '将灵重置版（一将成名 · 将灵系统）', author: 'ankhspirit',
      repo: 'https://github.com/ankhspirit/10thjl',
      license: '以原仓库 LICENSE 为准', version: '以原仓库当前分支/Release 为准', sizeNote: '以原仓库为准',
      zipHints: ['https://github.com/ankhspirit/10thjl/archive/refs/heads/main.zip',
                  'https://github.com/ankhspirit/10thjl/archive/refs/heads/master.zip'],
      note: '参照《三国杀：一将成名》（旧名三国杀十周年）将灵系统，含唤灵台、将灵商店、转生、秘境；以无名杀源码为基准开发，其他客户端可能不兼容。',
      compat: '上游公开扩展 · 兼容性未由本壳验证' },
    { id: 'decadeui-guaxiang', name: '原十周年UI（完整 UI 美术）', author: 'guaxiang',
      repo: 'https://github.com/guaxiang/decadeUI',
      license: 'GPL-3.0', version: '以原仓库为准', sizeNote: '以原仓库为准',
      zipHints: ['https://github.com/guaxiang/decadeUI/archive/refs/heads/master.zip',
                  'https://github.com/guaxiang/decadeUI/archive/refs/heads/main.zip'],
      note: 'Spine 动态皮肤、露头头像、卡牌皮肤注册、前缀角标；双端适用。与无名杀版本不匹配时的下游游玩方法见原仓库 README 兜底文档。',
      compat: '上游公开扩展 · 兼容性未由本壳验证' },
    { id: 'decadeui-zziyoo', name: '原十周年UI（zziyoo 发行版）', author: 'zziyoo',
      repo: 'https://github.com/zziyoo/decadeUI',
      license: '以原仓库 LICENSE 为准', version: 'v1.5.2', sizeNote: '约 103MB',
      zipHints: ['https://github.com/zziyoo/decadeUI/archive/refs/heads/master.zip',
                  'https://github.com/zziyoo/decadeUI/archive/refs/heads/main.zip'],
      note: '同系公开仓库发行版；含 Spine 动态皮肤等 UI 素材。',
      compat: '上游公开扩展 · 兼容性未由本壳验证' }
  ];
  var PUBLIC_COMPLIANCE = '本分类内容均为社区公开第三方扩展，仅登记来源与索引，由玩家自行获取，署名原作者，' +
    '不内置、不镜像、不代表本壳立场，素材版权归原作者所有；三国杀官方（游卡）：不连其服务器与商业服务，无真实支付/充值；' +
    '无名杀上游官方：libnoname/noname（GPL-3.0），为本体来源与更新通道。';
  var PUBLIC_STATE = { busy: false, pulls: {}, lastError: '' };
  var LS_PUBLIC_PULLS = 'geweisha.publicPulls';

  function publicLoadPulls() {
    try { var c = P.localStorage.getItem(LS_PUBLIC_PULLS); if (c) PUBLIC_STATE.pulls = JSON.parse(c) || {}; } catch (e) {}
  }
  function publicSavePulls() {
    try { P.localStorage.setItem(LS_PUBLIC_PULLS, JSON.stringify(PUBLIC_STATE.pulls)); } catch (e) {}
  }
  function publicCatalog() {
    publicLoadPulls();
    var items = PUBLIC_CATALOG.map(function (e) {
      var pulled = PUBLIC_STATE.pulls[e.id] || null;
      return { id: e.id, name: e.name, author: e.author, repo: e.repo, license: e.license,
        version: e.version, sizeNote: e.sizeNote, note: e.note, compat: e.compat,
        pulled: pulled ? { extName: pulled.extName, bytes: pulled.bytes, pulledAt: pulled.pulledAt, version: pulled.version } : null };
    });
    return JSON.stringify({ version: M43_CATALOG_VERSION, compliance: PUBLIC_COMPLIANCE,
      scope: '只做公开仓库索引 + 按需拉取，不打包进一体包、不镜像托管、不修改源码、不替原作者分发',
      items: items });
  }
  async function publicPreview(id) {
    var e = PUBLIC_CATALOG.filter(function (x) { return x.id === id; })[0];
    if (!e) throw new Error('未登记的公开扩展源：' + id);
    var exactSize = null;
    for (var i = 0; i < e.zipHints.length && exactSize == null; i++) {
      try {
        var r = await fetch(e.zipHints[i], { method: 'HEAD', cache: 'no-store' });
        if (r && r.ok) {
          var cl = Number(r.headers.get('content-length'));
          if (isFinite(cl) && cl > 0) exactSize = cl;
        }
      } catch (err) {}
    }
    return JSON.stringify({ id: e.id, name: e.name, author: e.author, repo: e.repo,
      license: e.license, version: e.version,
      sizeBytes: exactSize, sizeNote: exactSize != null ? upBytesHuman(exactSize) : e.sizeNote,
      note: e.note, compat: e.compat, compliance: PUBLIC_COMPLIANCE });
  }
  function publicFindRoot(entries) {
    /* 定位扩展根：含 extension.js 的最深公共目录；无则取仓库根 */
    var root = null;
    for (var i = 0; i < entries.length; i++) {
      var nm = String(entries[i].name || '');
      if (entries[i].isDir) continue;
      if (/(^|\/)extension\.js$/.test(nm)) {
        var d = nm.slice(0, nm.lastIndexOf('/'));
        if (root == null || d.length < root.length) root = d;
      }
    }
    return root == null ? '' : root;
  }
  async function publicPull(id) {
    var e = PUBLIC_CATALOG.filter(function (x) { return x.id === id; })[0];
    if (!e) throw new Error('未登记的公开扩展源：' + id);
    if (PUBLIC_STATE.busy) throw new Error('正在拉取公开扩展，请稍候');
    PUBLIC_STATE.busy = true; PUBLIC_STATE.lastError = '';
    emit('publicStatus', { phase: 'pulling', id: id, name: e.name });
    try {
      var bytes = null, usedUrl = '';
      for (var i = 0; i < e.zipHints.length && bytes == null; i++) {
        try {
          var b = await httpBytes(e.zipHints[i], null, null);
          if (b && b.length > 8) { bytes = b; usedUrl = e.zipHints[i]; }
        } catch (err) { /* 尝试下一分支 */ }
      }
      if (!bytes) throw new Error('无法从原仓库获取归档（main/master 分支均失败），请稍后重试或前往仓库手动下载：' + e.repo);
      var zip = await parseZip(memSource(bytes));
      var root = publicFindRoot(zip.entries);
      var extName = root ? root.split('/').filter(function (s) { return s; }).pop() : e.id;
      if (!extName || extName.charAt(0) === '.') extName = e.id;
      /* 与既有扩展去重：同名时追加目录 id 后缀，不覆盖已有用户扩展 */
      var idx0 = await readFullIndex();
      if (idx0.extensions && idx0.extensions[extName] && idx0.extensions[extName].catalogId !== e.id) {
        extName = extName + '-' + e.id;
      }
      var poolDir = poolPath(extName);
      var rels = [], written = 0, totalBytes = 0;
      var existing = {};
      var prevList = await collectRelFiles(poolDir);
      for (var pv = 0; pv < prevList.length; pv++) existing[prevList[pv]] = 1;
      for (var k = 0; k < zip.entries.length; k++) {
        var en = zip.entries[k];
        if (en.isDir) continue;
        var nm = String(en.name || '');
        if (/(^|\/)\./.test(nm) || /\/$/.test(nm)) continue;
        var rel = root ? nm.slice(root.length + 1) : nm;
        if (!rel || /^(extension\/)?$/i.test(rel) || nm.indexOf(root) !== 0) continue;
        rel = normPath(rel);
        if (!rel) continue;
        var data = await zip.read(en);
        if (data.length !== en.usize) throw new Error('解压长度不符：' + nm);
        var h = await sha256Hex(data);
        if (existing[rel]) {
          var oldBytes = await fs().readFile({ path: normPath(poolDir + '/' + rel), directory: DIRECTORY }).catch(function () { return null; });
          if (oldBytes && oldBytes.data != null) {
            var oh = await sha256Hex(toBytes(oldBytes.data));
            if (oh === h) continue; /* SHA 相同跳过（去重） */
          }
          var bdst = POOL_ROOT + '/.bak_' + extName + '/' + rel;
          await fsMkdir(bdst.slice(0, bdst.lastIndexOf('/')));
          await fsWrite(bdst, toBytes(oldBytes && oldBytes.data != null ? oldBytes.data : ''));
        }
        var dst = poolDir + '/' + rel;
        await fsMkdir(dst.slice(0, dst.lastIndexOf('/')));
        var tmp = dst + '.tmp_m43';
        await fsWrite(tmp, data);
        await fsRename(tmp, dst);
        rels.push(rel); written++; totalBytes += data.length;
      }
      if (!rels.length) throw new Error('归档中未解析出可落盘的扩展内容');
      /* 登记 .index.json：layer=L2 + origin 来源信息；默认不激活（不改 extWhitelist / enabledList） */
      var idx = await readFullIndex();
      idx.extensions[extName] = { name: extName, files: rels.length, bytes: totalBytes, origBytes: totalBytes,
        entries: {}, layer: 'L2', catalogId: e.id, source: 'public-catalog',
        origin: { repo: e.repo, author: e.author, license: e.license, version: e.version, url: usedUrl },
        pulledAt: Date.now() };
      await writeFullIndex(idx);
      PUBLIC_STATE.pulls[e.id] = { extName: extName, bytes: totalBytes, pulledAt: Date.now(), version: e.version };
      publicSavePulls();
      emit('publicStatus', { phase: 'pulled', id: id, extName: extName, bytes: totalBytes, files: rels.length,
        activated: false, note: '已按「默认不激活」落盘；请在扩展启用清单中手动启用，启用前由 activation.json 白名单控制' });
      await refreshState();
      emit('state', cache);
      return JSON.stringify({ ok: true, id: id, extName: extName, bytes: totalBytes, files: rels.length, activated: false });
    } catch (err) {
      PUBLIC_STATE.lastError = errMsg(err);
      emit('publicStatus', { phase: 'failed', id: id, error: PUBLIC_STATE.lastError });
      throw err;
    } finally { PUBLIC_STATE.busy = false; }
  }

  /* ---------- M43 分层定向合成：L2 覆盖 L1（白名单内 UI/效果），只补缺不整包 ---------- */
  var OVERLAY_ALLOW = ['theme/', 'layout/', 'ui/', 'image/ui/', 'image/card/', 'image/interface/',
    'image/effect/', 'image/skill/', 'css/', 'font/'];
  var OVERLAY_EXCLUDE = ['image/character/', 'character/', 'audio/', 'mode/', 'save/', 'backup/', 'document/', 'extension/'];
  var OVERLAY_ALLOW_EXTRA_FILES = ['extension.js', 'info.json'];
  var OVERLAY_DIR = POOL_ROOT + '/.bak_overlay';
  var OVERLAY_LOG = POOL_ROOT + '/.overlay_log.json';
  var LS_OVERLAY_ALLOW = 'geweisha.overlayAllow';
  var LS_OVERLAY_EXCLUDE = 'geweisha.overlayExclude';
  var ov = { busy: false, phase: 'idle', lastError: '', lastTask: null, lastPlan: null };

  function overlayTables() {
    function ls(key, dflt) {
      try { var c = P.localStorage.getItem(key); if (c) { var a = JSON.parse(c); if (Array.isArray(a) && a.length) return a; } } catch (e) {}
      return dflt;
    }
    return { allow: ls(LS_OVERLAY_ALLOW, OVERLAY_ALLOW), exclude: ls(LS_OVERLAY_EXCLUDE, OVERLAY_EXCLUDE),
      extraFiles: OVERLAY_ALLOW_EXTRA_FILES.slice() };
  }
  function overlayRelAllowed(rel, tbl) {
    var n = normPath(rel);
    if (!n) return false;
    if (tbl.extraFiles.indexOf(n.split('/').pop()) >= 0 && n.indexOf('/') < 0) return true;
    for (var i = 0; i < tbl.exclude.length; i++) {
      var ex = tbl.exclude[i];
      if (ex.slice(-1) === '/' ? n.indexOf(ex) === 0 : n === ex) {
        /* extension/ 排除仅针对其他扩展目录，L2 本体目录由 extraFiles/本体规则放行 */
        return false;
      }
    }
    for (var j = 0; j < tbl.allow.length; j++) {
      var al = tbl.allow[j];
      if (al.slice(-1) === '/' ? n.indexOf(al) === 0 : n === al) return true;
    }
    return false;
  }
  async function overlayPlan(opts) {
    opts = typeof opts === 'string' ? JSON.parse(opts) : (opts || {});
    var l2 = String(opts.l2 || '');
    var targets = (opts.targets || []).map(String).filter(Boolean);
    var decisions = opts.decisions || {};
    if (!l2) throw new Error('未指定 L2 覆盖层扩展名');
    if (!targets.length) throw new Error('未指定目标 L1 扩展（如夜雨 30G 的 UI 扩展）');
    var idx = await readFullIndex();
    if (!idx.extensions || !idx.extensions[l2]) throw new Error('L2 扩展未导入：' + l2);
    var l2Dir = poolPath(l2);
    var rels = await collectRelFiles(l2Dir);
    var tbl = overlayTables();
    var plan = { overlay: [], add: [], conflicts: [], skip: [], excluded: [], keep: [], bytes: { overlay: 0, add: 0, keep: 0 }, scanned: rels.length };
    var l1Files = {};
    for (var t = 0; t < targets.length; t++) {
      var fl = await collectRelFiles(poolPath(targets[t]));
      for (var f = 0; f < fl.length; f++) l1Files[targets[t] + '/' + fl[f]] = 1;
    }
    for (var i = 0; i < rels.length; i++) {
      var rel = rels[i];
      var allowed = overlayRelAllowed(rel, tbl);
      if (!allowed) { plan.excluded.push({ rel: rel }); plan.keep.push({ rel: rel }); continue; }
      var data = await fs().readFile({ path: normPath(l2Dir + '/' + rel), directory: DIRECTORY });
      var l2Bytes = toBytes(data.data);
      var l2Sha = await sha256Hex(l2Bytes);
      for (var ti = 0; ti < targets.length; ti++) {
        var tg = targets[ti];
        var dstRel = tg + '/' + rel;
        var dstPath = poolPath(tg) + '/' + rel;
        if (l1Files[dstRel]) {
          var cur = await fs().readFile({ path: normPath(dstPath), directory: DIRECTORY });
          var curBytes = toBytes(cur.data);
          var curSha = await sha256Hex(curBytes);
          if (curSha === l2Sha) { plan.skip.push({ rel: rel, target: tg, sha256: curSha }); continue; }
          var action = decisions[rel] === 'new' ? 'new' : 'keep';
          if (action === 'new') {
            plan.overlay.push({ rel: rel, target: tg, size: l2Bytes.length, newSha256: l2Sha, oldSha256: curSha, from: l2 });
            plan.bytes.overlay += l2Bytes.length;
          } else {
            plan.conflicts.push({ rel: rel, target: tg, size: l2Bytes.length, oldSha256: curSha, newSha256: l2Sha, default: '保留原有' });
            plan.bytes.keep += curBytes.length;
          }
        } else {
          plan.add.push({ rel: rel, target: tg, size: l2Bytes.length, sha256: l2Sha, from: l2 });
          plan.bytes.add += l2Bytes.length;
        }
      }
    }
    return JSON.stringify({ l2: l2, targets: targets, tables: tbl,
      summary: { 覆盖: plan.overlay.length + ' 项 / ' + upBytesHuman(plan.bytes.overlay),
        补充: plan.add.length + ' 项 / ' + upBytesHuman(plan.bytes.add),
        保留不动: plan.keep.length + ' 项', 冲突待选: plan.conflicts.length + ' 项' },
      plan: plan });
  }
  async function overlayApply(opts) {
    opts = typeof opts === 'string' ? JSON.parse(opts) : (opts || {});
    if (ov.busy) throw new Error('正在执行定向覆盖，请稍候');
    var l2 = String(opts.l2 || '');
    var targets = (opts.targets || []).map(String).filter(Boolean);
    var decisions = opts.decisions || {};
    if (!l2 || !targets.length) throw new Error('定向覆盖参数不完整（l2 / targets）');
    ov.busy = true; ov.phase = 'planning'; ov.lastError = '';
    emit('overlayStatus', { phase: 'planning', l2: l2 });
    var taskId = 'M43-' + Date.now();
    var bakDir = OVERLAY_DIR + '/' + taskId;
    var logEntries = [];
    try {
      var planJson = await overlayPlan({ l2: l2, targets: targets, decisions: decisions });
      var planWrap = JSON.parse(planJson);
      var plan = planWrap.plan;
      ov.lastPlan = planWrap; ov.phase = 'applying';
      var l2Dir = poolPath(l2);
      var todo = plan.overlay.concat(plan.add);
      emit('overlayStatus', { phase: 'applying', l2: l2, total: todo.length });
      for (var i = 0; i < todo.length; i++) {
        var it = todo[i];
        var isAdd = !it.oldSha256;
        var dstPath = poolPath(it.target) + '/' + it.rel;
        var srcPath = l2Dir + '/' + it.rel;
        if (!isAdd) {
          /* 覆盖前把将被替换的 L1 文件备份到 .bak_overlay/<任务ID>/ */
          var cur = await fs().readFile({ path: normPath(dstPath), directory: DIRECTORY });
          var bd = bakDir + '/' + it.target + '/' + it.rel;
          await fsMkdir(bd.slice(0, bd.lastIndexOf('/')));
          await fsWrite(bd, toBytes(cur.data));
          logEntries.push({ rel: it.rel, target: it.target, action: 'overwrite', from: l2,
            oldSha256: it.oldSha256, newSha256: it.newSha256, bak: bd });
        } else {
          logEntries.push({ rel: it.rel, target: it.target, action: 'added', from: l2, sha256: it.sha256 });
        }
        var data = await fs().readFile({ path: normPath(srcPath), directory: DIRECTORY });
        var bytes = toBytes(data.data);
        var h = await sha256Hex(bytes);
        if (h !== (it.newSha256 || it.sha256)) throw new Error('L2 源文件校验不一致：' + it.rel);
        await fsMkdir(normPath(dstPath).slice(0, normPath(dstPath).lastIndexOf('/')) || POOL_ROOT);
        var tmp = dstPath + '.tmp_m43';
        await fsWrite(tmp, bytes);
        await fsRename(tmp, dstPath);
        var verify = await fs().readFile({ path: normPath(dstPath), directory: DIRECTORY });
        var vh = await sha256Hex(toBytes(verify.data));
        if (vh !== h) throw new Error('落盘校验失败：' + it.rel);
      }
      var log = { version: 1, taskId: taskId, l2: l2, targets: targets, appliedAt: Date.now(),
        entries: logEntries, conflictsKept: plan.conflicts, excluded: plan.excluded };
      await writeJsonAtomic(OVERLAY_LOG, log);
      await writeJsonAtomic(bakDir + '/log.json', log);
      /* 同一事务更新 .index.json：目标扩展 layer=L1+L2-overlay，并清理 SW 缓存防旧 UI 盖脸 */
      var idx = await readFullIndex();
      for (var ti = 0; ti < targets.length; ti++) {
        var en = idx.extensions[targets[ti]];
        if (en) { en.layer = 'L1+L2-overlay'; en.overlayTaskId = taskId; en.overlayFrom = l2; en.updatedAt = Date.now(); }
      }
      await writeFullIndex(idx);
      await upPurgeCaches();
      ov.phase = 'done'; ov.lastTask = taskId;
      emit('overlayStatus', { phase: 'done', taskId: taskId, overlay: plan.overlay.length, add: plan.add.length,
        conflicts: plan.conflicts.length, note: '定向覆盖完成；可在设置页一键撤销恢复夜雨原 UI' });
      return JSON.stringify({ ok: true, taskId: taskId, overlay: plan.overlay.length, add: plan.add.length,
        conflicts: plan.conflicts.length, skipped: plan.skip.length, excluded: plan.excluded.length });
    } catch (e) {
      /* 任一步失败即整批回滚恢复 L1 原状 */
      ov.lastError = errMsg(e); ov.phase = 'failed';
      emit('overlayStatus', { phase: 'failed', error: ov.lastError });
      try {
        for (var r = 0; r < logEntries.length; r++) {
          var re = logEntries[r];
          var dstPath2 = poolPath(re.target) + '/' + re.rel;
          if (re.action === 'overwrite') {
            var ob = await fs().readFile({ path: normPath(re.bak), directory: DIRECTORY }).catch(function () { return null; });
            if (ob && ob.data != null) {
              var t2 = dstPath2 + '.tmp_m43';
              await fsWrite(t2, toBytes(ob.data));
              await fsRename(t2, dstPath2);
            }
          } else if (re.action === 'added') {
            await fsRemove(dstPath2);
          }
        }
        try { await fsRemove(OVERLAY_DIR + '/' + taskId); } catch (e2) {}
      } catch (e3) {}
      throw e;
    } finally { ov.busy = false; }
  }
  async function overlayUndo(taskId) {
    taskId = String(taskId || ov.lastTask || '');
    if (!taskId) throw new Error('无可撤销的定向覆盖任务');
    var log = await readJsonFile(OVERLAY_DIR + '/' + taskId + '/log.json');
    if (!log || !Array.isArray(log.entries)) throw new Error('未找到任务日志：' + taskId);
    if (ov.busy) throw new Error('正在执行其他覆盖任务，请稍候');
    ov.busy = true; ov.phase = 'undo';
    emit('overlayStatus', { phase: 'undo', taskId: taskId });
    try {
      for (var i = 0; i < log.entries.length; i++) {
        var en = log.entries[i];
        var dstPath = poolPath(en.target) + '/' + en.rel;
        if (en.action === 'overwrite') {
          var ob = await fs().readFile({ path: normPath(en.bak), directory: DIRECTORY });
          var t = dstPath + '.tmp_m43';
          await fsWrite(t, toBytes(ob.data));
          await fsRename(t, dstPath);
          en.action = 'undone';
        } else if (en.action === 'added') {
          await fsRemove(dstPath);
          en.action = 'undone';
        }
      }
      log.undoneAt = Date.now();
      await writeJsonAtomic(OVERLAY_DIR + '/' + taskId + '/log.json', log);
      var idx = await readFullIndex();
      for (var t2 = 0; t2 < (log.targets || []).length; t2++) {
        var en2 = idx.extensions[log.targets[t2]];
        if (en2 && en2.overlayTaskId === taskId) { en2.layer = 'L1'; delete en2.overlayTaskId; delete en2.overlayFrom; en2.updatedAt = Date.now(); }
      }
      await writeFullIndex(idx);
      await upPurgeCaches();
      if (ov.lastTask === taskId) ov.lastTask = null;
      ov.phase = 'idle';
      emit('overlayStatus', { phase: 'undone', taskId: taskId, restored: log.entries.length });
      return JSON.stringify({ ok: true, taskId: taskId, restored: log.entries.length });
    } finally { ov.busy = false; }
  }
  async function overlaySwitchUi(json) {
    /* 在夜雨移动版 UI 与一将成名 UI 等两套 UI 之间切换：只换激活清单与挂载，
       不搬文件、不重复导入、不重导 30G（被物理覆盖的部分由 .bak_overlay 撤销链管理） */
    var o = typeof json === 'string' ? JSON.parse(json) : (json || {});
    var name = String(o.name || '');
    if (!name) throw new Error('未指定要前置激活的 UI 扩展名');
    var act = await readJsonFile(ACTIVATION_PATH);
    var idx = await readFullIndex();
    if (!idx.extensions || !idx.extensions[name]) throw new Error('扩展未导入：' + name);
    if (!act) act = await readActivation();
    var w = (act && act.extWhitelist) || [];
    var wi = w.indexOf(name);
    if (wi >= 0) w.splice(wi, 1);
    w.unshift(name);
    act.extWhitelist = w;
    act.updatedAt = Date.now();
    await writeJsonAtomic(ACTIVATION_PATH, act);
    try { if (rt() && rt().applyActivation) rt().applyActivation(act, idx); } catch (e) {}
    await upPurgeCaches();
    emit('overlayStatus', { phase: 'switched', ui: name, whitelist: w });
    return JSON.stringify({ ok: true, ui: name, whitelist: w });
  }
  function overlayStatus() {
    var tbl = overlayTables();
    return JSON.stringify({ phase: ov.phase, busy: ov.busy, lastError: ov.lastError, lastTask: ov.lastTask,
      allow: tbl.allow, exclude: tbl.exclude, extraFiles: tbl.extraFiles,
      allowEditable: true, note: '白名单与排除表可在高级选项编辑；默认规则保守：只换 UI 与效果，不碰武将立绘/数据/音频/模式/存档' });
  }

  ndLoadCreds();
  var api = {
    extState: function () { return JSON.stringify(cache); },
    extPickZip: function () { chooseAndProbe('zip'); },
    extPickDir: function () { chooseAndProbe('dir'); },
    extProbeSavedDir: function () { emit('state', cache); },
    extPickFiles: function () { chooseAndProbe('zip'); },
    extPickPreset: function () { chooseAndProbe('preset'); },
    extInstall: function (csv) { doInstall(csv); },
    extCancel: function () { ctx.cancel = true; ndCancel(); },
    extSetEnabled: function (name, on) {
      try {
        var arr = enabledList();
        var i = arr.indexOf(String(name));
        if (on) { if (i < 0) arr.push(String(name)); }
        else if (i >= 0) arr.splice(i, 1);
        saveExtensions(arr);
        var en = engine();
        try { if (en.game && typeof en.game.saveConfig === 'function') en.game.saveConfig('extension_' + name + '_enable', !!on); } catch (e) {}
        /* 激活清单白名单同步：当前档位下启用的扩展必须可见 */
        if (perf.activation) {
          var w = (perf.activation.extWhitelist || []).slice();
          var wi = w.indexOf(String(name));
          if (on && wi < 0) w.push(String(name));
          if (!on && wi >= 0) w.splice(wi, 1);
          perf.activation.extWhitelist = w;
          writeJsonAtomic(ACTIVATION_PATH, perf.activation).then(function () {
            try { if (rt() && rt().applyActivation) rt().applyActivation(perf.activation); } catch (e) {}
          }).catch(function () {});
        }
        refreshState().then(function () { emit('state', cache); });
      } catch (e) { fail(e); }
    },
    extMove: function () {},
    extUninstall: async function (name) {
      try {
        var en = engine();
        if (en.game && typeof en.game.removeExtension === 'function') {
          await en.game.removeExtension(String(name), false);
        } else {
          await fsRemove('extension/' + name);
          var arr = enabledList().filter(function (n) { return n !== name; });
          saveExtensions(arr);
        }
        await fsRemove(poolPath(String(name)));
        await fsRemove(POOL_ROOT + '/.bak_' + name);
        var idx = await readFullIndex();
        if (idx.extensions && idx.extensions[name]) { delete idx.extensions[name]; await writeFullIndex(idx); }
        if (perf.activation && perf.activation.extWhitelist) {
          perf.activation.extWhitelist = perf.activation.extWhitelist.filter(function (x) { return x !== String(name); });
          await writeJsonAtomic(ACTIVATION_PATH, perf.activation);
        }
        await refreshState();
        emit('state', cache);
      } catch (e) { fail(e); }
    },
    extRollback: function (name) { extRollbackName(name); },
    extBatchAdd: function (kind) { batchAdd(kind); },
    extBatchPreset: function () { batchPreset(); },
    extBatchSummary: function () { return JSON.stringify(batchSummary()); },
    extBatchToggle: function (id, key, on) { batchToggle(id, key, !!on); },
    extBatchToggleSource: function (id, on) { batchToggleSource(id, !!on); },
    extBatchRemove: function (id) { batchRemove(id); },
    extBatchMove: function (id, delta) { batchMove(id, Number(delta) || 0); },
    extBatchReorder: function (id, targetId) { batchReorder(id, targetId); },
    extBatchStart: function (idsJson) {
      var ids = null;
      try { var a = idsJson ? JSON.parse(idsJson) : null; if (Array.isArray(a) && a.length) ids = a; } catch (e) {}
      batchStart(ids);
    },
    extBatchRetryFailed: function () {
      var ids = batch.results.filter(function (r) { return r.status === 'failed'; }).map(function (r) { return r.id; });
      if (!ids.length) { fail('没有失败项可重试'); return; }
      batchStart(ids);
    },
    extBatchCancel: function () { batch.cancel = true; ndCancel(); },
    extBatchPresetMode: function (mode) { batch.presetMode = mode === 'overwrite' ? 'overwrite' : 'merge'; emit('batchChange', batchSummary()); },
    extBatchFreeSpace: function () { return fsFreeSpace().then(function (v) { return v == null ? '' : String(v); }); },
    extPerfStatus: function () { return perfStatus(); },
    extTierGet: function () { return perf.tier; },
    extTierSet: function (tier) { applyTier(tier).catch(function (e) { fail(e); }); },
    extGovernanceStatus: function () {
      perf.governance.enabled = governanceEnabled();
      return JSON.stringify(perf.governance);
    },
    extGovernanceToggle: function (on) { return JSON.stringify({ enabled: governanceToggle(on) }); },
    extGovernanceRun: function () { governanceRun().catch(function (e) { fail(e); }); },
    extGovernanceRollback: function () { governanceRollback().catch(function (e) { fail(e); }); },
    extCacheClear: function () { cacheClearAndReindex().catch(function (e) { fail(e); }); },
    extMigrateLegacy: function () { migrateRun(false).catch(function (e) { fail(e); }); return '1'; },
    extMigrateStatus: function () { return JSON.stringify(migrateSummary()); },
    extMigrateRescan: function () { migrateAuto().catch(function () {}); return '1'; },
    extMigrateConflicts: function () { return readConflicts().then(function (c) { return JSON.stringify(c); }).catch(function () { return JSON.stringify({ version: 1, conflicts: [], pending: 0 }); }); },
    extMigrateConflictResolve: function (spec) { migrateConflictResolve(spec).catch(function (e) { fail(e); }); return '1'; },
    extPerfConfigSet: function (json) { applyPerfConfig(json).catch(function (e) { fail(e); }); return '1'; },
    extSwReprobe: function () { if (rt() && rt().probeSW) rt().probeSW(); return '1'; },
    /* ---------- M43 上游公开扩展源 + 分层定向合成 ---------- */
    extPublicCatalog: function () { return publicCatalog(); },
    extPublicPreview: function (id) { return publicPreview(String(id || '')); },
    extPublicPull: function (id) { publicPull(String(id || '')).catch(function (e) { fail(e); }); return '1'; },
    extOverlayPlan: function (json) { return overlayPlan(json); },
    extOverlayApply: function (json) { overlayApply(json).catch(function (e) { fail(e); }); return '1'; },
    extOverlayUndo: function (taskId) { overlayUndo(taskId).catch(function (e) { fail(e); }); return '1'; },
    extOverlaySwitchUi: function (json) { return overlaySwitchUi(json); },
    extOverlayStatus: function () { return overlayStatus(); },
    /* ---------- M42 双通道更新中心 ---------- */
    extUpStatus: function () { return JSON.stringify(upSummary()); },
    extUpCheck: function (mode) { upCheck(mode === 'force').catch(function (e) { up.lastError = errMsg(e); up.phase = 'check-failed'; upPush(); }); return '1'; },
    extUpApply: function (json) {
      var o = {}; try { o = typeof json === 'string' ? JSON.parse(json) : (json || {}); } catch (e) {}
      upApply(o).catch(function (e) { up.lastError = errMsg(e); up.phase = 'failed'; upPush(); });
      return '1';
    },
    extUpPause: function (on) { return JSON.stringify(upPause(on === '1' || on === true)); },
    extUpCancel: function () { return JSON.stringify(upCancel()); },
    extUpRestore: function () { upRestore().catch(function (e) { up.lastError = errMsg(e); upPush(); }); return '1'; },
    extUpSetSource: function (json) { return JSON.stringify(upSetSource(json)); },
    extUpAutoSet: function (on) { return JSON.stringify(upAutoSet(on === '1' || on === true)); },
    extUpIgnore: function (tag) { return JSON.stringify(upIgnoreTag(tag)); },
    extReload: function () { reloadEngine(); },
    extOpenPanel: function () {},
    extReturn: function () {},
    extLaunchNoname: function () { reloadEngine(); },
    extRoster: function () { return extRoster(); },
    extInstalledNames: function () {
      return readFullIndex().then(function (idx) { return JSON.stringify(Object.keys(idx.extensions || {}).sort()); })
        .catch(function () { return '[]'; });
    },
    extOnlineInfo: function () { return onlineInfo(); },
    extOnlineSetServer: function (url) { try { P.localStorage.setItem(LS_SERVER, String(url || '')); } catch (e) {} },
    extOnlineDiff: function (json) { return extOnlineDiff(json); },
    marketManifestUrl: function () { return MANIFEST_URL; },
    marketFetch: function () { marketFetch(); },
    marketDownload: function (url) { marketDownload(url); },
    marketCopy: function (text) { return marketCopy(text); },
    m30Status: function () { return ndStatus(); },
    m30SetCredentials: function (ak, sk) {
      ND.creds = { ak: String(ak || '').trim(), sk: String(sk || '').trim() };
      ndSaveCreds();
      emit('m30Status', JSON.parse(ndStatus()));
    },
    m30Connect: function () { ndConnect(); },
    m30CancelAuth: function () { ndCancel(); emit('m30Status', JSON.parse(ndStatus())); },
    m30Browse: function (dir, keyword, start) { ndBrowse(dir, keyword, start); },
    m30Download: function (itemsJson, clean) { ndDownload(itemsJson, clean); },
    m30Disconnect: function () { ndDisconnect(); },
    m30CleanCache: function () { ND.tmpBytes = 0; },
    m32AccountStatus: function () { return JSON.stringify(ACCT.info || { loggedIn: false }); },
    m32SignIn: function (u, p) { m32SignIn(u, p); },
    m32SignOut: function () { ACCT.session = null; ACCT.info = { loggedIn: false }; emit('m32Account', ACCT.info); },
    m32SaveSync: function () { m32SaveSync(); },
    m32ChatFetch: function (rk) { m32ChatFetch(rk); },
    m32ChatSend: function (rk, t) { m32ChatSend(rk, t); }
  };
  window.GeweishaBridge = api;

  /* 首次进入：异步读目录 → 推送状态 → 首屏从「无原生桥」切换为真实状态 */
  setTimeout(function () {
    refreshState().catch(function (e) { try { emit('error', null, '读取已安装扩展失败：' + errMsg(e)); } catch (x) {} });
    publicLoadPulls();
    setTimeout(function () { migrateAuto().catch(function () {}); }, 800);
    /* M42：启动后异步非阻塞检查上游官方更新（默认每日最多提示一次，失败静默） */
    setTimeout(function () { upParseLocalVersion().then(function (v) { up.local = v; upPush(); }).catch(function () {}); }, 1400);
    setTimeout(function () { upDailyCheck().catch(function () {}); }, 2600);
  }, 60);
})();
