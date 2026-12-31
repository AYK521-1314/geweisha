# M0 网页端主线：解包、JS 索引、大厅布局与资源映射

> 范围：仅网页端公开明文/公开静态资源（`web.sanguosha.com`）与公开解密脚本。未下载 APK 整包；未触碰 libil2cpp / `.pb` / `assets/res/new` PK 容器 / 二次打包 / 过签 / Frida 对抗。仅个人学习研究。

## 1. 网页端解包与哈希

| 文件 | 大小(B) | 说明 |
|---|---:|---|
| `work/m0/sgsGame.sgs` | 6,095,577 | CDN 原始加密主程序（`stage: ofb` 单层 OFB 解密后为 ZIP） |
| `work/m0/resc` | 10,787 | 解密 WASM（与 `sgs_decrypt.py` 同目录，用 wasmtime 51.0.0 执行导出函数 `a/d/e/f`） |
| `work/m0/sgsGame.sgs_zip/main.min.js` | 30,006,159 | 解密解压后的未混淆主程序；与手册预期字节数完全一致；sha256=`103318a32b668e860a478e3fbeafcd9fcc63fbd2f7307fe1a9d364c78444e959` |
| `work/m0/main.pretty.js` | 573514 行 | `jsbeautifier` 格式化副本：原文件 **0 个换行符**（所有原始行号均为第 1 行），为便于定位生成格式化行号 |
| `work/m0/version.json` | 47,512 条 | `{相对路径: CRC32十六进制(无前导0)}` 映射（例：`c0ecc90` 对应整数 `0x0c0ecc90`） |

## 2. JS 索引产物与列定义（TSV 无表头，沿用既有项目约定）

- `data/web_js_index.tsv`：**11758 行**（验收 ≥11,700 通过）。列顺序：`class_name` | `line`（`main.pretty.js` 行号） | `enclosing_function`（所在函数，11,758 个类均声明在顶层 `var Sgs = function(){}` 内，缩进统一 2 空格，故均为 `Sgs`） | `extends` | `orig_line`（原文件恒为 1） | `orig_char_offset`（在 `main.min.js` 中的字符偏移）。提取脚本：`tools/js_index.py`。
- `data/web_scenes.tsv`：**82 行**（验收 =82 通过）。口径：类名以 `Scene` 结尾的全部类声明，含 `extends`；列顺序：`class_name` | `extends` | `line`（pretty 行号） | `resNames`（构造器内数组字面量原文，无则空） | `enclosing_function`。补充说明：`GChSSmallGameBase` 也直接继承 `SceneBase` 但不以 `Scene` 结尾，属于基类而非命名 `*Scene` 的 82 个场景类。

## 3. FQYZHallScene → FQYZHallView 调用链（带双出处）

| # | 节点 | 行为证据 | 格式化出处 | 原始出处 |
|---:|---|---|---|---|
| 1 | `FQYZHallScene extends NewStyleScene` | 构造器声明 this.resNames=["fqyzHall"]，silenceResArr=["fqyzSelectGenearl","fqyzMap"]（首屏资源组名 fqyzHall） | `main.pretty.js:331929` | `main.min.js:1@char17022657` |
| 2 | `FQYZHallScene.creatOtherSP` | UIMakerUtil.MakeSgsSprite 创建 mapSP/uiSP/effectSP/baseSP 等图层 Sprite（uiSP 承载 hallView） | `main.pretty.js:331941` | `main.min.js:1@char17022877` |
| 3 | `FQYZHallScene.createChildren` | this.hallView = new FQYZHallView([this.effectSP,this.baseSP,this.iconSP,this.txtSP,this.fqyzBaseSP,this.topSP]); this.uiSP.addDrawChild(this.hallView) | `main.pretty.js:331956` | `main.min.js:1@char17023715` |
| 4 | `FQYZHallView extends SgsFlatContainer` | constructor(e) 调 super(e) 把 6 个渲染层数组传给 SgsFlatContainer.otherRenders，并调 this.createChildren() | `main.pretty.js:331826-331829` | `main.min.js:1@char17016735` |
| 5 | `FQYZHallView.createChildren` | UIMakerUtil.MakeSgsTexture / MakeSgsTextOtherChild / MakeSgsFlatButton 创建 timeBg/timeTxt/generalBtn/cardBtn/wukuBtn；new FQYZHallStartBtn 与 FQYZEnemyPropView；调 this.updateJumpBtn() | `main.pretty.js:331829` | `main.min.js:1@char17016841` |
| 6 | `FQYZHallView.updateJumpBtn` | 条件 CheckShowOpenChestBoxBtn() 下 UIMakerUtil.MakeSgsFlatButton(this,57,41,null,["fqyzHallJumpBtnNormal","fqyzHallJumpBtnOver"]) 并绑定 onJumpBtnClick | `main.pretty.js:331832` | `main.min.js:1@char17018366` |
| 7 | `RES.LoadConfig + default.res.json group["fqyzHall"]` | LoadConfig(...,"res/") 映射资源根；default.res.json 中 name="fqyzHall" 的组展开 keys=fqyzHall_atlas,fuqinyizhouHallBg,SF_fuqin_jixu_sk,SF_fuqin_kaishi_sk,SF_fuqin_beijing_sk,fqyzBase_atlas | `main.pretty.js:573235` | `main.min.js:1@char29566831` |

## 4. 大厅首屏资源拉取与逐个校验（M0-4）

- **资源组依据**：`FQYZHallScene` 构造器 `this.resNames=["fqyzHall"]`，经 `default.res.json` 中 `groups[name="fqyzHall"]` 展开为 6 个资源键：`fqyzHall_atlas`, `fuqinyizhouHallBg`, `SF_fuqin_jixu_sk`, `SF_fuqin_kaishi_sk`, `SF_fuqin_beijing_sk`, `fqyzBase_atlas`。
- 其中 `fqyzHall_atlas`、`fqyzBase_atlas` 需各自配套 `.png` 贴图才能渲染；3 个 `.sk` 骨骼文件同样需配套 `.png` 纹理，故额外拉取 **5 张配套 PNG**，合计 **11 个文件**（只按需拉首屏组，未拉取全量 47,512 条资源）。
- 校验规则：HTTP 状态 `200` + 下载字节数 >0 且等于响应 `Content-Length` + **CRC32 与 `version.json` 哈希整数精确相等**（同时记录 MD5/SHA-256 于 `work/m0/assets_fetch_report.json`）。
- **结果：11 / 11 通过（100.00%，验收 ≥90% 达成）**。本地根目录为 `assets/web/`（省略 `res/assets/` 前缀落盘）。

| 资源名 | 角色 | 大小(B) | 预期 CRC32(version.json) | 实测 CRC32 | 校验 | CDN URL | 本地路径 |
|---|---|---:|---|---|---|---|---|
| `fqyzHall_atlas` | group_key | 9324 | `c0ecc90` | `0c0ecc90` | PASS | <https://web.sanguosha.com/10/pc/res/assets/modeGame/fuqinyizhou/fqyzHall.atlas?v=c0ecc90> | `assets/web/modeGame/fuqinyizhou/fqyzHall.atlas` |
| `fuqinyizhouHallBg` | group_key | 2243836 | `793ecd53` | `793ecd53` | PASS | <https://web.sanguosha.com/10/pc/res/assets/modeGame/fuqinyizhou/fuqinyizhouHallBg.png?v=793ecd53> | `assets/web/modeGame/fuqinyizhou/fuqinyizhouHallBg.png` |
| `SF_fuqin_jixu_sk` | group_key | 142330 | `62cb7159` | `62cb7159` | PASS | <https://web.sanguosha.com/10/pc/res/assets/animate/fuqinyizhou/SF_fuqin_jixu.sk?v=62cb7159> | `assets/web/animate/fuqinyizhou/SF_fuqin_jixu.sk` |
| `SF_fuqin_kaishi_sk` | group_key | 142546 | `f15d31ec` | `f15d31ec` | PASS | <https://web.sanguosha.com/10/pc/res/assets/animate/fuqinyizhou/SF_fuqin_kaishi.sk?v=f15d31ec> | `assets/web/animate/fuqinyizhou/SF_fuqin_kaishi.sk` |
| `SF_fuqin_beijing_sk` | group_key | 119844 | `1145059a` | `1145059a` | PASS | <https://web.sanguosha.com/10/pc/res/assets/animate/fuqinyizhou/SF_fuqin_beijing.sk?v=1145059a> | `assets/web/animate/fuqinyizhou/SF_fuqin_beijing.sk` |
| `fqyzBase_atlas` | group_key | 20101 | `e8a172d2` | `e8a172d2` | PASS | <https://web.sanguosha.com/10/pc/res/assets/modeGame/fuqinyizhou/fqyzBase.atlas?v=e8a172d2> | `assets/web/modeGame/fuqinyizhou/fqyzBase.atlas` |
| `fqyzHall_atlas__image` | atlas_companion_png | 280948 | `8a15aac9` | `8a15aac9` | PASS | <https://web.sanguosha.com/10/pc/res/assets/modeGame/fuqinyizhou/fqyzHall.png?v=8a15aac9> | `assets/web/modeGame/fuqinyizhou/fqyzHall.png` |
| `SF_fuqin_jixu_sk__png` | sk_companion_png | 276839 | `2461165c` | `2461165c` | PASS | <https://web.sanguosha.com/10/pc/res/assets/animate/fuqinyizhou/SF_fuqin_jixu.png?v=2461165c> | `assets/web/animate/fuqinyizhou/SF_fuqin_jixu.png` |
| `SF_fuqin_kaishi_sk__png` | sk_companion_png | 292640 | `76e3df86` | `76e3df86` | PASS | <https://web.sanguosha.com/10/pc/res/assets/animate/fuqinyizhou/SF_fuqin_kaishi.png?v=76e3df86> | `assets/web/animate/fuqinyizhou/SF_fuqin_kaishi.png` |
| `SF_fuqin_beijing_sk__png` | sk_companion_png | 360714 | `9831a617` | `9831a617` | PASS | <https://web.sanguosha.com/10/pc/res/assets/animate/fuqinyizhou/SF_fuqin_beijing.png?v=9831a617> | `assets/web/animate/fuqinyizhou/SF_fuqin_beijing.png` |
| `fqyzBase_atlas__image` | atlas_companion_png | 214366 | `85738b86` | `85738b86` | PASS | <https://web.sanguosha.com/10/pc/res/assets/modeGame/fuqinyizhou/fqyzBase.png?v=85738b86> | `assets/web/modeGame/fuqinyizhou/fqyzBase.png` |

## 5. 布局皮肤（图集子项）→ 图集/贴图 URL → 本地路径

`parseAtlas`（`main.min.js`）将每个 `.atlas` 的 `frames` 键去 `.png` 后注册到 `atlasSubitemDic`，因此 `UIMakerUtil` 里的 `fqyzHallGeneralBtnNormal` 等皮肤名对应 `fqyzHall.atlas`（或 `fqyzBase.atlas`）中的帧 `<皮肤名>.png`，像素由图集 JSON 的 `frame.w/h` 给出：

| 皮肤/资源名 | 状态 | 所属图集(本地) | 贴图 CDN URL | 贴图本地路径 | 帧尺寸与位置 |
|---|---|---|---|---|---|
| `SF_fuqin_jixu.sk` | 非首屏图集皮肤/动态 | `-` | <-> | `-` | - |
| `SF_fuqin_kaishi.sk` | 非首屏图集皮肤/动态 | `-` | <-> | `-` | - |
| `fqyzBaseDifficultBg` | 已落地 | `assets/web/modeGame/fuqinyizhou/fqyzBase.atlas` | <https://web.sanguosha.com/10/pc/res/assets/modeGame/fuqinyizhou/fqyzBase.png?v=85738b86> | `assets/web/modeGame/fuqinyizhou/fqyzBase.png` | 120x90 (atlas x=125,y=491) |
| `fqyzBasePropBg1` | 已落地 | `assets/web/modeGame/fuqinyizhou/fqyzBase.atlas` | <https://web.sanguosha.com/10/pc/res/assets/modeGame/fuqinyizhou/fqyzBase.png?v=85738b86> | `assets/web/modeGame/fuqinyizhou/fqyzBase.png` | 928x103 (atlas x=0,y=387) |
| `fqyzHallCardBtnNormal` | 已落地 | `assets/web/modeGame/fuqinyizhou/fqyzHall.atlas` | <https://web.sanguosha.com/10/pc/res/assets/modeGame/fuqinyizhou/fqyzHall.png?v=8a15aac9> | `assets/web/modeGame/fuqinyizhou/fqyzHall.png` | 144x44 (atlas x=0,y=721) |
| `fqyzHallCardBtnOver` | 已落地 | `assets/web/modeGame/fuqinyizhou/fqyzHall.atlas` | <https://web.sanguosha.com/10/pc/res/assets/modeGame/fuqinyizhou/fqyzHall.png?v=8a15aac9> | `assets/web/modeGame/fuqinyizhou/fqyzHall.png` | 144x44 (atlas x=329,y=451) |
| `fqyzHallGeneralBtnNormal` | 已落地 | `assets/web/modeGame/fuqinyizhou/fqyzHall.atlas` | <https://web.sanguosha.com/10/pc/res/assets/modeGame/fuqinyizhou/fqyzHall.png?v=8a15aac9> | `assets/web/modeGame/fuqinyizhou/fqyzHall.png` | 101x44 (atlas x=427,y=734) |
| `fqyzHallGeneralBtnOver` | 已落地 | `assets/web/modeGame/fuqinyizhou/fqyzHall.atlas` | <https://web.sanguosha.com/10/pc/res/assets/modeGame/fuqinyizhou/fqyzHall.png?v=8a15aac9> | `assets/web/modeGame/fuqinyizhou/fqyzHall.png` | 101x44 (atlas x=427,y=689) |
| `fqyzHallJumpBtnNormal` | 已落地 | `assets/web/modeGame/fuqinyizhou/fqyzHall.atlas` | <https://web.sanguosha.com/10/pc/res/assets/modeGame/fuqinyizhou/fqyzHall.png?v=8a15aac9> | `assets/web/modeGame/fuqinyizhou/fqyzHall.png` | 110x297 (atlas x=569,y=501) |
| `fqyzHallJumpBtnOver` | 已落地 | `assets/web/modeGame/fuqinyizhou/fqyzHall.atlas` | <https://web.sanguosha.com/10/pc/res/assets/modeGame/fuqinyizhou/fqyzHall.png?v=8a15aac9> | `assets/web/modeGame/fuqinyizhou/fqyzHall.png` | 110x297 (atlas x=680,y=501) |
| `fqyzHallSwitchBtn` | 已落地 | `assets/web/modeGame/fuqinyizhou/fqyzHall.atlas` | <https://web.sanguosha.com/10/pc/res/assets/modeGame/fuqinyizhou/fqyzHall.png?v=8a15aac9> | `assets/web/modeGame/fuqinyizhou/fqyzHall.png` | 45x45 (atlas x=474,y=451) |
| `fqyzHallTimeBg` | 已落地 | `assets/web/modeGame/fuqinyizhou/fqyzHall.atlas` | <https://web.sanguosha.com/10/pc/res/assets/modeGame/fuqinyizhou/fqyzHall.png?v=8a15aac9> | `assets/web/modeGame/fuqinyizhou/fqyzHall.png` | 353x31 (atlas x=0,y=689) |
| `fqyzHallWukuBtnNormal` | 已落地 | `assets/web/modeGame/fuqinyizhou/fqyzHall.atlas` | <https://web.sanguosha.com/10/pc/res/assets/modeGame/fuqinyizhou/fqyzHall.png?v=8a15aac9> | `assets/web/modeGame/fuqinyizhou/fqyzHall.png` | 101x44 (atlas x=145,y=721) |
| `fqyzHallWukuBtnOver` | 已落地 | `assets/web/modeGame/fuqinyizhou/fqyzHall.atlas` | <https://web.sanguosha.com/10/pc/res/assets/modeGame/fuqinyizhou/fqyzHall.png?v=8a15aac9> | `assets/web/modeGame/fuqinyizhou/fqyzHall.png` | 101x44 (atlas x=247,y=721) |

## 6. 布局 JSON 与 HTML 预览说明（M0-3）

- `data/hall_layout.json`：共 **26 个控件/组件节点**，其中 **26 个 x/y/w/h 全部为非负数值齐全**（验收 ≥10 个通过）。尺寸来源分布：`atlas_frame=8`, `text_estimated(x,y精确,w,h按字号估算)=14`, `child_class_size_or_bg_frame=2`, `zero_or_unset=1`, `factory_explicit=1`。
- 直属控件字段（`owner=FQYZHallView`）：`timeBg`, `timeTxt`, `generalBtn`, `cardBtn`, `wukuBtn`, `startBtn`, `enemyPropView`, `jumpBtn`。
- `abs_x/abs_y` = 父容器画布偏移 + 本控件局部坐标 `x/y`：例如 `enemyPropView` 位于 `(323,733)`，其内部 `switchBtn` 局部 `(182,56)`、画布绝对坐标 `(505,789)`（组件外框仅作标注，事件坐标按局部叠加）。
- 每个控件均含：`control_type`（运行时类）、`factory`（工厂调用或构造器）、`x/y/w/h`、`abs_x/abs_y`、`resources` 与 `resource_detail`（图集帧矩形与贴图本地/远端路径）、`events`（`Laya.Event.CLICK` → 处理函数名及处理函数行号）、`size_source` 与精确 `source` 出处。
- 已知边界（如实说明，不伪造精确值）：`SgsText` 未显式传宽高时画布宽高由字体度量决定，本文档与 JSON 保留精确 `x,y` 并在 `w,h` 填估算值且标 `size_source=text_estimated`；`timeTxt.text` 在 `updateUI` 中由活动起止日期格式化生成；`startBtn` 中心骨骼动画按 `IsOpenGame` 在 `SF_fuqin_jixu.sk` / `SF_fuqin_kaishi.sk` 间切换，HTML 中以虚线外框标示该区域。
- 绝对定位预览文件：**`data/hall_layout_preview.html`**（1600×900 画布，背景为已落地的 `fuqinyizhouHallBg.png`，按钮/图标用本地图集 PNG 配 CSS `background-position` 按帧精确裁切，无外部网络依赖）。
