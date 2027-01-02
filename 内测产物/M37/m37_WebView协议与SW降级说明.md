# 戈帷杀 M37 · WebView 加载协议确认与 Service Worker 降级说明（补充验收 r2）

## 1. 结论：不是 `file://`，是 `https://localhost`

对一体包 `内测产物/M37/geweisha-allinone-com.geweisha.game.apk` 的 `classes.dex` 反汇编（`dexdump` 定位 `com.libnoname.noname.MainActivity.onCreate`）证据如下：

1. `MainActivity.onCreate` 注册 `WebViewAssetLoader.Builder()`
   - `setDomain("localhost")`
   - `addPathHandler("/", JsAwarePathHandler(context, "public"))`（映射 `assets/public/`）
2. 将其包装的 `WebViewClient` 设置给上游 Capacitor WebView。
3. 当 `CapConfig.isResolveServiceWorkerRequests()` 为真时，调用：
   `ServiceWorkerController.getInstance().setServiceWorkerClient(new ServiceWorkerClient(){ shouldInterceptRequest → assetLoader.shouldInterceptRequest })`
   - `assets/capacitor.config.json` 未写 `android.resolveServiceWorkerRequests`，上游 `CapConfig` 默认值为 `true`（dex 中 `JSONUtils.getBoolean(..., "android.resolveServiceWorkerRequests", true)`）。
4. 最后 `webView.loadUrl("https://localhost/index.html")`。
5. `AndroidManifest.xml` 中 `usesCleartextTraffic=false`，与 `https` 虚拟源一致。

因此页面处于 **安全上下文（secure context）**，`navigator.serviceWorker.register` 可用；**但这只证明注册 API 可用，不等于真机 SW 已 active**，真机必须实测第 0 项 `/_gw/sw_probe → x-gw-sw: alive`。`file://` 的假设不成立。

## 1.5 注册行为澄清：「register: false」与「register/active 探针」并不矛盾

| 问题 | 结论 |
|---|---|
| 上游 `assets/public/service-worker.js` 是否被改动？ | **逐字节不变**（静态验收逐项比对通过），依然由叠加 worker 顶层 `import './service-worker.js'` 原样加载，上游 `.ts` / `?raw` JIT 逻辑照常工作 |
| 壳层是否关闭了 SW 注册？ | **没有关闭**。壳层采用第三种方式——**注册改道**：`geweisha_runtime.js` 在 `index.html` 内联注册脚本之前覆盖 `navigator.serviceWorker.register()`，把匹配 `/service-worker\.js$/` 的注册 URL 改指 `./geweisha_sw.js`（`type:'module'`） |
| 那 `state.sw.registered: false` 是什么？ | 只是**探针运行前的初始字段值**（`geweisha_runtime.js` 中 `sw.registered/active/controlled/...` 初始化为 false）；`probeSW()` 执行后 `sw.registered = !!reg`、`sw.active = !!active` 会如实写入实测值。它不代表「壳层关闭了注册」 |
| 真机已注册但实际是否 active？ | 以 `[GWPERF] swRouteProbe={"path":"/_gw/sw_probe","header":"x-gw-sw","expect":"alive","ok":true}` 与 `[GWPERF] swMode=sw-active` 为准；若失败则 `[GWPERF] swFallback=<原因>`，自动降级纯 `wrapFs` 清单挂载 |

### 旧 SW 缓存残留与版本升级清理策略

1. **缓存隔离与命名**：叠加层 CacheStorage 仅使用 `gw-assets-` 前缀（当前 `gw-assets-v1`），不触碰上游内核自身缓存；条目以 `/_capacitor_file_/...` 原生路径为键，避免缓存版本漂移。
2. **activate 自动清理**：新 worker `skipWaiting()` + `clients.claim()` 立即接管，并在 `activate` 阶段执行 `gwPurgeObsolete()`，删除所有非当前版本的 `gw-assets-*` 旧缓存（旧构建残留不会跨版本累积）。
3. **陈旧 registration 注销**：若旧版曾直接注册上游 `/service-worker.js`，升级时 `getRegistrations()` 检出并 `unregister()`，防止双 worker 竞态；上游文件本身不动。
4. **主动清理入口**：`clearCache()` / 设置页「清理缓存并重建索引」向 worker 发 `gw-cache-purge`，同时清理当前缓存与旧前缀缓存并重置 LRU 统计；切换档位、重建 `.index.json`、内存压力自动降档时均可触发。
5. **降级时**：SW 不参与 `/extension/` 路由，`wrapFs` 清单挂载照常生效；离线旧缓存即使存在也不会被误用。

## 2. 真机 SW 注册探针与自动降级路径

注入位置：`geweisha_runtime.js`（在 `index.html` 头部、早于上游 `navigator.serviceWorker.register` 内联脚本加载）。

探针顺序：

| 步骤 | 检查 | 失败处理 |
|---|---|---|
| 1 | `navigator.serviceWorker` / `isSecureContext` / 非 `file:` | `fallback`，原因 `no-serviceWorker-api` / `insecure-origin` / `file-origin` |
| 2 | `register('./geweisha_sw.js', {type:'module', scope:'./'})`（5s 超时） | `fallback`，记录异常信息 |
| 3 | 等待 `registration.active`（4.5s） | `fallback: no-active-worker` |
| 4 | `MessageChannel` 发送 `gw-probe`，等待 `gw-probe-ack`（1.8s） | `fallback: probe-no-ack` |
| 5 | 检查 `navigator.serviceWorker.controller`；已受控时 `fetch('/_gw/sw_probe')` 校验响应头 `x-gw-sw: alive`（兼容旧路由 `/__gw_sw_probe__` + `X-Geweisha-SW: active`） | 未受控记 `sw-pending`（下次导航生效）；已受控但路由失败 `fallback: route-probe-failed` |

> **真机验收第 0 项**：`/[GWPERF] swRouteProbe` 中 `path=/_gw/sw_probe`、`header=x-gw-sw`、`expect=alive`、`ok=true`，且 `swMode=sw-active`；若注册失败，须同时回传 `[GWPERF] swFallback=` 与 `[GWPERF] snapshot` 中 `overlayActive=true`（证明自动降级后清单挂载仍生效）。

降级后的保证：

- **SW 只负责 `/extension/` 静态资源的按需路由与 CacheStorage LRU，不承担清单挂载**。
- `activation.json` + `.index.json` 的可见性/读取由 `geweisha_runtime.js` 的 `wrapFs`（包裹上游 `IosFileSystem`）完成，完全不依赖 Service Worker；降级后内核仍只看到激活白名单、读路径仍指向 `geweisha_pool/extension/`，内核源文件仍逐字节零改动。
- 降级时设置页「流畅化」显示 `SW 路由：已降级为纯清单挂载（原因）`；预加载对 `/extension/` 的预热会跳过，避免无效 404；不影响游戏进入、导入、档位切换与回滚。
- 探针状态可通过 `GeweishaRuntime.state.sw` / `window.__gwPerf.swMode` / 设置页 `extPerfStatus().sw` 读取，也会在 logcat 输出 `[GWPERF] swMode=...` 与 5s 快照。

## 3. 若后续改成 `file://` 的兜底配置说明（当前包不启用）

`file://` 源不能注册 Service Worker。若未来某个定制壳/分支必须使用本地文件，需要同时具备：

1. **Loopback HTTP 服务**：应用进程内启动 `ServerSocket` 绑定 `127.0.0.1` 随机端口（只监听回环，不对外），把 `assets/public` 作为根目录，`/extension/` 可由壳层按 `activation.json` 映射到私有 `geweisha_pool/extension/`；`WebView.loadUrl("http://127.0.0.1:<port>/index.html")`。`http://127.0.0.1` 在 Chromium/WebView 属于安全上下文，可注册 SW。
2. **ServiceWorkerController 配置**：
   ```java
   ServiceWorkerController.getInstance().setServiceWorkerClient(
     new ServiceWorkerClient() {
       @Override public WebResourceResponse shouldInterceptRequest(WebResourceRequest request) {
         // 回环服务已能响应，此处只处理需要直读私有目录的 /extension/ 请求；
         // 若使用 WebViewAssetLoader，注意 SW 请求需走同一套拦截（本包 MainActivity 已按
         // android.resolveServiceWorkerRequests 配置了 ServiceWorkerClient）。
         return null;
       }
     });
   ```
3. `networkSecurityConfig` 对 `127.0.0.1` 允许 cleartext（当前 Manifest `usesCleartextTraffic=false`，本包 `https://localhost` 不需要）。
4. 仍需保留本补充验收的 SW 探针：探针失败自动降级回 `wrapFs` 清单挂载，保证「不崩优先」。

> 本补充版没有改动 dex / Manifest，仅使用上游已有的 `https://localhost` + `ServiceWorkerController` 路径，因此不引入 cleartext 或本机端口监听。
