# M1.5-0 动画盘点报告（只盘点，不实现）

> 日期：2026-12-28 ｜ 范围：`work/m0/version.json`（47,512 条）+ `work/m0/main.pretty.js`
> 产物：`data/anim_inventory.tsv`（**2,677 行** + 表头）、脚本 `m1_hall/tools/anim_inventory.py`
> 方法：仅对每个文件发一次 HTTP Range（≤2 KB）读文件头，带 `Referer: https://web.sanguosha.com/10/pc/`，不落盘、不全量拉取。

## 一、结论（供决策）

| 方案 | 执行档位（用户既定估算） | 积分 | 说明 |
|---|---|---|---|
| ① 先跑通 1 个 Spine 动画（路线 A，spine-libgdx 官方运行时） | Step-5 0.33x（或便宜档） | 50–150 | 目标须为 `.skel`（Spine）；注意库内有两个 Spine 版本，须分别匹配运行时 |
| startBtn 是 **`.sk`**（`LAYAANIMATION:1.6.0`）→ M1.5-B：Step-5 写解析器，以 LayaAir 开源源码为格式规格 | **Step-5 0.33x** | **200–400** | 没有现成 Java 运行时，是大厅开始按钮动画的唯一正确路径 |

**建议**：
- **大厅 `startBtn` 中心动画走路线 B**（它是 Laya 自有 `.sk`，不是 Spine；`spine-libgdx` 无法加载）。
- 路线 A 可并行做 **1 个** Spine 动画验证运行时，但必须先做版本匹配：库内 Spine 资源分 **3.6.38（756 个，其中 712 个 JSON）** 与 **4.0.56（509 个，全部 `.skel`）** 两个版本。
- 两条路线互不替代：`.sk` 1,412 个只能走 B；`.skel`/Spine JSON 1,265 个只能走 A。

### 两份带证据的结论

**① 大厅 `startBtn` 中心动画：Laya 自有 `.sk`（`LAYAANIMATION:1.6.0`），属路线 B。**

- 资源：`res/assets/animate/fuqinyizhou/SF_fuqin_kaishi.sk`（未开局）/ `SF_fuqin_jixu.sk`（继续对局）。
- 文件头字节（本地已校验副本 `assets/web/animate/fuqinyizhou/*.sk`）：`13 00 4c 41 59 41 41 4e 49 4d 41 54 49 4f 4e 3a` = `\x13\0` + `LAYAANIMATION:`，版本串 `1.6.0`。
- 加载代码：`main.pretty.js:331917-331921`（`FQYZHallStartBtn.playEffect`）：`this.effect.playEffect(\`res/assets/animate/fuqinyizhou/${a}.sk\`, e, t, ...)`，`effect` 由 `EffectUtils.GetSkeletonEffect` 创建（`SgsSkeletonEffect`，Laya Templet）。
- 注意：TSV 的「使用场景」列对该文件显示为“目录首现 FQYZRoadItemUI（331312）；文件名由运行期拼接”，原因是源码用模板字面量 `${a}.sk` 拼接文件名，静态扫描无法按文件名命中；真实调用处以本节为准。

**② `generalBtn` 大图预览：不能单一定类，取决于运行期下发的文件扩展名；该按钮打开的窗口内直接播放的动画是 Laya `.sk`。**

- `generalBtn` 点击：`main.pretty.js:331850-331852` `onGeneralBtnClick() { WindowManager.GetInstance().GetWindow("FQYZGeneralBookWindow").Show() }`。
- `FQYZGeneralBookWindow`（类定义 `main.pretty.js:507898`）内直接播放的动画：`507934` 行 `this.useEffect.playEffect("res/assets/animate/fuqinyizhou/SF_zhanji_fadong.sk", 0, !1)` → **Laya `.sk` 1.6.0**（战绩发动特效，`SgsSkeletonEffect`）。
- 武将“大图动态”资源目录 `res/assets/runtime/general/big/dynamic/<武将ID>/` 是**双格式并存**：例如 `803101/beijing.json`（`"skeleton":{"spine":"3.6.38"}`）、`803101/beijing.sk`（Laya 1.6.0）、`8105201/daiji.skel`（Spine 4.0.56）。
- 分流规则：`main.pretty.js:11950-11951` `static IsSpineSkeleton(e) { return ... e.endsWith(".skel") }`，`EffectUtils.GetEffect` 据此选 `SgsSpineSkeletonEffect` 或 `SgsSkeletonEffect`；即**只有 `.skel` 走 Spine**，`.sk` 走 Laya；`.json` 形式的 Spine 3.6.38 不被该函数识别为 Spine。
- 加载位置：`main.pretty.js:287382-287386`（`TopUILayer`）`let s = \`res/assets/runtime/general/big/dynamic/${i.FileNames}\`` → `AnimateManager.GetInstane().LoadAnimate(s, n)`；`FileNames` 来自运行期数据 `GameSeatAnimateInfo.FileNames`，**未出现在 Lua 数据包与静态 JS 常量中 → TODO**，故无法静态断定大图预览实际加载哪一种。

## 二、数量统计

| 类型 | 数量 | 版本分布 | 判定依据 |
|---|---:|---|---|
| `sk`（Laya 自有） | **1,412** | 全部 `LAYAANIMATION:1.6.0` | 文件头 `13 00` + `LAYAANIMATION:`（全量 Range 核验，1412/1412 命中） |
| `spine` | **1,265** | 3.6.38：756（JSON 712 + `.skel` 44）；4.0.56：509（全部 `.skel`） | `.skel` 二进制头版本串；JSON 的 `"skeleton":{"spine":...}` |
| `unknown` | **0** | — | — |

- `.skel` 共 553 个全部判定为 Spine；JSON 候选 712 个（793 个 JSON 中“同名 `.atlas` 存在”或路径含 spine 的）全部为 Spine 3.6.38；其余 81 个 JSON 未纳入（配置表等，非动画）。
- 配套资源（version.json 同名文件）：`.sk` → `atlas+png` 851、仅 `png` 491、无 70；Spine → `atlas` 1,210、`png` 20、无 34。
- 使用场景：按文件名在 `main.pretty.js` 首次出现的行号 + 所在类；文件名由模板字面量拼接的按最长目录前缀定位并注明“文件名由运行期拼接”；**2 条**未定位到引用（TSV 中标 TODO）。

## 三、判定法勘误

- 指令中的“前 4 字节 `LAYA`”与实测不符：`.sk` 的前 4 字节是 `13 00 4c 41`，`LAYAANIMATION:` 从第 2 字节开始（第 0 字节 `0x13` = 后续版本串 `LAYAANIMATION:1.6.0` 的长度 19）。脚本按 `head[2:6]==b"LAYA"`（兼容裸 `LAYA`）判定，已全量核验。
- 环境中已知的 4 条事实（`SgsSkeletonEffect` 1,730、`.skel` 字符串 1,617、`SpineSkeleton` 303、两种格式同以 arraybuffer 预载）按指令未重新验证。

## 四、未做事项（按指令止步）

- 未写 `.sk` 解析器，未试 Spine 版本匹配，未安装 `spine-libgdx`。
- 未下载任何完整动画文件；`FileNames` 的运行期取值、`.json` 形式 Spine 3.6.38 的实际加载路径均为 TODO。

## 五、待复核（视觉/动态判断，需强模型或真机）

- `generalBtn` 大图预览在真实网页端播放的是 `.sk` 还是 `.skel`：需在浏览器运行期观察 `GameSeatAnimateInfo.FileNames`（静态分析已到边界）。
- 2 条未定位引用的资源是否仍被使用（可能为遗留资源）。
