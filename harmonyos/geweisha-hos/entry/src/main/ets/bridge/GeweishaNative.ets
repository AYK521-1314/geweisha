/* ============================================================================
 * 戈帷杀 · 纯鸿蒙原生桥（ArkTS）
 * ----------------------------------------------------------------------------
 * 以 window.Capacitor.Plugins.Filesystem + CapacitorHttp 的最小完备面，
 * 无缝承载现有 geweisha_bridge.js / runtime.js / sw.js / settings.html，
 * JS 层零改动；DOCUMENTS 映射到应用沙箱 filesDir，无公共目录授权弹窗。
 * 仅使用 HarmonyOS 公开 API（@ohos.file.fs / @ohos.net.http / @ohos.util）。
 * ============================================================================ */
import fs from '@ohos.file.fs';
import http from '@ohos.net.http';
import util from '@ohos.util';
import { BusinessError } from '@kit.BasicServicesKit';

interface GwArgs {
  path?: string;
  from?: string;
  to?: string;
  data?: string;
  recursive?: boolean;
  directory?: string;
  encoding?: string;
  uri?: string;
  url?: string;
  method?: string;
  headers?: Record<string, string>;
  responseType?: string;
  connectTimeout?: number;
  readTimeout?: number;
}
interface GwOk { ok: boolean }
interface GwRpcOk { ok: boolean; data: Object }
interface GwRpcErr { ok: boolean; error: string }
interface GwData { data: string }
interface GwBootStatus { ready: boolean; root: string; platform: string; shell: string }
interface GwDirEntry { name: string; type: string; size: number }
interface GwReaddir { files: GwDirEntry[]; folders: string[] }
interface GwStat { type: string; size: number; mtime: number; uri: string }
interface GwUri { uri: string }
interface GwSpace { free: number; total: number }
interface GwDiskUsage { freeSize: number; totalSize: number }
interface GwHttpResult { status: number; headers: Record<string, string>; data: string; url: string }
interface GwImportResult { files: number; bytes: number; ready: boolean }
interface GwProgressState { files: number; bytes: number }
const EMPTY_ARGS: GwArgs = {};
const EMPTY_ACK: GwOk = { ok: false };

export class GeweishaNative {
  private root: string;
  private onAsyncResult: (cbId: string, json: string) => void;
  private onPickDir: () => void;

  constructor(root: string, onAsyncResult: (cbId: string, json: string) => void, onPickDir: () => void) {
    this.root = root;
    this.onAsyncResult = onAsyncResult;
    this.onPickDir = onPickDir;
  }

  /* ---------- 同步桥：Filesystem / 壳层状态 ---------- */
  invoke(method: string, jsonArgs: string): string {
    try {
      const args: GwArgs = jsonArgs ? (JSON.parse(jsonArgs) as GwArgs) : EMPTY_ARGS;
      const data: Object = this.dispatch(method, args);
      const res: GwRpcOk = { ok: true, data: data };
      return JSON.stringify(res);
    } catch (e) {
      const err = e as BusinessError;
      const res: GwRpcErr = { ok: false, error: err && err.message ? err.message : String(e) };
      return JSON.stringify(res);
    }
  }

  /* ---------- 异步桥：CapacitorHttp / 目录导入 ---------- */
  invokeAsync(method: string, jsonArgs: string, cbId: string): void {
    const done = (ok: boolean, data: Object, error: string): void => {
      try {
        const payload: Object = ok ? this.wrapOk(data) : this.wrapErr(error);
        this.onAsyncResult(cbId, JSON.stringify(payload));
      } catch (e) {}
    };
    try {
      const args: GwArgs = jsonArgs ? (JSON.parse(jsonArgs) as GwArgs) : EMPTY_ARGS;
      if (method === 'httpRequest') {
        this.doHttp(args).then((res: Object) => done(true, res, '')).catch((e: Error) => done(false, EMPTY_ACK, e.message));
        return;
      }
      if (method === 'importDir') {
        const uri: string = String(args.uri || '');
        this.importDirAsync(uri).then((res: Object) => done(true, res, '')).catch((e: Error) => done(false, EMPTY_ACK, e.message));
        return;
      }
      if (method === 'pickDir') {
        this.onPickDir();
        const ack: GwOk = { ok: true };
        done(true, ack, '');
        return;
      }
      done(false, EMPTY_ACK, 'unknown async method: ' + method);
    } catch (e) {
      const err = e as BusinessError;
      done(false, EMPTY_ACK, err && err.message ? err.message : String(e));
    }
  }

  private wrapOk(data: Object): GwRpcOk {
    const r: GwRpcOk = { ok: true, data: data };
    return r;
  }

  private wrapErr(error: string): GwRpcErr {
    const r: GwRpcErr = { ok: false, error: error };
    return r;
  }

  private safe(rel: string): string {
    const clean: string = String(rel == null ? '' : rel)
      .replace(/\\/g, '/')
      .split('/')
      .filter((s: string) => s.length > 0 && s !== '.' && s !== '..')
      .join('/');
    if (clean.length === 0) return this.root;
    return this.root + '/' + clean;
  }

  private exists(p: string): boolean {
    try {
      fs.accessSync(p);
      return true;
    } catch (e) {
      return false;
    }
  }

  private decode(b64: string): Uint8Array {
    const helper = new util.Base64Helper();
    return helper.decodeSync(String(b64 == null ? '' : b64));
  }

  private encode(buf: ArrayBuffer): string {
    const helper = new util.Base64Helper();
    return helper.encodeToStringSync(new Uint8Array(buf));
  }

  private dispatch(method: string, o: GwArgs): Object {
    switch (method) {
      case 'bootStatus': {
        const bodyRoot: string = this.root + '/noname';
        const r: GwBootStatus = {
          ready: this.exists(bodyRoot + '/noname.js') || this.exists(bodyRoot + '/index.html'),
          root: this.root,
          platform: 'harmonyos',
          shell: 'M44 ArkWeb'
        };
        return r;
      }
      case 'readFile': {
        const p: string = this.safe(String(o.path || ''));
        const fd = fs.openSync(p, fs.OpenMode.READ_ONLY);
        try {
          const st = fs.statSync(p);
          const size: number = Number(st.size);
          const buf: ArrayBuffer = new ArrayBuffer(size);
          let off: number = 0;
          while (off < size) {
            const n: number = fs.readSync(fd.fd, buf, { offset: off, length: size - off });
            if (n <= 0) break;
            off += n;
          }
          const slice: ArrayBuffer = off === size ? buf : buf.slice(0, off);
          const r: GwData = { data: this.encode(slice) };
          return r;
        } finally {
          fs.closeSync(fd);
        }
      }
      case 'writeFile':
      case 'appendFile': {
        const p: string = this.safe(String(o.path || ''));
        const parent: string = p.substring(0, p.lastIndexOf('/'));
        if (parent.length > 0 && !this.exists(parent)) {
          fs.mkdirSync(parent, true);
        }
        const bytes: Uint8Array = this.decode(String(o.data || ''));
        const flag = method === 'appendFile'
          ? (fs.OpenMode.WRITE_ONLY | fs.OpenMode.APPEND | fs.OpenMode.CREATE)
          : (fs.OpenMode.WRITE_ONLY | fs.OpenMode.TRUNC | fs.OpenMode.CREATE);
        const fd = fs.openSync(p, flag);
        try {
          let off: number = 0;
          while (off < bytes.length) {
            const seg: Uint8Array = bytes.subarray(off, Math.min(bytes.length, off + 1024 * 1024));
            const tmp: ArrayBuffer = new ArrayBuffer(seg.length);
            new Uint8Array(tmp).set(seg);
            const n: number = method === 'appendFile'
              ? fs.writeSync(fd.fd, tmp)
              : fs.writeSync(fd.fd, tmp, { offset: off });
            if (n <= 0) break;
            off += n;
          }
        } finally {
          fs.closeSync(fd);
        }
        const r: GwOk = { ok: true };
        return r;
      }
      case 'mkdir': {
        const p: string = this.safe(String(o.path || ''));
        if (!this.exists(p)) fs.mkdirSync(p, !!o.recursive);
        const r: GwOk = { ok: true };
        return r;
      }
      case 'readdir': {
        const p: string = this.safe(String(o.path || ''));
        const names: string[] = fs.listFileSync(p);
        const files: GwDirEntry[] = [];
        const folders: string[] = [];
        for (let i = 0; i < names.length; i++) {
          const name: string = names[i];
          const child: string = p + '/' + name;
          try {
            const st = fs.statSync(child);
            if (st.isDirectory()) {
              folders.push(name);
            } else {
              const ent: GwDirEntry = { name: name, type: 'file', size: Number(st.size) };
              files.push(ent);
            }
          } catch (e) {
            const ent: GwDirEntry = { name: name, type: 'file', size: 0 };
            files.push(ent);
          }
        }
        const r: GwReaddir = { files: files, folders: folders };
        return r;
      }
      case 'stat': {
        const p: string = this.safe(String(o.path || ''));
        const st = fs.statSync(p);
        const r: GwStat = {
          type: st.isDirectory() ? 'directory' : 'file',
          size: Number(st.size),
          mtime: Number(st.mtime),
          uri: 'file://' + p
        };
        return r;
      }
      case 'rename': {
        const from: string = this.safe(String(o.from || ''));
        const to: string = this.safe(String(o.to || ''));
        const parent: string = to.substring(0, to.lastIndexOf('/'));
        if (parent.length > 0 && !this.exists(parent)) fs.mkdirSync(parent, true);
        fs.renameSync(from, to);
        const r: GwOk = { ok: true };
        return r;
      }
      case 'deleteFile': {
        const p: string = this.safe(String(o.path || ''));
        if (this.exists(p)) fs.unlinkSync(p);
        const r: GwOk = { ok: true };
        return r;
      }
      case 'rmdir': {
        const p: string = this.safe(String(o.path || ''));
        if (this.exists(p)) this.removeTree(p, o.recursive !== false);
        const r: GwOk = { ok: true };
        return r;
      }
      case 'getUri': {
        const p: string = this.safe(String(o.path || ''));
        const r: GwUri = { uri: 'file://' + p };
        return r;
      }
      case 'getFreeSpace': {
        // 返回 0 让 bridge 自动回退 navigator.storage.estimate()
        const r: GwSpace = { free: 0, total: 0 };
        return r;
      }
      default:
        throw new Error('unsupported native method: ' + method);
    }
  }

  private removeTree(p: string, recursive: boolean): void {
    if (!recursive) {
      fs.rmdirSync(p);
      return;
    }
    try {
      const names: string[] = fs.listFileSync(p);
      for (let i = 0; i < names.length; i++) {
        const child: string = p + '/' + names[i];
        try {
          const st = fs.statSync(child);
          if (st.isDirectory()) this.removeTree(child, true);
          else fs.unlinkSync(child);
        } catch (e) {}
      }
    } catch (e) {}
    try { fs.rmdirSync(p); } catch (e) {}
  }

  private async doHttp(o: GwArgs): Promise<Object> {
    const url: string = String(o.url || '');
    const client = http.createHttp();
    const hdrs: Record<string, string> = o.headers ? o.headers : {};
    const wantBinary: boolean = o.responseType === 'arraybuffer' || o.responseType === 'blob';
    try {
      const opt: http.HttpRequestOptions = {
        method: o.method === 'POST' ? http.RequestMethod.POST : http.RequestMethod.GET,
        header: hdrs,
        expectDataType: wantBinary ? http.HttpDataType.ARRAY_BUFFER : http.HttpDataType.STRING,
        connectTimeout: Number(o.connectTimeout || 20000),
        readTimeout: Number(o.readTimeout || 600000)
      };
      const res = await client.request(url, opt);
      const status: number = Number(res.responseCode);
      const outHeaders: Record<string, string> = {};
      if (res.header) {
        for (const k of Object.keys(res.header)) {
          outHeaders[k] = String(res.header[k]);
        }
      }
      let data: string = '';
      if (wantBinary && res.result instanceof ArrayBuffer) {
        data = this.encode(res.result);
      } else if (typeof res.result === 'string') {
        data = res.result;
      } else if (res.result instanceof ArrayBuffer) {
        data = this.encode(res.result);
      } else {
        data = JSON.stringify(res.result);
      }
      const r: GwHttpResult = { status: status, headers: outHeaders, data: data, url: url };
      return r;
    } finally {
      client.destroy();
    }
  }

  /* 首次引导：把用户选定的本体目录流式复制到沙箱 noname/
   * 分片 1MB + 定时让出 UI 线程，避免大文件阻塞；只复制文件，不删除源目录内容。 */
  private async importDirAsync(srcUri: string): Promise<Object> {
    const dstRoot: string = this.root + '/noname';
    if (!fs.statSync(srcUri).isDirectory()) {
      throw new Error('所选路径不是目录');
    }
    const state: GwProgressState = { files: 0, bytes: 0 };
    await this.copyTree(srcUri, '', dstRoot, state);
    const r: GwImportResult = { files: state.files, bytes: state.bytes, ready: this.exists(dstRoot + '/noname.js') };
    return r;
  }

  private async copyTree(src: string, rel: string, dstRoot: string, state: GwProgressState): Promise<void> {
    const targetDir: string = rel ? (dstRoot + '/' + rel) : dstRoot;
    if (!this.exists(targetDir)) fs.mkdirSync(targetDir, true);
    const names: string[] = fs.listFileSync(src);
    for (let i = 0; i < names.length; i++) {
      const name: string = names[i];
      const childSrc: string = src + '/' + name;
      const childRel: string = rel ? (rel + '/' + name) : name;
      try {
        const st = fs.statSync(childSrc);
        if (st.isDirectory()) {
          await this.copyTree(childSrc, childRel, dstRoot, state);
        } else {
          await this.copyOne(childSrc, dstRoot + '/' + childRel);
          state.files++;
          state.bytes += Number(st.size);
        }
      } catch (e) {}
      if (i % 8 === 7) {
        await new Promise<void>((resolve: () => void) => setTimeout(resolve, 0));
      }
    }
  }

  private async copyOne(src: string, dst: string): Promise<void> {
    const sfd = fs.openSync(src, fs.OpenMode.READ_ONLY);
    const dfd = fs.openSync(dst, fs.OpenMode.WRITE_ONLY | fs.OpenMode.TRUNC | fs.OpenMode.CREATE);
    const CH: number = 1024 * 1024;
    try {
      const buf: ArrayBuffer = new ArrayBuffer(CH);
      let readOff: number = 0;
      for (;;) {
        const n: number = fs.readSync(sfd.fd, buf, { offset: readOff, length: CH });
        if (n <= 0) break;
        readOff += n;
        const seg: ArrayBuffer = buf.slice(0, n);
        let off: number = 0;
        while (off < n) {
          off += fs.writeSync(dfd.fd, seg.slice(off));
        }
      }
    } finally {
      fs.closeSync(sfd);
      fs.closeSync(dfd);
    }
  }
}
