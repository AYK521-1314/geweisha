/* ============================================================================
 * 戈帷杀 · 纯鸿蒙版主页面（ArkWeb 壳）
 * ----------------------------------------------------------------------------
 * 资源路由：https://localhost/* → rawfile 壳层 或 filesDir/noname 本体
 * 零内核改动；本体 HTML 注入 Capacitor 垫片后原样加载。
 * ============================================================================ */
import { webview } from '@kit.ArkWeb';
import { common } from '@kit.AbilityKit';
import { picker } from '@kit.CoreFileKit';
import { util } from '@kit.ArkTS';
import { BusinessError } from '@kit.BasicServicesKit';
import { GeweishaNative } from '../bridge/GeweishaNative';

interface GwHeader { headerKey: string; headerValue: string }
interface GwRpcResult { ok: boolean; error?: string; data?: Object }
interface GwFilePayload { data?: string }
interface GwFileRpcResult { ok: boolean; error?: string; data?: GwFilePayload }
interface GwReadArgs { path: string }
interface GwImportArgs { uri: string }

const SHELL_FILES: string[] = [
  'gw_boot.html', 'gw_shell.js', 'geweisha_bridge.js', 'geweisha_runtime.js',
  'geweisha_sw.js', 'geweisha_lobby.js', 'geweisha_settings.html'
];

@Entry
@Component
struct Index {
  controller: webview.WebviewController = new webview.WebviewController();
  private nativeBridge: GeweishaNative | undefined = undefined;
  @State statusText: string = '正在初始化纯鸿蒙壳…';

  aboutToAppear(): void {
    const ctx: common.UIAbilityContext = getContext(this) as common.UIAbilityContext;
    const root: string = String(AppStorage.get<string>('gwRoot') || ctx.filesDir);
    this.nativeBridge = new GeweishaNative(root, (cbId: string, json: string): void => {
      try {
        const script: string = 'window.__gwNativeCallback && window.__gwNativeCallback('
          + JSON.stringify(cbId) + ',' + JSON.stringify(json) + ')';
        this.controller.runJavaScript(script);
        if (cbId.indexOf('import_') === 0) {
          const r: GwRpcResult = JSON.parse(json) as GwRpcResult;
          if (r && r.ok) {
            this.controller.runJavaScript('location.replace("/index.html")');
          } else if (r) {
            const msg: string = String(r.error || '').replace(/'/g, '');
            this.controller.runJavaScript('window.__gwBootLog && window.__gwBootLog("导入失败：' + msg + '")');
          }
        }
      } catch (e) {}
    }, (): void => {
      this.pickBodyDir();
    });
  }

  private mimeOf(p: string): string {
    const low: string = p.toLowerCase();
    if (low.endsWith('.html') || low.endsWith('.htm')) return 'text/html; charset=utf-8';
    if (low.endsWith('.js') || low.endsWith('.mjs')) return 'application/javascript; charset=utf-8';
    if (low.endsWith('.css')) return 'text/css; charset=utf-8';
    if (low.endsWith('.json')) return 'application/json; charset=utf-8';
    if (low.endsWith('.png')) return 'image/png';
    if (low.endsWith('.jpg') || low.endsWith('.jpeg')) return 'image/jpeg';
    if (low.endsWith('.gif')) return 'image/gif';
    if (low.endsWith('.webp')) return 'image/webp';
    if (low.endsWith('.svg')) return 'image/svg+xml';
    if (low.endsWith('.mp3')) return 'audio/mpeg';
    if (low.endsWith('.ogg')) return 'audio/ogg';
    if (low.endsWith('.wav')) return 'audio/wav';
    if (low.endsWith('.woff2')) return 'font/woff2';
    if (low.endsWith('.woff')) return 'font/woff';
    if (low.endsWith('.ttf')) return 'font/ttf';
    if (low.endsWith('.zip') || low.endsWith('.apk')) return 'application/zip';
    if (low.endsWith('.txt') || low.endsWith('.md')) return 'text/plain; charset=utf-8';
    return 'application/octet-stream';
  }

  private resp(data: Uint8Array, mime: string, code: number): WebResourceResponse {
    const r: WebResourceResponse = new WebResourceResponse();
    r.setResponseCode(code);
    r.setResponseData(data);
    r.setResponseMimeType(mime);
    const h1: GwHeader = { headerKey: 'Content-Type', headerValue: mime };
    const h2: GwHeader = { headerKey: 'Cache-Control', headerValue: 'no-store' };
    const h3: GwHeader = { headerKey: 'Access-Control-Allow-Origin', headerValue: '*' };
    const headers: GwHeader[] = [h1, h2, h3];
    r.setResponseHeader(headers);
    return r;
  }

  private empty(code: number): WebResourceResponse {
    return this.resp(new Uint8Array(0), 'text/plain; charset=utf-8', code);
  }

  private raw(rel: string): Uint8Array | null {
    try {
      const ctx: common.UIAbilityContext = getContext(this) as common.UIAbilityContext;
      return ctx.resourceManager.getRawFileContentSync(rel);
    } catch (e) {
      return null;
    }
  }

  private intercept(event: OnInterceptRequestEvent): WebResourceResponse {
    const url: string = event.request.getRequestUrl();
    let path: string = '/';
    try {
      const i: number = url.indexOf('://');
      const rest: string = i >= 0 ? url.substring(i + 3) : url;
      const slash: number = rest.indexOf('/');
      path = slash >= 0 ? rest.substring(slash) : '/';
      const q: number = path.indexOf('?');
      if (q >= 0) path = path.substring(0, q);
      path = decodeURIComponent(path);
    } catch (e) {
      path = '/';
    }
    if (path === '/' || path === '/index.html') {
      const body: Uint8Array | null = this.readBodyFile('noname.html');
      if (body) {
        const html: string = this.injectShell(new util.TextDecoder('utf-8').decodeToString(body));
        const out: Uint8Array = new util.TextEncoder().encode(html);
        return this.resp(out, 'text/html; charset=utf-8', 200);
      }
      const boot: Uint8Array | null = this.raw('gw_boot.html');
      return boot ? this.resp(boot, 'text/html; charset=utf-8', 200) : this.empty(404);
    }
    const rel: string = path.replace(/^\/+/, '');
    if (rel.length === 0 || rel.indexOf('..') >= 0) return this.empty(403);

    if (SHELL_FILES.indexOf(rel) >= 0) {
      const b: Uint8Array | null = this.raw(rel);
      return b ? this.resp(b, this.mimeOf(rel), 200) : this.empty(404);
    }
    const body: Uint8Array | null = this.readBodyFile(rel);
    if (body) return this.resp(body, this.mimeOf(rel), 200);
    const fallback: Uint8Array | null = this.raw(rel);
    if (fallback) return this.resp(fallback, this.mimeOf(rel), 200);
    return this.empty(404);
  }

  private readBodyFile(rel: string): Uint8Array | null {
    try {
      const clean: string = rel.split('/').filter((s: string) => s.length > 0 && s !== '.' && s !== '..').join('/');
      const fsBridge = this.nativeBridge;
      if (!fsBridge) return null;
      const args: GwReadArgs = { path: clean };
      const r: GwFileRpcResult = JSON.parse(fsBridge.invoke('readFile', JSON.stringify(args))) as GwFileRpcResult;
      if (!r || !r.ok || !r.data || !r.data.data) return null;
      const helper = new util.Base64Helper();
      return helper.decodeSync(String(r.data.data));
    } catch (e) {
      return null;
    }
  }

  private injectShell(html: string): string {
    const tag: string = '<script src="/gw_shell.js"></script><script src="/geweisha_lobby.js"></script>';
    if (html.indexOf('<head') < 0) return tag + html;
    return html.replace(/<head[^>]*>/i, (m: string) => m + tag);
  }

  private async pickBodyDir(): Promise<void> {
    try {
      const options = new picker.DocumentSelectOptions();
      options.maxSelectNumber = 1;
      const pickerView = new picker.DocumentViewPicker(getContext(this) as common.Context);
      const result = await pickerView.select(options);
      const uri: string = result && result.length > 0 ? result[0] : '';
      if (!uri) return;
      this.statusText = '正在导入本体目录，请稍候（30G 包首次导入较慢）…';
      const cbId: string = 'import_' + Date.now().toString();
      if (this.nativeBridge) {
        const args: GwImportArgs = { uri: uri };
        this.nativeBridge.invokeAsync('importDir', JSON.stringify(args), cbId);
      }
    } catch (e) {
      const err = e as BusinessError;
      this.statusText = '选择目录失败：' + (err && err.message ? err.message : String(e));
    }
  }

  build() {
    Column() {
      Web({
        src: 'https://localhost/gw_boot.html',
        controller: this.controller
      })
        .javaScriptProxy({
          object: this.nativeBridge,
          name: '__gwNative',
          methodList: ['invoke', 'invokeAsync'],
          controller: this.controller
        })
        .onInterceptRequest((event: OnInterceptRequestEvent): WebResourceResponse => {
          return this.intercept(event);
        })
        .domStorageAccess(true)
        .fileAccess(true)
        .javaScriptAccess(true)
        .mixedMode(MixedMode.All)
        .cacheMode(CacheMode.Default)
        .width('100%')
        .height('100%')
    }
    .width('100%')
    .height('100%')
    .backgroundColor('#FF16181B')
  }
}
