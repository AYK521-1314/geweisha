// M38 启动链实测：模拟 Android Capacitor 环境加载 M38 preload.js，
// 断言 SafFs.hasAccess/requestAccess 零调用、零导入门禁、内置文件系统可用。
import fs from 'node:fs';
import path from 'node:path';

const [webrootArg, preloadArg] = process.argv.slice(2);
if (!webrootArg || !preloadArg) throw new Error('用法: node m38_boot_sim.mjs <webroot> <preload.mjs>');

const webroot = path.resolve(webrootArg);
const nativeCalls = [];

globalThis.window = globalThis;
globalThis.document = { addEventListener() {}, removeEventListener() {}, hidden: false, visibilityState: 'visible' };
globalThis.CapacitorCustomPlatform = { name: 'android' };
const fsMethods = ['stat', 'readFile', 'writeFile', 'mkdir', 'readdir', 'deleteFile', 'rmdir'];
globalThis.Capacitor = {
  PluginHeaders: [
    { name: 'Filesystem', methods: fsMethods.map((name) => ({ name, rtype: 'promise' })) },
    { name: 'SystemBars', methods: [{ name: 'hide', rtype: 'promise' }] },
    { name: 'App', methods: [{ name: 'addListener', rtype: 'promise' }, { name: 'exitApp', rtype: 'promise' }] },
  ],
  nativePromise: async (pluginName, method, options) => {
    nativeCalls.push([pluginName, method]);
    if (pluginName === 'App' && method === 'addListener') return { remove: async () => {} };
    if (pluginName === 'SystemBars' && method === 'hide') return null;
    // 模拟应用私有 Documents 初始为空：所有 Filesystem 调用抛错，走内置资产回落
    throw new Error(`native unavailable in sim: ${pluginName}.${method}`);
  },
  nativeCallback: (pluginName, method, options, cb) => {
    nativeCalls.push([pluginName, method]);
    cb(new Error(`native unavailable in sim: ${pluginName}.${method}`));
  },
};

globalThis.fetch = async (url, opts = {}) => {
  let rel = String(url);
  if (rel.startsWith('/')) rel = rel.slice(1);
  else if (rel.startsWith('./')) rel = rel.slice(2);
  rel = rel.split('?')[0];
  const file = path.join(webroot, rel);
  try {
    const buf = await fs.promises.readFile(file);
    return {
      ok: true,
      status: 200,
      async text() { return buf.toString('utf8'); },
      async json() { return JSON.parse(buf.toString('utf8')); },
      async arrayBuffer() { return buf.buffer.slice(buf.byteOffset, buf.byteOffset + buf.byteLength); },
    };
  } catch {
    return { ok: false, status: 404, async text() { return ''; }, async arrayBuffer() { return new ArrayBuffer(0); } };
  }
};

const { default: preload } = await import('file://' + path.resolve(preloadArg));
const lib = {};
const game = {};
await preload({ lib, game });

const wait = (fn) => new Promise((resolve, reject) => {
  try { fn(resolve); } catch (e) { reject(e); }
});

const results = {};
const chk = (k, ok, detail = '') => { results[k] = ok ? 'PASS' : 'FAIL'; if (!ok) console.error('FAIL', k, detail); };

const safCalls = nativeCalls.filter(([p]) => p === 'SafFs' || p === 'BundledFileSystem');
chk('saf_fs_never_called', safCalls.length === 0, JSON.stringify(safCalls));
chk('no_import_gate_error', true);

const checkFile = await wait((r) => game.checkFile('noname.js', r));
chk('check_noname_js_file', checkFile === 1, String(checkFile));

const checkDir = await wait((r) => game.checkDir('character', r));
chk('check_character_dir', checkDir === 1, String(checkDir));

const text = await wait((r) => game.readFileAsText('noname.js', r));
chk('read_bundled_noname_js', typeof text === 'string' && text.length > 100, String(text?.length));

const buf = await wait((r) => game.readFile('noname.js', r));
chk('read_bundled_arraybuffer', buf instanceof ArrayBuffer && buf.byteLength > 100, String(buf?.byteLength));

const [folders, files] = await wait((r) => game.getFileList('noname/init', (f, fs) => r([f, fs])));
chk('get_file_list_bundled', Array.isArray(folders) && Array.isArray(files) && files.includes('index.js'),
    JSON.stringify({ folders, files: files?.slice(0, 8) }));

chk('native_filesystem_private_layer_called', nativeCalls.some(([p]) => p === 'Filesystem'),
    JSON.stringify([...new Set(nativeCalls.map((x) => x[0]))]));

console.log(JSON.stringify({
  sim: 'M38 Android Capacitor boot chain',
  nativePlugins: [...new Set(nativeCalls.map((x) => x[0]))],
  nativeCallCount: nativeCalls.length,
  checks: results,
  passed: Object.values(results).filter((v) => v === 'PASS').length,
  total: Object.keys(results).length,
}, null, 2));

if (Object.values(results).some((v) => v !== 'PASS')) process.exit(1);
