# V1 扩展插槽实现说明（2027-01-01）

对应规格：`V1扩展插槽与夜雨扩展导入规格_20270101.md`。
定位不变：**壳里不带任何无授权官方素材，但保留无名杀扩展格式的加载插槽**；用户自备扩展只落本机。

## 一、已实现内容

### 1. 核心：`com.sgsreplica.core.extslot.ExtSlotManager`（纯 Java，core 模块）

| 能力 | 方法 | 说明 |
| --- | --- | --- |
| 探测 ZIP | `probe(Path)` | 只读 ZIP 中央目录；识别 `[外层壳/]extension/<名>/extension.js`，自动剥壳（如 `30G手杀懒人包/extension/...`）；返回每个扩展的文件数/字节数/是否含入口；无 `extension/` 段的包抛「不是无名杀扩展包」，不写任何文件 |
| **三源分发** | `probeAny(Path)` / `installAny(Path, …)` | 按来源类型自动分发：目录 → 目录源、`.zip` → ZIP 源、`.apk` → APK 双层源、`.7z` → 明确报错（提示转 ZIP 或解出 extension/ 用文件夹导入） |
| **APK 双层解析** | `probeApk(Path)` / `installApk(Path, …)` | 懒人包 APK＝ZIP：自研中央目录解析器（EOCD 扫描 + CDH 遍历 + 本地头换算数据区偏移）在外层 APK 定位内嵌资源包（优先 `assets/noname-decade.zip`，其次 `assets/*.zip` / `*.obb`；`*.7z` 明确报错）；内嵌包 **STORE 直取零拷贝**（`FileChannel` 定界流），DEFLATE 条目边读边解压（`InflaterInputStream nowrap`）；整包 DEFLATE 时回退解到临时 zip 后走 ZIP 路径。**只读两份中央目录 + 勾选条目，不整体解压 APK、不安装不运行 APK** |
| **目录导入** | `probeDirectory(Path)` / `installFromDirectory(Path, …)` | 递归遍历目录树找 `[壳/]extension/<名>/extension.js`（目录即扩展根时前缀为空）；安装只复制勾选扩展，与 ZIP 同一套临时目录/备份/回滚逻辑 |
| **SAF 清单探测/直写提交** | `probeFromManifest(name, names, sizes)` / `commitStaged(names, src, wanted)` / `clearStaged(names)` | Android SAF 无真实路径：壳遍历文档树拿「相对路径→大小」清单做探测（不复制文件）；安装时把勾选扩展流式直写 `root/.tmp_<名>/`，`commitStaged` 校验入口、重算 SHA256、原子改名落盘——**全程不占双倍空间** |
| 流式安装 | `install(zip, names, listener, cancel)` | 只解压勾选扩展的 `extension/<名>/...`；先写 `extension/.tmp_<名>/`，完成后原子改名；失败/取消清理临时目录；覆盖安装前把旧目录移到 `extension/.bak_<名>/`；支持进度回调与取消 |
| 占用预检 | `install*` 内 | 需要字节 > 可用空间时直接报「存储空间不足：需 X / 剩余 Y」，不落盘 |
| 索引 | `extension/.index.json` | 名、来源文件名、安装时间、文件数、字节数、摘要、启用状态、顺序；索引丢失时按目录自动恢复 |
| 启用/停用 | `setEnabled(name, on)` | 安装后默认停用；启用前校验 `extension.js` 存在；同步写 `<noname>/lib.config.extensions`（按启用顺序，每行一个扩展名） |
| 排序 | `move(name, ±1)` | 上移/下移，同时更新启用列表顺序 |
| 删除 | `uninstall(name)` | 清空扩展目录与备份、移除索引、刷新启用列表 |
| 回滚 | `rollback(name)` | 把 `.bak_<名>` 恢复为当前版本（覆盖安装回退） |
| 状态/清单 | `statusJson()` / `listJson()` / `probeJson()` / `reportJson()` | 供 WebView 渲染的状态条、已安装列表、探测勾选清单、安装结果 |
| 路径安全 | `cleanName` / `safeRelative` | 拒绝 `..`、绝对路径、控制字符；越界条目记入 `skipped`，不落盘 |

### 2. Android 壳：`AndroidLauncher` + `GeweishaBridge`

- 扩展根目录：`getExternalFilesDir()/noname/extension/`（无外部存储时回退 `getFilesDir()`）。
- **导入来源（三源一等入口，规格第五节）**：
  - `extPickZip()`：系统文件选择器（`ACTION_GET_CONTENT`，`*/*`），标题「选择扩展包（ZIP / 懒人包 APK）」。`file://` 直接读路径；SAF Uri 优先用 `/proc/self/fd/<fd>` 直接给 `ZipFile`/`RandomAccessFile`，**大包不复制、不整包展开**；失败才回退复制到 cache（上限 1.5 GB）。按文件名分发 `probeAny`/`installAny`（APK 双层 / ZIP / 7z 明确报错）。
  - `extPickDir()`：`ACTION_OPEN_DOCUMENT_TREE` 选目录。遍历 `DocumentsContract` 文档树（上限 20 万条目）只取元数据构造清单 → `probeFromManifest` 探测（零复制）；安装时二次遍历，把勾选扩展流式直写 `root/.tmp_<名>/` → `commitStaged` 落盘，可取消、失败自动清暂存。
- 探测/安装/管理均在后台单线程执行；进度、结果、状态经 `window.Geweisha.onExt({type,data|message})` 回传 WebView。
- **安全红线**：
  - 安装后不自动启用，必须点「已停用 → 已启用」；
  - `WebViewClient.shouldInterceptRequest` 拦截 `*.sanguosha.com` / `*.sanguosha.cn`（返回 403），防页面/扩展私连官服；
  - 不执行扩展 JS、不授予系统权限、不内置任何官方 CDN/域名；
  - 扩展只落用户设备私有目录，不上传、不分发。

### 3. 大厅 UI：「更多 → 扩展管理」（`orig_guofeng/index.html`）

- 入口：大厅右栏「更多」面板末尾新增「扩展管理」（其余入口不变）。
- 页面：状态条（已启用 N 个 / 已安装 N 个 / 已用空间 / 上次导入时间）、已安装列表（名称、体积、文件数、来源、导入时间、启用开关、上移/下移、恢复上一版、删除二次确认）、导入按钮、探测勾选清单（全选/取消、已安装标记、缺入口禁用、需空间汇总、识别前缀）、安装进度条与取消安装。
- 桌面浏览器无原生桥时自动降级为只读提示（不报错）。

## 二、已验证（自动化）

- core 单测 `ExtSlotManagerTest`（8 项）+ `ExtSlotThreeSourceTest`（10 项，`./gradlew :core:test` 全部通过，全量 core 0 失败）：
  1. 外层壳剥壳 + 多扩展清单（名称/文件数/字节正确，按体积降序）；
  2. 非扩展 ZIP 报错且不写任何文件；
  3. 仅安装勾选项、主体目录不落盘、无 `.tmp_` 残留、安装后默认停用；
  4. 启用写 `lib.config.extensions`、上移改变启用顺序、停用后移除；
  5. 覆盖安装备份 + 回滚到上一版 + 删除清空；
  6. ZIP-Slip 路径拒绝（`../escape.txt` 不落盘）；
  7. 安装中取消后无半成品目录、无临时目录残留；
  8. 索引跨重启持久化（`enabled` 状态保留）；
  9. **伪造懒人包 APK（AndroidManifest + assets/noname-decade.zip STORE 内嵌）双层探测出 2 扩展**；
  10. **APK 安装只落勾选项、game/ 主体不混入、无 .tmp_ 残留、默认停用**；
  11. **DEFLATE 内嵌包回退临时 zip 后探测/安装成功**；
  12. **非扩展 APK 明确报错（assets 下无资源包）**；
  13. **.7z 来源给出明确报错**；
  14. **目录剥壳与目录即扩展根两种形态探测**；
  15. **目录安装只复制勾选项**；
  16. **installAny 按 APK/目录/ZIP 三源分发正确**；
  17. **STORE 大条目（300KB 跨缓冲边界）字节级一致**；
  18. **STORE 内嵌包内含 DEFLATE 条目正确解压（50KB）**。
- Web 大厅自动化（Playwright，2400×1080，mock 原生桥）：
  - 「更多」出现「扩展管理」；页面打开无 JS 报错；
  - 探测清单 3 项（1 项缺 `extension.js` 自动禁用）、全选后正确提交 `extInstall("十周年UI,皮肤切换")`；
  - 进度回调渲染、`done` toast、已安装列表 2 行、状态条 16.32 GB；
  - 启用切换、下移换序、删除二次确认后列表剩 1 行；
  - **「从文件夹导入」按钮触发 `extPickDir` 桥调用**；**安装完成弹「立即启用」条，点击后逐个 `extSetEnabled` 并提示「重进对局生效」**。
  - 截图：`docs/shots/v5/ext_empty_2400.png`、`ext_probe_2400.png`、`ext_installed_2400.png`。

## 三、与规格验收清单的对照（如实）

| # | 规格验收项 | 状态 |
| --- | --- | --- |
| 1 | 全新安装无扩展：「扩展管理」存在、列表为空、有导入按钮；基础对局可开 | 已实现 |
| 2 | 导入 29 GB ZIP 1 秒内出清单，不展开整包 | 探测只读 ZIP 中央目录（`ZipFile` 随机读，不读内容）；本轮用构造样本验证，未在 29 GB 实体包上实测 |
| 3 | 只勾「皮肤切换」：解压完成、出现在列表、启用后重进对局生效；无 `.tmp_*` | 安装/列表/启用/无残留已实现并单测；「重进对局生效」见第 10 条限制 |
| 4 | 勾「十周年UI + 假装无敌」：对局内表现与源包一致 | **未达成**（见第 10 条限制） |
| 5 | 停用、删除 | 已实现并单测/UI 验证 |
| 6 | 覆盖安装先备份可恢复 | 已实现并单测 |
| 7 | 非扩展 ZIP 明确报错、不写文件 | 已实现并单测 |
| 8 | **导入夜雨 3.9G 懒人包 APK：双层解析出扩展清单；只读不装不运行** | 已实现：`probeApk`/`installApk`（自研中央目录解析 + STORE 直取零拷贝；优先 `assets/noname-decade.zip`，兼容 `assets/*.zip`/`*.obb`）；伪造 APK 单测通过；未在夜雨 3.9G 实体包上实测 |
| 9 | 导入 3.05 GB 更新包：识别为扩展覆盖包 | 探测/覆盖安装已实现（同名扩展标「已安装·覆盖」） |
| 10 | 存储不足拒绝并显示需/余空间 | 已实现（可用空间不足时报错，不落盘） |
| 10 | 安装扩展后武将数 ≥ 源包、全部可选可开、技能与源包一致 | **未达成**：当前对局内核是 Java 规则引擎（`MatchSetup` 379 名可上场将），不是无名杀 JS 引擎；导入的 `extension.js` 目前只完成「装/管/启用列表」，尚未在引擎内执行。要达到「装了就能玩全」需要把对局内核切到无铭杀 JS 引擎（或做 JS 技能桥接层），这是下一阶段任务 |

## 四、尚未做 / 下一步

1. **引擎加载扩展（验收第 11 条「装完即玩全」）**：内嵌 JS 引擎（Rhino）或在 WebView 中载入无名杀引擎，读取 `lib.config.extensions` 后按顺序加载 `extension/<名>/extension.js`，使扩展武将/技能真正进入对局。当前 V1 只完成壳与插槽。
2. **7z 资源包兜底**：当前对 `.7z` 给出明确报错（提示转 ZIP / 解出 extension/ 目录用文件夹导入）；接入 7-Zip JBinding 或 commons-compress SevenZ 作为原生兜底尚未做。
3. 扩展自带 `config` 项的表单渲染与热重载提示。
4. 29 GB zip / 3.9G 懒人包 APK / 3.05G 更新包三种**实体包**的真机探测耗时实测（探测只读两份中央目录，理论 <1s）。
5. 扩展详情页（版本/作者从 `extension.js` 头部声明提取）与依赖提示。
