# M2-0 四个外围页面规格盘点与帧率专项结论

> 日期：2026-12-28 ｜ 性质：**只定位与出规格，不做任何实现**
> 证据源：`/workspace/work/m0/main.pretty.js`（573,514 行；全程仅 grep / Python 定向行切片，**未整文件 Read**）、`work/m0/default.res.json`、`work/m0/version.json`（47,512 条）、`data/datapack/config/` 与 `config_tables/` 离线拆表、`m1_hall` Java 源码（只读）
> 红线核查：**未改任何 Java 文件**（`AnimTestScreen.java` mtime 仍为 `2026-12-28 11:11:52`，无 Java 文件在 `sk_heads.tsv` 12:44:50 之后被修改）；未改 `sk_b1.json`、`data/datapack/skills.tsv`、`sk_heads.tsv`；未做 P3.5 剩余 unknown 分类。本轮仅额外做了少量公开静态配置/图集描述的小文件读取验证（含 CRC 校验，产物只放临时目录，未污染交付目录）。

---

## 〇、页面口径先对齐（避免把模式大厅子页当成四件套）

源码里字面最接近的“图鉴/收藏/换装”有多处，必须区分层级：

| 用户叫法 | 本规格采用的主口径（主大厅通用功能窗口） | 为什么不采用其它同名/近名窗口 |
|---|---|---|
| 图鉴 | **`NSGeneralWindow`**（`getWindowName()` 返回 `words.General` = **“武将”**，`495556–495557`；源码没有名为“图鉴”的窗口标题） | 当前 M1 Demo 的 `FQYZHallView`（`331825`）是**芙琴益州模式大厅**，其 `generalBtn` 打开的是 `FQYZGeneralBookWindow`（`507898`，文案 `FQYZ_GENERAL_BOOK_TIP_1` = “将池”），是模式将池而非全武将图鉴。另有 `FQYZCardBookWindow`（`508022`）文案才是“卡牌图鉴”，属于卡牌不属于武将。 |
| 收藏册 | **`NSSkinCollectWindow`**（标题 `words.Skin_Title` = “皮肤收藏册”，`491481`） | 武将窗口里另有“名将堂”`NewStyleGradeCollectionWindow`（由 `NSGeneralWindow.onMingJinagBtnClick` `495711–495714` 打开）与收集任务 `CollectTaskWindow`；它们不是皮肤套装收藏册。 |
| 设置 | **`NSUserSettingWindow`**（标题 `words.User_Set_Tip1` = “系统设置”，`452714`） | 唯一通用系统设置主窗口。 |
| 皮肤/换装 | 主口径为**武将皮肤/换装 `NSGeneralSkinWindow`**（标题 `words.Skin` = “皮肤”，`490477–490479`） | 主大厅另有“三国秀换装”`AvatarShowWindow`（`500052`），穿戴的是头像框/背景/三国秀（`DressType.AVATAR/BORDER/BACKGROUND`），不是武将立绘皮肤；文末单列对照。**易混淆坑**：`TopButtonBar.skinBtn`（`292577–292578`）打开的是 `NewStyleSelectBattleBgWindow`（战场背景），也不是武将皮肤。 |

---

## 一、T1 定位：类名、继承链、行号与大厅入口

### 1.1 公共继承链基类行号
- `SgsContainer`（`27779`）→ `Laya.Sprite`。
- `PopUpWindow`（`35879`）→ `SgsContainer`。
- `NewStylePopUpWindow`（`350168`）→ `PopUpWindow`；`NewStyleFullPopUpWindow`（`350179`）→ `NewStylePopUpWindow`。
- `NewStyleCommonPopUpWindow`（`350299`）→ `NewStylePopUpWindow`；`NewStyle1Window`（`350358`）→ `NewStyleCommonPopUpWindow`。

### 1.2 四页与相关窗口总表

| 页面 | 类声明行号与继承链 | 从大厅/主界面进入的入口控件与证据行号 | 窗口打开方式 |
|---|---|---|---|
| 图鉴（主口径：武将列表） | **`NSGeneralWindow`**（`495552`）→ `NewStyleFullPopUpWindow` → `NewStylePopUpWindow` → `PopUpWindow` → `SgsContainer` → `Laya.Sprite` | **主大厅右侧栏** `RightShowView`（`293074`）`generalBtn` → `onGeneralClick`（`293216–293217`）→ `showGeneralWindow`（`293219–293220`）直接 `GetWindow("NSGeneralWindow")`。<br>**底部功能栏** `FunctionBtnBar`（`337455`）`generalBtn`（`337213`）与 `YJFunctionBtnBar`（`336920`）`generalBtn`（`337734`）→ `TaskManager.openFunctionWindow(JumpType.GENERAL)` | `JumpType.GENERAL = 11`（常量行 `153998`）；跳转映射表 `567939–567949` 指向 `NSGeneralWindow`；`openFunctionWindow` 实现 `107231–107251`（`JUMP_TYPE_WINDOW_1` 直接打开，`JUMP_TYPE_WINDOW_2` 先 `CloseAllWindow` 再 `delayEnterScene` 后打开）。 |
| 收藏册（皮肤收藏册） | **`NSSkinCollectWindow`**（`491447`）→ `NewStyleFullPopUpWindow` → `NewStylePopUpWindow` → `PopUpWindow` → `SgsContainer` → `Laya.Sprite` | **没有独立的主大厅一级直达按钮。**链路是：主大厅 `RightShowView.skinBtn`（`293222` `onSkinClick` → `293231–293232` `showSkinWindow`）或功能栏 `skinBtn`（`337210` / `337731`，`JumpType.SKIN = 8`）→ 先开 `NSGeneralSkinWindow` → 点击底部 **`skinSuitBtn`**（在 `490497` 创建，label `words.GENERAL_SKIN_WINDOW_TIP_1` = “收藏册”，位置约 `(1360,818)`）→ `onSkinSuitBtnClick`（`490518–490519`）打开 `NSSkinCollectWindow` | 皮肤窗口内部直接 `GetWindow("NSSkinCollectWindow").Show()`。`JumpType.SKIN` 跳转表项（`567939–567949`）含 `FOSSkin` 功能开放检查。 |
| 设置 | **`NSUserSettingWindow`**（`452709`）→ `NewStyle1Window` → `NewStyleCommonPopUpWindow` → `NewStylePopUpWindow` → `PopUpWindow` → `SgsContainer` → `Laya.Sprite` | `TopButtonBar`（`292549`）`settingBtn` → `btnClickHandler` 的 `settingBtn` 分支（`292601`）打开；功能栏 `FunctionBtnBar`（`337710`）与 `YJFunctionBtnBar`（`337189`）的设置分支同样打开它 | `WindowManager.GetWindow("NSUserSettingWindow").Show()`；构造器 `modal=true`、`resName="newStyleUserSetting"`（`452710–452711`）。 |
| 皮肤（武将皮肤/换装） | **`NSGeneralSkinWindow`**（类声明 `490473`；`getWindowName` `490477–490479` 返回 `words.Skin`）→ `NewStyleFullPopUpWindow` → `NewStylePopUpWindow` → `PopUpWindow` → `SgsContainer` → `Laya.Sprite` | `RightShowView.skinBtn`（`293222` → `293231–293232`）；或 `FunctionBtnBar`/`YJFunctionBtnBar` 的 `skinBtn`（`337210` / `337731`）→ `JumpType.SKIN` | 同上，受 `FOSSkin` 开放检查约束。 |
| 对照：三国秀换装 | **`AvatarShowWindow`**（`500052`）→ `GeneralStyleWindow`（`445975`）→ `NormalPopUpWindow`（`350481`）→ `PopUpWindow` → `SgsContainer` → `Laya.Sprite` | `RightShowView.dressUpBtn` → `onDressUpClick`（`293234`）→ `showAvatarShowWindow`（`293243–293244`）；或功能栏 `showBtn`（`337144` / `337671`）→ `JumpType.AVATAR_SHOW` | `JumpType.AVATAR_SHOW = 10`（`153998`），含 `FOSDress` 检查，`JUMP_TYPE_WINDOW_2`。 |
| 对照：模式大厅三按钮（排除） | `FQYZGeneralBookWindow`（`507898`，extends `NewStyle1Window`）；`FQYZCardBookWindow`（`508022`，extends `NewAthleticsCardBookWindow`）；`FQYZArsenalWindow`（`508083`，extends `NewStyleFullPopUpWindow`） | 均从模式大厅 `FQYZHallView`（`331825`，extends `SgsFlatContainer`）进入：`generalBtn`（坐标 `1109,64`，`331850–331851` 打开将池）、`cardBtn`（`1265,64`，`331853–331854` 打开卡牌图鉴）、`wukuBtn`（`1462,64`，`331856–331858` 打开武库），见 `createChildren` `331830` | 这是 M1 Demo 已还原的芙琴益州子页，**不要**当作本轮四件套重复实现。 |

---

## 二、T2.1 图鉴（主口径 `NSGeneralWindow`）规格

### 2.1 列表数据来源与“是否 566 武将”

**数据管道（两套配置 + 一张灯表，不可混为一谈）：**

| 层 | 源码类与证据 | 职责与离线对应文件 |
|---|---|---|
| 武将图鉴/列表配置 | `GeneralConfiger`（`408427–408429`，`super("GameGeneralConfig_json")`）；`ParseConfig`（`408871–408915`）解析 `GeneralConf` 生成 `GeneralInfoVO`，解析 `GeneralLampConf` 生成一/二级灯（`ChildLampIDs` 按 `Order` 排序） | 离线 `data/datapack/config/app.config.dianjiang.json`：`GeneralConf` **2,749 行、55 列**。字段包括（共 55 个键）：`GeneralID, GeneralName, NamePrefix, BaseGeneralID, GeneralCountry, GeneralGender, GeneralSkillTechType, ExType, InGeneralExtType, LevelOneGeneralLampType, LevelTwoGeneralLampType, InGameModeType, MaxGrade, Star, NewStar, BAddUP, Searchkey, SkillDesc, GeneralIntroduction, GeneralSkillFAQ, GeneralStrategy, GeneralLabel, GetTitle, GetDesc, GetTips, PcGetJump, YDGetJump, GeneralItemId, SellTimeStartStr, PvName` 等（离线表无 `ShortName` 同名字段，`ShortName` 为 VO 侧映射/派生属性）。 |
| 武将牌/战斗基础属性与技能 | `GeneralCardConfiger`（`409025–409026` `super("GeneralCards_json")`，`409053–409057` 读 `e.Character`）；`GeneralCardVO`（`6230–6238`）映射 `CardID←CharacterId`、`CardName←Name`、`Country←country`、`hp/InitHP`、`Skills←Spell` | 离线 `data/datapack/config/app.config.character.json`：`Character` **2,760 行**，字段 `CharacterId, Name, country, gender, hp, InitHP, Spell, exType, Wake, zhulianbihe` 等。`GameGeneralManager.addGeneral`（`129153–129154`）用 `GetCardById` 回填并覆盖 `i.country = t.Country`、`generalClassName`、`generalSkillIds`、`painter`。 |
| 武将灯（一/二级分组） | 同上 `GeneralConfiger.ParseConfig` | 离线 `app.config.sgs_general_lamp_conf.json`：`GeneralLampConf` **103 行**，恰分为 **11 个一级灯行（`LampTwoTyp` 缺失或为 0）** 与 **92 个二级灯行（`LampTwoTyp` 非 0，92 行对应 92 个互不相同的值）**，`LampOneTyp` 也恰有 11 个不同数值。主要字段 `ConfId, LampOneTyp, LampTwoTyp, LampName, LampShortName, Order, Desc, ValidTimeStr` 等（VO 的 `Level` 由 getter 计算，`GeneralLampBaseVO` 5154–5172，`ParseConfig` 按 `1 == i.Level` / `2 == i.Level` 分池，见 `408891–408895`）。 |

**`GeneralInfoVO` 关键字段构成（`GeneralInfoVO.Init` `5373–5379`）：**
`id←GeneralID`、`BaseGeneralID`、`generalName←GeneralName`、`ShortName`、`country←GeneralCountry`（随后可能被 `addGeneral` 覆盖为 `Character.country`）、`gender←GeneralGender`、`skillTechType←GeneralSkillTechType`、`LevelOneGeneralLampType`、`LevelTwoGeneralLampType`、`maxGrade←MaxGrade`、`generalItemId`、`skillDescs←SkillDesc`、`searchkey←Searchkey`、`firstFilterType←InGameModeType`、`onLevelExtType←InGeneralExtType`、`star←NewStar`，另有 `GeneralLabel`、`PvName` 等。

**离线复算必须注意的枚举编码差异（已逐项实测映射覆盖率）：**
- 网页 TS 枚举运行时多为数值（如 `GameModeId.FIGURE_MODE = 1, HAPPY_MODE = 2, COUNTRY_MODE = 3` 写在 `154560` 的直接赋值里；`GeneralExtType.JIE = 3` 在 `154239`），运行时 VO 里存数值。注意枚举定义有两种写法：`e[e.X=N]="X"` 和 `ClassName.X = N`，正则抓映射时两种都要覆盖。
- 本地离线 `dianjiang.json`（源自手游/APK 拆表）大量枚举存的是**字符串**，且存在两套命名体系：
  1. **灯枚举同名可自动映射**：`LevelOneGeneralLampType` 的 `LOGLT...` 字符串（全表共 9 个不同值）与 `LevelTwoGeneralLampType` 的 `LTOGL...` 字符串（共 87 个不同值），用 `\[e\.(\w+)\s*=\s*(\d+)\]` 从 `main.pretty.js` 提取后 **9/9、87/87 全部唯一命中数值**（例如 `LOGLTBiaoZhun→1`、`LOGLTBaiChuan→10`，可与 `GeneralLampConf` 的数值 `LampOneTyp` 对上）。
  2. **手游前缀字符串在 JS 中无同名定义，需人工跨端映射**：`InGameModeType` 的值是 `"GGMTFigur"` / `"GGMTFun"` / `"GGMTCountry"`，`InGeneralExtType` 的值是 `"GETJie"`（94 行）/ `"GETBaiChuan"`（333 行）等 14 个 `GET...` 字符串，`ExType` 则是 `GCET...` 字符串（如 `"GCETAutoChess"` 503 行）。这些 `GGMT`/`GET`/`GCET` 标识符在 `main.pretty.js` 里**检索不到同名枚举**，不能直接正则映射成网页数值。离线复刻模式过滤时需显式维护跨端映射表（按语义核对：`GGMTFigur ↔ GameModeId.FIGURE_MODE(1)`、`GGMTFun ↔ HAPPY_MODE(2)`、`GGMTCountry ↔ COUNTRY_MODE(3)`；`GETJie ↔ 突破扩展类型 JIE`，并在产出表中同时保留原始字符串与映射后数值，注明这是跨端人工核对映射而非 JS 同名常量解析）。**绝不能拿字符串直接和数字 1/2/3 比较。**

**列表生成与过滤链路：**
1. `GameGeneralManager.ProduceGeneralBaseList`（`129006–129010`）遍历 `GeneralConfiger.GeneralCards` 调 `addGeneral`（`129145–129160`）：按服务器时间过滤 `SellTimeStartStr`（未到上架时间不进 `generalList` 字典）；给每项挂 `Character` 的势力/技能；对 `onLevelExtType != JIE && BAddUP` 且已到上架时间的项累加各模式计数和 `twoLampGeneralTotalCnt`。
2. 页签结构（`Init` `495574–495631` 及 `495615–495631`）：`tabGroup`（`NSGeneralTabPanelItem`，222×745，pos `(0,44)`）页签为 **“推荐武将”**（`NEW_STYLE_GENERAL_TIP_2`）、**“全部武将”**（`NEW_STYLE_GENERAL_TIP_1`）以及一级灯 `LampName` 页签；`viewStack.childList = [NSGeneralRecommenderView, NSGeneralCommonView, NSGeneralCountryView]`。`NSGeneralCommonView` 对应全部武将/灯视图，`getGeneralListByGameMode`（`129559–129575`）按模式 `firstFilterType`、非 `JIE`、国家/扩展过滤，并以 `S = BaseGeneralID || id` **按基础武将去重**；`GetGeneralsByModeTypeAndTwoLamp`（`129654–129668`）再按二级灯过滤（含基础武将灯回退）。

**是否 566：结论为「未确认为 566」，566 不是源码固定常量。**
- 离线 `GeneralConf` 原始行数 **2,749**；其中 `BaseGeneralID > 0` 为 **651 行**、`BAddUP == 'BOTYes'` 为 **899 行**、填写了 `SellTimeStartStr` 的为 **220 行**（部分为 `2077-11-26` 之类的远期占位）。
- 仅按“模式 1 或 2 + 非 JIE + `BaseGeneralID||id` 去重”纯离线筛选得到 **766**，不是 566；按二级灯归属收敛约 **651**；再计入 `BAddUP`、灯总计数规则与上架时间（以 2026-12-28 为基准的离线近似）做面板拼接，结果约 **650 项**，若只统计完全没有 `SellTimeStartStr` 的项则约 **460 项**。
- 因此列表数量是**随服务器时间、武将上架配置、玩家拥有态显示开关和模式选择动态变化**的结果。任何自然口径均未复现固定 566；M2 验收应校验“源码过滤规则与去重规则一致”，不要把 566 写成硬编码预期。

### 2.2 筛选、排序、分页

| 控件/方法 | 证据行号 | 行为与选项 |
|---|---|---|
| `modeComboBox` 模式选择 | `495581–495590` | 文案 **排位 / 身份 / 国战**（`NEW_STYLE_GENERAL_TIP_8/9/10`），默认 `selectedIndex=0`；模式常量见 `GameModeId`（`154560`），离线字符串对应 `GGMT...` 枚举。 |
| `haveRadio` 拥有状态 | `495575–495580` | 文案 **未拥有 / 已拥有**（`NEW_STYLE_GENERAL_TIP_3/4`），对应值 `0 / 1`；在 `filterGenerals` 与 `IsForeverSelf` 比较（是否永久拥有，含经典武将拥有态）。 |
| `unTupoCheckBox` / `newCheckBox` | `495590` 起 | **未突破**（`NEW_STYLE_GENERAL_TIP_5`）；**新获得**（`GENERAL_SKIN_TIP_3` = “新获得”，基于 `CreatedTime` 与 `Global.NewItemKeepDuration` 的本地记录判断，见 `129133–129144`）。 |
| `searchView` / `filterBtn` | `searchView` pos `(1345,68)`；`filterBtn` pos `(382,67)`，回调 `495702–495703` | 搜索框 + 高级筛选按钮，点击打开 `GameGeneralFilterWindow`。 |
| `filterGenerals` 过滤维度 | `NSGeneralBaseView` `496094–496130` | 支持：①文本（`searchkey`、`generalName`、`GeneralFullNameText` 子串或技能名精确匹配）；②新获得；③性别（`FILTER_TYPE_1`）；④未突破；⑤是否拥有（`haveValue`）；⑥势力（`FILTER_TYPE_2`）；⑦等阶（`FILTER_TYPE_5`）；⑧星级（`FILTER_TYPE_3`）；⑨技能标签位掩码 `skillTechType`（`FILTER_TYPE_4`）。 |
| 排序与分组展示 | `NSGeneralCommonView` `547633–547682` | **没有用户可选的排序下拉或升/降序按钮**（`filterGenerals` 内无 `.sort` 调用）。二级灯先过滤 `TotalGeneralCnt>0` 再按 `Order` 排序，每个二级灯生成一个 `NSGeneralPanelView` 纵向拼接；面板标题形如 `LampName CurOpen/Total`。同灯内部沿用 `generalList` 的基础配置顺序。 |
| 分页方式 | `NSGeneralBaseView.Init` `496025–496028`；`NSGeneralCommonView` `547670–547681` | **没有页码/页签式数字分页**。结构为主滚动 `SgsPanel`（1296×684）纵向滚动浏览各灯分组 + 右侧二级灯快捷索引面板（`SgsFlatPanel`，宽 69），点击右侧灯项滚动定位到对应分组（不是翻页）。 |
| 底部其它入口 | `495593–495600` 等 | 名将堂/将印（`GeneralGradation` 系统开放控制）、限免、收集任务 `CollectTaskWindow`（`TCT_GENERAL`）、招募/天牢等按钮；属于周边功能，M2 首版可只做显隐占位，不纳入核心图鉴闭环。 |

### 2.3 详情页内容

- 类：**`NewStyleGameGeneralInfoWindow`**（`498076`）→ `NewStyleFullPopUpWindow` → … → `Laya.Sprite`。
- 打开点：列表项链路 `NSGeneralPanelItemUI`（`495862–495881`）→ `NSGeneralItemUI`（`496009` 行 `GetWindow("NewStyleGameGeneralInfoWindow").Show(this.generalInfo, ...)`）；皮肤详情也有跳转按钮（`492051–492062`）。
- 布局与内容：
  - 左侧/上方大形象 `generalSkinAvatar`（`NewStyleBaseGeneralInfoView`，`498092`）：展示当前皮肤大形象；点击头像 `onAvatarClick`（`498258–498260`）打开 `NSGeneralSkinInfoWindow` 预览皮肤。
  - 三个子视图（`498095`）：`viewStack.childList = [NewStyleGeneralInfoSkillView, NewStyleGeneralInfoStoryView, NewStyleGeneralInfoSoundView]`，分别对应**技能说明、武将生平/故事、配音/语音试听**三个子页（标签文案由对应子视图内部 words 给出，这里确认的是子视图类职责）。
  - 经典/突破切换：`btnJieBiaoSwitch`（`498103–498106`），以及设默认显示经典/突破按钮（`498114–498127`）。
  - 外围操作：武将攻略 `GeneralGongLueWindow`（`498244`）、练习模式（`498247–498249`）、PV 视频播放（`498263`，资源名 `PvName`）、升阶/突破/购买类按钮（`498213–498237`、`498290`、`498297`）。离线 Demo 中升阶/购买/突破涉服务端协议，建议 M2 仅做界面状态展示或显式标注“未接服务端”。

### 2.4 所需资源（立绘 PNG、武将 JSON 路径）

| 资源类别 | URL 模板 / 本地路径 | 证据与清单规模 |
|---|---|---|
| 默认/当前皮肤 `Resource` 来源 | 当前 `SkinItemID` 对应皮肤对象的 `Resource`（`SkinResource` getter `128332–128334`）；无已设皮肤时 `GetGeneralDefaultSkin`（`128327–128330`；实现体 `123972–123979`：优先 `IsUsed` 皮肤，否则经典皮肤 `IsClassical`） | 皮肤基础记录 `Resource` 在 `SkinConf`（`app.config.skin.json`） |
| 圆形/方头像 | `res/assets/runtime/general/head/${Resource}.png` | 模板 `19212` 等；`version.json` 该前缀共 **880** 个 PNG |
| 窗口半身立绘 | `res/assets/runtime/general/window/${Resource}.png` | 模板 `141156` 等；该前缀共 **844** 个 PNG |
| 详情大立绘（静态） | `res/assets/runtime/general/big/static/${Resource}.png` | 模板 `141155` / `36574`、加载器 `298708`；该前缀共 **983** 个 PNG |
| 详情动态形象 | `res/assets/runtime/general/big/dynamic/${Resource}/`（下含背景与人物骨骼/图集文件） | 动态目录加载 `298726–298740`；整个前缀在 `version.json` 共 **4,320** 个文件（400 个一级资源子目录） |
| 武将 JSON（离线可直接用） | `data/datapack/config/app.config.dianjiang.json`（`GeneralConf`）<br>`data/datapack/config/app.config.character.json`（`Character`）<br>`data/datapack/config/app.config.sgs_general_lamp_conf.json`（`GeneralLampConf`） | 对应运行时逻辑配置包名 `GameGeneralConfig_json`（内含 `GeneralConf` + `GeneralLampConf`）与 `GeneralCards_json`（内含 `Character`）。注意：`default.res.json` 声明的 `config/GameGeneralConfig.json` 等 URL 在网页 CDN 根路径及 `res/config/` 下直连均实测 **404**（线上配置经 `ClientConfig`/`StaticRoot` 或配置哈希机制寻址），**离线实现应以本地已拆出的三张表为准**；网页原版合并 JSON 的当前线上可下载地址为**未确认**。 |
| 窗口 UI 资源组 | `default.res.json` group `NSGeneralWindow`：`newStyleRankWinBg`（`assets/newStyleWindow/rank/newStyleRankWinBg.png`）、`generalWindow_atlas`（`assets/newStyleWindow/generalWindow/generalWindow.atlas`，配套 `generalWindow.png`）、`card_atlas`（`assets/cards/normal/card.atlas` + `card.png`）、`cardBack_atlas`（`cardBack.atlas` + `cardBack.png`） | CDN 键形如 `res/assets/...`，以 `version.json` 键与 CRC32 为准。 |

---

## 三、T2.2 收藏册（`NSSkinCollectWindow`）规格

### 3.1 条目来源与数据结构

- 窗口初始化 `Init`（`491451–491463`）：背景 `generalSkinCollectBg` + 背景骨骼特效；三个页签数据为 `{value, skinList}`，**页签文字是贴图不是文本 Label**：
  - `SkinSuitType.SSTTreasure`，贴图 `generalSkinCollectTab_zhengpin_*`（对应臻品视图）；
  - `SkinSuitType.SSTBiography`，贴图 `generalSkinCollectTab_jizhuan_*`（对应集传视图）；
  - `SkinSuitType.SSTStory`，贴图 `generalSkinCollectTab_stroy_*`（源码拼写就是 `stroy`，对应故事视图）。
  - `viewStack.childList = [NSSkinCollectZhenPinView, NSSkinCollectJiZhuanView, NSSKinCollectStoryView]`，位置 `(402,0)`。**注意大小写不规则**：故事视图类名是 `NSSKinCollectStoryView`（大写 K 后小写 in 的位置为 `NSSKin`），不要拼成 `NSSkin...` 或 `NSSKinCollectZhenPinView` 导致查不到。

- 配置类 `GeneralSkinSuitConfiger`（`407867` extends `ConfigerBase`，配置键 `"GeneralSkinSuitConfig_json"`），`ParseConfig`（`407955–407966`）装载：

| 表 | 本地文件 | 行数与作用 |
|---|---|---|
| `SkinSuitConf` | `data/datapack/config/app.config.skin_suit.json` | **80 行**（80 个套装）。字段：`SuitID, SkinSuitName, SkinSuitType, SkinSuitStoryID, SkinSuitSortID, SkinItem[{GeneralID, SkinItemID}], SkinSuitMax, DynamicSkinSuitMax, SkinSuitTaskID, DynamicSkinSuitTaskID, SkinSuitDressID, DynamicSkinSuitDressID, Resource, SpineRes, FullSpineRes, VideoID, Startime, ValidTime, OfficialRankScore, IsCommon` 等。样例“逐鹿天下”含 9 个 `SkinItem`。 |
| `SkinSuitStoryConf` | `data/datapack/config_tables/app.config.skin_suit.json` 内的并列键 `SkinSuitStoryConf` | **8 行**（8 个故事分组）。字段 `StoryID, TypeName, StoryPos, MobilePointPos` 等；按 `StoryID` 入 `skinStoryDic`。 |
| `SkinSuitPosConf` | `data/datapack/config/app.config.sgs_client_skin_suit_pos_conf.json` | **766 行**。字段 `SuitID, SkinID, PosX, PosY, Zorder`（及移动端 `MPosX/MPosY/MZorder`）；通过 `SetGroupInfo`（`123381–123384`）写入套装 `SkinGroupDic`（键为 `SkinID`）。 |

- 类型分流（`407955–407966`）：`SSTStory` 按 `SkinSuitStoryID` 进 `skinSuitsByStoryDic`；`SSTBiography` 进 `biographySkinSuits`；其余（含 `SSTTreasure`）进 `treasureSkinSuits`。

### 3.2 展示形式、解锁/进度条件与奖励

| 页签/视图 | 数据来源与过滤排序 | 展示与交互 | 证据行号 |
|---|---|---|---|
| 臻品 `NSSkinCollectZhenPinView`（`546067`） | `TreasureSkinSuits`；按 `StartTimeStamp <= 服务端当前时间` 过滤（`StartTimeStamp` 由 `Startime` 字符串解析，`123428–123430`），按 `SkinSuitSortID` 升序 | 套装卡片网格；点击打开 `NSSkinCollectSuitInfoWindow` | 过滤排序与点击 `546078–546084` |
| 集传 `NSSkinCollectJiZhuanView`（`491579`） | `BiographySkinSuits`，同上按时间过滤、`SkinSuitSortID` 排序 | 4 列 `TileLayout` 的 `SgsFlatPanel`（1146×641，pos `(0,120)`）；点击开套装详情；有左/右翻页按钮 `onPreBtnClick`/`onNextBtnClick` | `491595–491606` |
| 故事 `NSSKinCollectStoryView`（`546123`） | `SkinStoryDic`（8 个故事组） | 画布按绝对坐标摆放 `NSSkinCollectStoryItemUI`（尺寸 185×190，位置 `StoryPos[0]-402, StoryPos[1]`），图标 `res/assets/runtime/window/skinCollect/80x80/{StoryID}.png`（`297249–297252`），名称 `TypeName`，带进度文字、红点与新标记；点击开 `NSSkinCollectStoryDetailWindow`（左侧故事 tab + 右侧套装网格，`491135–491155`） | `546131–546137`、`297239–297252` |

**“解锁条件”分层说明（源码里条目解锁与奖励解锁是两回事）：**
1. **套装可见性**：没有单独“解锁开关”；可见性由类型分流（`treasureSkinSuits`/`biographySkinSuits`）+ `Startime` 上架时间过滤决定。
2. **套装内参与进度统计的皮肤范围（`GeneralSkinSuitVO.SkinVOs`，`123369–123376`）**：遍历 `SkinItem`，取 `GetSkinByItemId(SkinItemID)`（注意：字段名叫 `SkinItemID`，这里传入的函数是**按道具 ItemID 查皮肤** `GetSkinByItemId`），要求关联武将 `generalInfo` 存在且 `!isRelation`（排除纯动态关联项，静态本体参与）且 `!IsLimit` 且 `IsSellTime`（已到上架销售时间）。`TotalSkinItemIDs`（`123410–123415`）会额外把关联动态皮肤 `RelationSkinItemID` 一并计入。
3. **收集进度 `Progress`（`123394–123415`）**：
   - `CurValue` = 集合中 `HasForever` 为真的皮肤数；`HasForever` 定义（`124762–124764`）为 **`ItemNum > 0 && ExpireTime <= 0`**（永久拥有且未过期，即来自服务端/背包的道具数量数据）。
   - `MaxValue` = `SkinSuitMax`；同时统计动态皮肤 `IsDynamic` 数量得到 `DynamicCurValue/DynamicMaxValue`。
   - `IsCollectComplete`（`123397–123400`）为 `CurValue >= MaxValue`；`Filled`（`123445–123446`）为 `SkinVOs.length == SkinSuitMax && SkinGroupDic.count > 0`（决定是否显示“查看海报”按钮）。
4. **奖励解锁**：套装携带 `SkinSuitTaskID` / `DynamicSkinSuitTaskID`（任务 ID 列表）。`BHaveCanReceivedItem`（`123417–123427`）和 `GeneralSkinManager.onSuitTaskCanAwardCountChange`（`123833–123841`）从任务管理器查 `TaskItem` 的 **`CanGetReward`** 状态（后者还匹配 `FirstCondtion.ParamList.x == SuitID` 来定位 `SuitID`）。**任务内部精确的完成条件表达式（收集几件/哪些皮肤、动态皮肤要求几件）由服务端任务配置与 `FirstCondtion` 下发决定，本地 80 行套装表本身不包含完整条件公式——此细节标为「未确认/需运行时任务数据」**。

### 3.3 与皮肤的关系、套装详情与所需资源

- 与皮肤的关系：套装是**皮肤集合 + 收集进度 + 组合海报展示 + 任务奖励**的聚合层。`SkinItem` 引用皮肤道具，`SkinGroupDic`（来自 766 行 `SkinSuitPosConf`）给出每款皮肤在套装海报中的 `(PosX, PosY, Zorder)` 摆位；套装还有 `OfficialRankScore`（官阶帅点加成展示）、`SkinSuitDressID/DynamicSkinSuitDressID`（专属显示装扮关联）与 `SpineRes/FullSpineRes`。
- 套装详情 `NSSkinCollectSuitInfoWindow`（`491041` extends `NewStyleFullPopUpWindow`）：
  - 资源组 `generalSkinCollect`；背景 `generalSkinCollectBg` + 特效；`panel` 为 `SgsFlatPanel(NSSkinCollectSuitInfoItemUI, 6, 3)`，`TileLayout` 1387×592 at `(102,152)`，每个 item 223×252（`491117–491123`），内部直接复用**皮肤列表项组件 `NSGeneralSkinFlatItem`** 展示每款皮肤（未拥有置灰、显示动态/品质角标等，见 `297120–297235`）。
  - `updateUI`（`491069`）：显示 `SkinSuitName`、`已拥有:{CurValue}/{MaxValue}`（`NSSKIN_COLLECT_SUIT_INFO_WINDOW_TIP_3`）、帅点 `OfficialRankScore`；`lookBtn`（文案“查看海报”）仅 `Filled` 时可见，点击打开 `GeneralSkinGroupMaxWindow`（`491075–491077`）看整幅拼贴海报；`rewardBtn`（文案“进度奖励”）在 `491078–491090` 按 `suitVo.IsCommon` 分流到 `NSSkinCollectRewardWindow`（`491311`）或 `NSSkinCollectBattleRewardWindow`（`491368`）。当任务列表里查不到对应 `SkinSuitTaskID` 任务项时，提示 `GENERAL_SKIN_STORY_TIP_2` 不进入领奖页。
- 所需资源：
  - 套装/故事图片目录：`res/assets/runtime/window/skinCollect/`（`version.json` 该前缀共 **756** 个文件，其中 `groupRightSkin` 561、`group` 117、`treasureSkin` 21、`80x80` 19、`storyDetailTab` 16、`skinSuitSk` 8 等）；套装小图标模板 `80x80/{Resource}.png`（`123442–123444`）、故事页签 `storyDetailTab/{StoryID}_normal|over.png`（`491142–491147`）。
  - `default.res.json` 资源组 `generalSkinCollect`（8 个键）：`NSGeneralSkinWindow`（逻辑名省略 `_atlas` 后缀，解析时回退到 `NSGeneralSkinWindow_atlas` → `generalSkinWindow.atlas` + `generalSkinWindow.png`）、`generalSkinCollect_atlas`（+ `generalSkinCollect.png`）、`generalSkinCollectBg.png`、以及 5 个 `.sk` 背景/选中特效（`SF_pifuce_eff_beijing`、`xuanzhong`、`jiqi`、`zhenpin1`、`lunpan`，各带同名 `.png`）。
  - **重要大小写坑（已实测）**：源码部分字符串把目录写成 `res/assets/animate/generalSKin/...`（大写 K），该 URL 实测 **404**；CDN 和 `version.json` 的真实路径是 **`res/assets/animate/generalSkin/`（小写 k）**，实测 HTTP 200。拉资源一律以 `default.res.json` 的 `url` 或 `version.json` 的 key 为准。
  - **图集缺清单坑（已实测）**：`generalSkinImage.atlas` 的 `meta.image` 指向同目录 `generalSkinImage.png`，该 PNG 在 CDN 上存在（663,094 B，实测 CRC32 `c1b5a877`），但**没有登记在 `version.json`**！若只按 `version.json` 键下载会漏掉这张图集贴图，外包清单已专门处理（见 `m2_data_needs.md`）。

---

## 四、T2.3 设置（`NSUserSettingWindow`）全部设置项与存储位置

### 4.1 存储通道总览（先搞清三种落点）

| 通道 | 实现与证据 | 特点 |
|---|---|---|
| 服务端用户设置（主通道） | 发送协议 **`CMSG_CREQSETCHANGE`**，对应 `UserData.Self.Sets`；系统页统一保存 `Save()`（`242121–242149`）、音量保存 `VolumeSave()`（`242106–242119`，外层 `NSUserSettingSystemView.Clear` 在 `452803` 调用） | 跨设备跟随账号；改本地 Demo 无服务器时无法走通回包，M2 离线版需映射为本地持久化并注明差异。 |
| 带 ClientId 前缀的本地存储 | `StorageUtils.addString/addBoolean`（`10791–10802`）走 `Laya.LocalStorage`，键带 `ClientId` 前缀 | 账号隔离的本地浏览器存储。 |
| 直接操作 `window.localStorage`（无 ClientId 前缀） | `StorageUtils.AddWindowStorage` / `GetWindowStorage`（`10809–10815`）；另有 `LocalStorageManager`（`114188` 起，`SetLocalValue` `114192`） | 浏览器级全局本地键，不随账号切换隔离。 |

窗口属性：`modal = true`、`resName = "newStyleUserSetting"`（`452710–452711`）。固定页签（`initUI` `452716–452738`）：**系统、技能、定制**；条件页签：`BindPhoneManager.BindEnable` 为真时加**绑定**；渠道属于 `Global.BindWeChatChanels` 时加**公众号**与**小杀酒社**。

### 4.2 「系统」页（`NSUserSettingSystemView` `452771–452805` + 内容 `NSUserSettingSystemContentView` `241909–242169`）

| 类别 | 设置项（label 词值已核实的写中文） | 控件/值字段 | 存储位置与键/协议字段 | 生效方式 |
|---|---|---|---|---|
| 音频 | 总音量、音乐音量、音效音量、配音音量（各带静音勾选） | `volumeSlider` / `musicSlider` / `soundEffectSlider` / `dubSlider` | 拖动即时 `SgsSoundManager.UpdateSoundVolume`（`242061–242083`）试听；保存时经 `VolumeSave()` 发 `CMSG_CREQSETCHANGE`（**服务端**） | 即时预览，保存/关闭窗口写服务端 |
| 音频 | 对局背景音乐、大厅背景音乐（下拉曲目） | `gameMusicComboBox`（`BgmInList`）、`outsiderMusicComboBox`（`BgmOutList`，调试大厅隐藏） | 服务端 `BGMType` / `outBGMType`（`Save()` 242121–242149） | 保存后生效 |
| 音频 | 配音风格（经典音效 / 高品质音效） | `dubbingStyleType` | 服务端 `dubbingStyleType`；`GeneralSkinSkillDialogVO.GetSoundName`（`123507–123510`）据此选 `Effect` 数组 `t[1]`（经典）或 `t[0]`（高品质） | 保存后影响后续语音选取 |
| 画面/窗口 | 游戏窗口：**自动适配 / 标准尺寸** | `screenType` | 服务端 `screenType`（移动端固定自动适配并禁用，`242093`） | 保存后生效；属窗口尺寸适配，非 GPU 画质档 |
| 画面/特效 | 关闭部分游戏内动画特效 | `specialEffectsSwitch` | 服务端 `specialEffectsSwitch`（`Save()`） | 保存后生效 |
| 画面/模型 | **开启将灵模型抗锯齿** | `openAntialiasCheckBox`；常量 `"1"`/`"0"`（`NSUserSettingWindow.USER_OPEN_ANTIALIAS/USER_CLOSE_ANTIALIAS`，`452762`） | **本地 `window.localStorage`**，键 `UserOpenAntialias`（`AddWindowStorage`，`242151–242156`） | **重登/重连生效**：`checkAntialiasChange` 弹确认（`User_Set_Tip53/54` 均注明“重登生效”，确定后 `GameContext.RefreshReconnect` 自动重登） |
| 将灵/摆件 | 牌局内不显示将灵 | Save 字段 `generalSpriteViewSetType`（回读字段 `newGeneralSpriteViewSetType`） | 服务端 `CMSG_CREQSETCHANGE` | 保存后生效 |
| 将灵/摆件 | 显示送花特效 | `flowerEffectCheckBox` | 服务端 `showFlowerEffect`（`SwitchType.STOpen/STClose`，`242147`） | 保存后生效 |
| 布局 | 欢乐座位布局：新版 / 旧版；手牌区布局：新版 / 旧版 | 座位布局类型、手牌区布局类型 | 服务端（`gameTableSetTyp` / `handCardAreaLayoutType` 对应保存字段，见 `242121–242149`） | 保存后生效 |
| 自走棋/提示 | 武将技能发动时显示技能名（自走棋设置） | `chessSet.OpenChessSkillWord` | 服务端（`Save()` 内自走棋字段） | 保存后生效 |
| 快捷气泡 | **快捷气泡**（副标题 **2v2模式局内触发快捷气泡**，`User_Set_Tip80/81` 实测词值） | `smartBubbleSwitch` | 服务端 `openSmartBubbleSet`（`242148`） | 保存后生效 |
| 社交/隐私 | 好友设置、旁观设置、邀请设置、隐私设置（对局记录/详情可见性） | `friendValidateType`、`observeType`、`inviteType`、`gameRecordsPrivacyTyp`（`privacyGameBox`） | 全部服务端 `CMSG_CREQSETCHANGE` | 保存后生效 |
| 提示/社交 | 房间同 IP 提示 | `ipHint` | 服务端 | 保存后生效 |
| 社交 | 屏蔽陌生人消息 | `blockStrangeMessageBox` | **本地 `StorageUtils.addBoolean("BlockStrangeMsg", !selected)`**（`242149`，带 ClientId 前缀的 `Laya.LocalStorage`） | 本地即时写入 |
| 队友协作 | 队友查看手牌（仅欢乐成双 2v2） | `viewTeamMateCardBox` 对应勾选 | 调 `RoomControler.Set2v2LookHandCards`（`242053–242055`）；**具体协议号与底层持久化介质未展开确认** | 立即调用接口 |
| 网络/加速 | 海外用户专属高延迟游戏加速 | `highDelayCheckBox` | **本地 `window.localStorage`**：`UseOverseasServer`（`"1"/"0"`）、`SwitchServerReLogin="1"` 及重连信息缓存（`242026–242041`） | 确认后改 URL 参数 `is_overseas=1` 并 **`location.reload()` 整页刷新**（网页端机制） |
| 账号/操作按钮 | **切换账号**（非 QQ 渠道显示）、**保存设置**、**复制 UID** | 底部按钮（`452776–452778`） | `onSave`（`452780–452781`）调 `contentView.Save()`；切换账号调 `GameContext.ConfirmLogout`；复制 UID 读当前账号 `ClientId` | 保存/重登/剪贴板 |

### 4.3 「技能」页（`NSUserSettingSkillContentView` `241815–241903`）

| 设置项 | 选项/控件 | 存储位置与字段 | 证据 |
|---|---|---|---|
| 技能描述模式 | 专业版描述（`SDTComplete`）/ 通俗版描述（`SDTSimple`） | **服务端** `skillDescribeType`（随 `CMSG_CREQSETCHANGE` 提交，`241890–241895`） | `241815–241895` |
| 技能发动方式 | “全部手动发动” / “全部自动发动”批量按钮 + 固定 **`SkillIds` 数组共 25 个技能**的逐个手动/自动（`SSTManual` / `SSTAuto`）开关 | **服务端** `skillSetType = SSTSet` 与 `autoSkills` 列表 | `241890–241903`；25 个技能常量依次为 `GUANXING, JIZHI, XIAOJI, JIANXIONG, TIANDU, YIJI, YINGZHI, LIANYING, KEJI, BIYUE, XINGSHANG, TUNTIAN, MMTUNTIAN, JiAng_SHAN, XinSheng_SHAN, SHENXIAN_ONLINE, QILUAN_ONLINE, SHANGSHI, XINMIJI_ERJIANG, QUANJI_ERJIANG, JINGCE_SANJIANG, JIANYING_SIJIANG, MINGZHE, YAJIAO_JIEXIANTUPO, XUNXUN_JIEXIANTUPO` |
| 开启判定弹窗 | 勾选开关（源码 getter 默认逻辑：本地值为空/缺省或 `"true"` 时视为开启，`114322–114325`） | **本地 `LocalStorageManager`**，键 `LOCAL_OPEN_JUDGE_POPWINDOW`（`241891` 写入，常量定义 `114328`） | `114188–114325`、`241891` |
| 开启智能助手 | 勾选开关 | **本地 `LocalStorageManager.SetNeedAiHelp`**，键 `LOCAL_KEY_AI_HELP`，写字符串 `"1"` / `"0"` | `114211–114213`、`114328` |

### 4.4 「定制」「绑定」「公众号/小杀酒社」页

- **定制页 `NSUserSettingCustomContentView`（`242227–242364`）**：
  - 龙框定制：仅 `ChannelUtils.IsYJCM` 渠道显示，4 个龙框项（`User_Set_Tip78` = “龙框定制”）。
  - 牌面定制（特权卡/特殊卡牌面选项）、卡牌动画定制、命中定制（`killHitEffectItemID`）。
  - 手牌定制（`User_Set_Tip82` = “手牌定制”）：**默认手牌**（`HCCDefault`）/ **猪猪侠手牌**（`HCCZhuZhuXia`，后者需拥有 `Global.CollabSkinUnlockHandCardItemID` 道具）。
  - 存储与限制：统一 `reqSetChange`（`242318–242321`）**立即发 `CMSG_CREQSETCHANGE`（服务端）**，不走系统页的“保存按钮统一提交”；**对局中禁止修改**（提示 `NSUSER_SETTING_TIP24` = “牌局内无法修改，请游戏结束后修改”）；成功后调用 `CardUtils.SwitchCardRes()`（`242327`）切换牌面资源。
- **绑定页 `NSUserSettingBindPhoneView`（`452828–452914`）**：手机号、图形/短信验证码、获取/重发验证码（`BindPhoneManager.ReqGetVerifyCode`）、确认绑定（`confirmHandler` `452904` 起）、更换手机号、已绑定状态展示（换绑冷却 31 天逻辑见 `452865` 一带）、绑定奖励图标展示。走绑定服务接口/服务端，不是本地存储；解密出的线上 `ClientConf` 中 `PhoneBindUrl` 为 `https://sgsbind.sanguosha.com/`。
- **公众号 / 小杀酒社页**：`NSUserSettingOfficalAccount`（`452806–452822`）主体是 `bgImg` 图片与点击回调 `onBgClick`（`452816`）；`onBgClick` 最终跳转的外部动作**未展开确认**。小杀酒社页继承 `NSUserSettingOfficalAccount`。

### 4.5 有无帧率或画质相关项？

- **帧率项：没有。** 全 JS 未发现 `setFrameRate` 或任何帧率选项；`fps` 字符串只出现在性能统计/上报类代码（`112308–112380`）。
- **画质相关项仅有间接开关，没有“高/中/低画质”档位**：
  1. “游戏窗口（自动适配/标准尺寸）”——是窗口尺寸模式（服务端 `screenType`）；
  2. “关闭部分游戏内动画特效”——削减部分对局动画特效（服务端 `specialEffectsSwitch`）；
  3. “开启将灵模型抗锯齿”——将灵模型抗锯齿（本地 `UserOpenAntialias`，重登/重连生效）；
  4. “经典音效/高品质音效”属于音频配音风格，不是画面画质。

---

## 五、T2.4 皮肤/换装（`NSGeneralSkinWindow`）规格

### 5.1 皮肤列表来源、过滤与展示

**基础皮肤池三表合一（不是只读 `skin.json`）：**
1. **皮肤道具表 `ItemConf`**：`ItemConfiger`（`406652–406654`，键 `"GameItemConfig_json"`），`GeneralSkinManager.ProduceSkinBaseList`（`124122–124139`）取 `GetItemListByType(ItemType.SKIN_ITEM)`。本地 `app.config.GameItemConfig.json` 共 **32,062 行**，其中离线 `ItemType == 5`（即皮肤道具，与 `GeneralSkinBaseVO` 默认 `this.ItemType = 5` `124734` 一致）有 **5,810 项**，按 `SkinID` 关联 `SkinConf` 命中 **5,809 项**（唯一未命中的道具是 `ItemID=71020301`，无对应 `SkinConf`，外包清单中需显式列入差异表）。
2. **皮肤配置表 `SkinConf`**：`GeneralSkinInfoConfiger`（`407967–407969`，键 `"GeneralSkinInfo_json"`），`ParseConfig`（`408194–408244`）读取 `SkinConf`（入 `skinInfoDic`）、`SkinSpineConf`、`ClientAwakeSkin`、`DialogConf`、`SkinSystemRecommendConf`、`SkinTimeLimitFreeActivityConf`、`SkinCommentConf`、`SkinDescConf`、`SkinColorful`。本地 `app.config.skin.json` 为 `SkinConf` **5,435 行**（非 `IsLimit` 皮肤道具对应唯一 `SkinID` 也是 **5,433** 个），字段包括 `SkinID, ItemName, Resource, BigResource, Desc, GetDesc, GetTitle, GetJumps, Painter, SkinGradeType, RelationGeneralID, Searchkey, HasDescAudio, IsBanner, PvName, ShowFrame, DynamicStandbySkel, ManyPeopleResource` 等 29 列；`app.config.skinEx.json` 为空表（0 行）。
3. **服务端/背包拥有数据**：填充 `GeneralSkinBaseVO` 的 `ItemNum`、`ExpireTime`、`isUsed`、`UseDynamic`、`UnlockedForms`、`SelectedForm` 等（字段清单见构造器 `124734`；`HasForever` `124762`、`HasTimeLimit` `124765`、`IsUsed` `124745–124755`）。`ItemNum/IsUsed` 由 `GameItemManager` 道具数据和武将道具 `GeneralSkinID` 决定。纯离线 Demo 没有服务端背包，需用本地模拟拥有集替代。

**`skinCollectList` 与 UI 过滤：**
- `initSkinCollectList`（`124209–124228`）：按关联武将 `skinByGeneralIdDic` 遍历，要求武将 `e && !e.BaseGeneralID && e.exType`，并通过 `GetRelevanceGeneralList` 把关联武将的皮肤 ID 合并进同一组；加入列表的皮肤条件为 **`!s.isRelation && !s.IsLimit && s.CheckSellTime(当前时间)`**（即：纯动态关联道具、限时/特殊 `IsLimit` 标记道具、未上架项不单独作为行项，而是由静态本体或升级关联关系承载）；随后按 `skinCollectSort`（`124329–124330`）排序：先 `generalInfo.id` 升序，再按品质（`SUTRA` 特殊处理）与 `SkinGradeSortType`。
- `NSGeneralSkinListView`（`490672` extends `ViewStackBase`）控件（`Init` `490677–490683`）与过滤（`updateSkinDataAndShow` `490708–490736` → `GeneralSkinManager.GetSkinCollectList` `124151–124208`）：

| 筛选项 | 控件与标签 | 过滤实现要点 |
|---|---|---|
| 二级灯索引 | 右侧 `lampPanel`（宽 69），`Lamps` setter `490685–490697` | 过滤 `GetTwoLevelLampVOByID(e).TotalGeneralCnt > 0`，按 `Order` 排序；点击右侧灯项是 `scrollTo` **滚动定位**（`490796–490812`），不是翻页。 |
| 拥有状态单选 | `haveRadio`（`NeedCancel = true`，可取消选择），选项 **未拥有（value 0）/ 已拥有（value 1）** | `490718–490719` 传参 + `124157–124160` 判断：`bOnlyShowNotHave`（value 0）时跳过已拥有；`bShowNotHave`（value 1）时跳过未拥有；**未选中任何单选项时两者都显示**。经典皮肤拥有态看是否永久拥有该武将（`IsHasForeverGeneralById`，`124156`）。 |
| 动态勾选 | `dynamicBox`，label `words.Item_Grade_Dynamic` = **“动态”** | `isDynamic` 过滤 `isUpgradeRelation`（存在动态升级关系，`124167`）。 |
| 新获得勾选 | `newGetBox`，label `GENERAL_SKIN_TIP_3` = **“新获得”** | 过滤 `skinBaseVO.IsNewGet`；`LocalNewGetSkins` 控制新获得角标/特效 `SF_wujiang_eff_xinhuode.sk`（`490814–490826`）。 |
| 搜索框 | `searchView`（maxChars **10**） | `skinBaseVO.Searchkey.indexOf(searchkey) >= 0`（`124205`）。 |
| 高级筛选弹窗 | `filterBtn` → `NSGeneralSkinFilterWindow`（`490770–490774`） | 传递维度：`quality` 品质（`SkinGradeType`）、`compose` 合成/兑换方式（朱砂合成 `isCompose`、积分兑换 `isExchangeScore`、其他）、`dynamic` 动态升级来源（朱砂升级/积分升级）、`feature` 特性（动态/未动态需已永久拥有 `s`、无编号皮肤 `CheckCanGetCode` 等）、`gender` 性别（武将性别）、`multiForm` 多形态（`FORM_ZHIZHEN` 觉醒形态列表长度 >1、`FORM_COLORFUL` 炫彩皮肤，`124197–124203`）。 |
| 国战专属开关 | `IsCountryWar`（`490702–490703`） | `firstFilterType` 仅含国战模式且无二级灯的武将（`124167`）。 |

- 展示与分组（`490725–490752`）：`GetSkinCollectList` 返回结果先按连续相同 `generalInfo.id` 归成子数组（即**一个武将的各款皮肤放在一行面板 `NSGeneralSkinPanelView` 内**，一行对应一个武将的多皮肤横排），外层面板按二级灯分组纵向堆叠进 `skinPanel`；没有数字分页。空结果显示 `暂无满足条件的皮肤~`（`NEW_STYLE_GENERAL_SKIN_TIP_4`）。
- 单个皮肤卡片 `NSGeneralSkinFlatItem`（`297120`）：
  - 显示 `GeneralSkinAvatar` 皮肤形象（默认 `isSeat=true` → 加载座位静态缩略图，见 5.3）、品质角标 `GeneralSkinGradeFlag`、势力/等阶图标、动态角标、经典/默认角标、皮肤名（`SkinName` getter `124759–124760`：取 `ItemName` 在 `*` 前的部分，如“经典形象*刘备”→“经典形象”；若 `ItemName` 无 `*` 或首段为空注意源码边界行为）及数量/剩余天数/`未拥有`文字；未拥有非经典皮肤显示灰滤镜和悬浮按钮（朱砂合成 / 积分兑换 / 开启皮肤 / 获取途径，文案词值均已核实，`297194–297199`）。
  - 点击 `onSkinClick`（`297163–297165`）打开 **`NSGeneralSkinInfoWindow`**。
- 顶部左侧页签（`Init` `490480–490498`）：推荐皮肤（`GeneralSkinRecommender.GetInstance().GetSkins()` 有数据时插入，推荐分“系统推荐/配置推荐”两组）、“全部皮肤”（`NEW_STYLE_GENERAL_SKIN_TIP_1`）以及 `OneTotalGenealCnt > 0` 的一级灯 `LampName` 页签；`viewStack.childList = [NSGeneralSkinRecomendView, NSGeneralSkinListView]`。
- 底部 5 个功能按钮（`490497–490519`）：**分解**（`NSGeneralSkinDecomposeWindow`）、**收藏任务**（`CollectTaskWindow`，`TCT_SKIN`）、**拍卖**（`AuctionWindow`）、**皮肤开包**（`GeneralSkinManager.OpenSKinBag()`）、**收藏册**（`NSSkinCollectWindow`）。这些外围子窗口涉经济/任务系统，M2 首版建议只做占位或显隐开关。

### 5.2 皮肤详情、穿戴（设默认皮肤）与刷新协议

- 皮肤详情 **`NSGeneralSkinInfoWindow`**（`491921` extends `NewStyleFullPopUpWindow`，标题“皮肤详情” `NEW_STYLE_GENERAL_SKIN_INFO_TIP_1`，`resName="NSGeneralSkinInfo"`）：
  - `viewStack.childList = [NSGeneralSkinInfoListView, NSGeneralSkinInfoDetailView]`（`491942`），即“形象预览主页”与“详细参数/评论详情子页”；顶部展示货币（皮肤积分与朱砂，`getCurrencyItems` `491928–491939`）。
  - 主页（`NSGeneralSkinInfoListView` `491970–492084`）：左侧同武将皮肤列表 `leftSkinPanel`（260×710 at `(11,17)`），中央大形象 `skinImage`（`NSGeneralSkinInfoImage`，876×632 at `(440,47)`，支持点击大图预览 `492000–492004`）。
  - 主页按钮行为（均有明确行号）：
    - `btnSound` 试听语音（`492005–492015`）：`GetRandomGeneralSkinDialog(武将ID, SkinID, awakeType)` → `GetRandomDialog()` → 播放 `res/assets/runtime/voice/skin/{SkillPath}/{sound}.mp3` 并用弹幕显示台词文本。
    - `btnVideo` 播放 PV（`492016–492018`）：`VideoManager.PlayVideo(ClientConfiger.PvUrl + PvName)`；线上 `ClientConf` 中 `PvUrl` 为 `https://10thvideo.sanguosha.com/mp4/`。
    - `btnAnimate` 播放展示动画（`492019–492022`）：`getSkinSpineVO().HasSkinDisplayAnimation` 为真时调 `skinImage.Avatar.PlayAttackActionEffect(...)`。
    - `btnSwitch` 动态/静态切换（label 实测 `动态`/`静态`，`NEW_STYLE_GENERAL_SKIN_INFO_TIP_8/9`，`492023–492034`）：已拥有可升级动态皮肤时调 `CReqSkinSetDynamic(itemID, useDynamic, form)`；未拥有或不可升级时只做本地预览切换。
    - `multiFormUI` 切换觉醒多形态（`awakeType`）与炫彩形态（`ColorIdx`/`colorfulSkinID`，`492035–492045`）。
    - `btnDetail` 切到详情子页、`btnGeneral` 跳回武将详情窗口（`492047–492062`）。
- **穿戴（把某皮肤设为武将默认皮肤）有两层不同协议，必须区分**：
  1. **局外设置默认皮肤（与皮肤主窗口穿戴相关）**：`GeneralSkinManager.CReqSkinSetDefault(itemID, form=0)`（`123770–123784`）发送 **`CMSG_CREQSKINSETDEFAULT`，参数 `{itemID, form}`**（`itemID` 是皮肤道具 ID；经典皮肤先换算 `GetGeneralClassicalSkin` 的 `ItemID`）。前置校验：非经典皮肤要求永久拥有其 `RelationBaseGeneralID` 武将，否则提示 `Skin_Tip_67` 并发 `SKIN_DEFAULT_ERROR`。
     - 响应处理 `onRespSkinDefault`（`123786–123797`）：`errCode` 非零走错误提示；成功触发 `GeneralSkinEvent.SKIN_DEFAULT_SUCC` 事件并广播关联武将的经典默认皮肤同步事件。`GeneralSkinBaseVO.IsUsed`（`124745–124755`）通过武将背包道具上的 `GeneralSkinID`（以及 `RelationForeverItemID`）判断哪套正在使用，各卡片与列表监听 `SINGLE_SKIN_CHANGE`/`SKIN_DEFAULT_SUCC` 刷新。
  2. **对局内选将后换肤**：发送 **`CMSG_CREQGENERALSKINCHANGE`**（如 `20487–20494` 自动换肤处，字段 `{generalID, skinID, isAutoChange, modeID, form, formUseDynamic}`）；响应类 `CRespGeneralSkinChange`（`105210–105216`）由 `TableGameManager.respGeneralSkinChange`（`20161–20164`）调用 `Seat.SetGeneralSkin(generalID, skinID, uniqueCode, form, formUseDynamic)` 更新座位形象。另外 `CMSG_CREQGAMEGENERALSKIN`（`{userID, tableID, generalID}`，`138349–138355`）是选将阶段向服务器拉取武将当前皮肤的查询请求，**不是换肤保存协议**，不要误用。

### 5.3 切换皮肤后影响哪些资源（立绘 / 动效 / 语音）

切换 `SkinItemID` / `SkinID`（及派生的 `UseDynamic`、`form`、`awakeType`、`colorfulSkinID`）后，影响链路如下：

| 资源维度 | 路径规则与解析逻辑 | 源码证据与清单规模 |
|---|---|---|
| 武将头像（头像/小方框） | `res/assets/runtime/general/head/{Resource}.png`；`Resource` 来自当前默认/穿戴皮肤的 `Resource`（`SkinResource` getter），纯动态关联道具先经 `getStaticSkinByDynamicId` 取静态本体（`GeneralSkinAvatar.getStaticSkinVO` `298664–298665`） | `19212`、`343412`；前缀 880 个 PNG |
| 列表/座位缩略立绘 | **`res/assets/runtime/general/seat/static/{Resource}.png`**（注意：皮肤列表 `GeneralSkinAvatar` 默认 `isSeat=true`，构造函数 `298605`，`loadStaticSkin` 在 `298702` 选 `seat/static` 分支；`Resource` 经 `GetSkinResourceName` 解析） | `298699–298705`；前缀 **3,256** 个 PNG |
| 详情/大图立绘与窗口立绘 | 详情 `isSeat=false` 时走 **`res/assets/runtime/general/big/static/{Resource}.png`**（`getStaticFile` `298707–298708`）；其它窗口立绘另有 `res/assets/runtime/general/window/{Resource}.png` | 前缀 `big/static` **983** 个、`window` **844** 个 PNG |
| 动态形象 / 骨骼与 Spine 目录 | 目录：`res/assets/runtime/general/big/dynamic/{Resource}/`（`GetSkinSpineResourcePath` `407992–407994`、`getDynamicFile` `298739–298741`）。<br>目录内加载逻辑（`loadSkeleton` `298716–298737`）：背景按 `DynamicStandbySkel` 选 **`beijing.skel`** 或 **`beijing.sk`**；人物待机 `isShowFrame` 时配 `static_bg.png` + `daiji2.sk`，否则 `daiji.skel` 或 `daiji.sk`；多人资源 `ManyPeopleResource` 逐个拼 `.sk`。<br>动作表：`SkinSpineConf` 经 `GetSkinSpineById(SkinID, AwakeType)` 查询（`407980–407982`），`GeneralSkinSpineVO`（`123462–123489`）承载待机/小待机/攻击/防御/展示/进场动画名与文件名。本地表对应：`app.config.sgs_client_moblie_skin_spine_conf.json`（213 行，含 `AwakeType` 与 `EnterSceneAnimateInfo` 字段，与 VO 字段吻合）；`app.config.sgs_skin_spine_conf.json` 同名主表只有 1 行，属于另一子集，不能拿 1 行表当全量。 | 动态目录前缀合计 **4,320** 个文件（901 `.sk`、298 `.skel`、1,057 `.atlas`、711 `.json`、1,353 `.png`）。动态目录内 `.atlas` 实测是 Spine/libGDX 文本图集格式（首行 `beijing.png`），与 UI 的 Laya JSON `.atlas` 格式不同。 |
| 觉醒形态与炫彩形态资源 | `GetSkinResourceName(e, awakeType, colorfulIdx)`（`407983–407991`）：若 `awakeType` 有效且 `GetAwakeInfo` 有 `Resource` 则覆盖默认 `Resource`；若传入 `colorfulSkinID > 0` 则直接用它作资源标识。因此多形态/炫彩切换同样改变立绘目录/文件名。 | `ClientAwakeSkin` 离线表 `app.config.sgs_client_awake_skin_conf.json`（48 行）；炫彩表 `app.config.sgs_skin_colorful_conf.json` / `sgs_skin_colorful.conf` |
| 技能语音与台词 | `DialogConf` 解析进 `dialogDic`/`skinDialogDic`/`generalSkinDic`，键由 **`GeneralID / SkinID / SkillID / AwakeType`** 生成（`408210–408224`、`getDicKey`）。`GeneralSkinSkillDialogVO`（`123491–123522`）字段：`Dialog1..4` 为台词文本，`Effect1..4` 为**语音文件名候选数组**（不是图片/特效文件！`GetSoundName` `123507–123510` 根据用户配音风格 `dubbingStyleType` 取 `t[0]` 高品质或 `t[1]` 经典）。<br>语音 MP3 路径固定模板：**`res/assets/runtime/voice/skin/{SkillPath}/{soundName}.mp3`**。 | URL 拼接证据：`55162–55163`、`71720–71721`、`110172–110182`、`191272–191273`、试听处 `492012`。本地表：`app.config.sgs_skin_effect.json`（**19,591** 行，含 `ConfID, Dialog1/2, Effect1/2` 等，键结构齐全，作主表口径最吻合）与 `app.config.skin_skill_effect.json`（**11,250** 行，含 `Dialog3/4, MainSkillID`）。**两份 `DialogConf` 在线上合并包 `GeneralSkinInfo_json` 中的先后覆盖/合并优先级未确认**（原版合并 JSON 未取到），离线实现应以 `sgs_skin_effect` 为主、另一表只作缺失补充并记录冲突，不可盲目双写覆盖。 |
| 技能动画与技能特效联动 | 皮肤变化改变 `SkinID` 与 `AwakeType`，进而改变 `GetSkinSpineById` 返回的动作配置（技能动作 `SkillAnimateInfos` / `GameSkillAnimateInfo` 等）及按 `SkinID/SkillID` 命中的皮肤专属表现配置。`app.config.skin_skill_effect.json` 与 `sgs_skin_effect.json` 中虽也有 `Effect` 字样，但由 `123509`/`123514` 直接拼语音文件名可见其主要语义是配音文件；**独立技能特效 `.sk` 与 `SkinID` 的完整映射表在本轮未单独定位确认**，不在此猜测映射规则。 | 动作查询 `407980`、试听动作 `492019–492022` |
| 皮肤鉴赏语音（详情页皮肤描述朗读） | 路径模板 **`res/assets/runtime/voice/skinDescAudio/voice/{SkinID}.mp3`** | 模板 `124940`；`version.json` 该目录下 **3,125** 个 `.mp3`（与 `HasDescAudio` 及 `SkinDescConf` 3,316 行规模对应）。具体播放按钮函数未单独展开，但路径模板与文件数已核实。 |

**结论（对 M2 换肤实现的直接含义）**：换肤不是换一张图，而是同时切换 **①武将头像/缩略图/大立绘路径标识 `Resource`，②动态目录下的骨骼与图集组（`.sk` 或 `.skel` + 同名/多页 PNG + `.atlas`），③动作配置 `SkinSpineConf`，④按 `(GeneralID, SkinID, SkillID, AwakeType)` 匹配的台词与配音目录 `SkillPath`**。因此数据整备必须成套拉全，不能只拉立绘 PNG。

### 5.4 对照口径：若“换装”指三国秀 `AvatarShowWindow`

- 入口：`RightShowView.dressUpBtn`（`293234–293244`）或 `JumpType.AVATAR_SHOW=10`。
- 类继承：`AvatarShowWindow`（`500052`）→ `GeneralStyleWindow`（`445975`）→ `NormalPopUpWindow`（`350481`）→ `PopUpWindow` → …。
- 穿戴对象是 `DressType.AVATAR`（头像框）、`BORDER`（边框）、`BACKGROUND`（背景）等三国秀装扮，对应 CDN 资源目录 `res/assets/runtime/dress/`（`version.json` 下共 **486** 个文件：443 个 `.png`、43 个 `.sk`）。它**不影响武将立绘、武将 Spine 或技能语音**。本规格正文与 `m2_data_needs.md` 默认聚焦武将皮肤 `NSGeneralSkinWindow`；如后续确认要做三国秀，可直接按此前缀补拉（仅 486 个文件，成本很小）。

---

## 六、T3 帧率专项：大厅 Demo 增加「60 / 120 / 跟随显示器」落点评估（只写结论，不实现）

### 6.1 当前实现事实（源码行号均已复核）

| 环节 | 现状 | 文件与行号 |
|---|---|---|
| 本地配置文件 | `m1_hall/config/demo.properties` 目前只有 `hall.jumpBtn.visible=true` 与 `hall.debugLabels=false`（含注释共 6 行） | `/workspace/m1_hall/config/demo.properties` |
| 配置加载 | `Workspace.detect()` 在启动时一次性调用 `DemoConfig.load(root.resolve("m1_hall/config/demo.properties"))`；`DemoConfig` 两个字段均为 `final`，`load()` 只读取上述两个布尔键 | `core/src/main/java/com/sgsreplica/core/model/Workspace.java`：`51`、`71–95` |
| 启动帧率参数 | `LaunchOptions` 默认 `fpsCap = 60`，支持命令行 `--fps-cap` 覆盖 | `game/.../LaunchOptions.java`：`25`、`34`、`44` |
| LWJGL3 窗口帧率设置 | `config.useVsync(false)` + `config.setForegroundFPS(opts.fpsCap)`；未开启垂直同步 | `game/.../DesktopLauncher.java`：`23–24` |
| 帧循环与 delta | `render()` 每帧 `float delta = Gdx.graphics.getDeltaTime()`，传给 `scene.act(delta)` | `game/.../HallGame.java`：`165`、`172` |
| `.sk` 时间推进 | `act(float delta)` → `advance(delta)` → `timeMs += dtSec * 1000f`；循环时 `timeMs %= dur`，非循环播完切 `play2`（带单帧最多 8 次循环保护的 `guard`）；`draw` 里 `animator.sample(animName, timeMs)` | `game/.../StartBtnSkActor.java`：`78–96`、`101–102` |
| `.sk` 采样插值 | `sample(animName, timeMs)` 将时间 clamp 到 `[0, durationMs]`；`sampleTrack(n, t, out)` 用 `selectKeyframe(n, t)` 按毫秒找关键帧，`dt = t - cur.timeMs`；`linearAt` 按 `cur.durationMs` 做线性比例插值，插值类型 `lerpType==2` 走三次贝塞尔求值 | `game/.../SkAnimator.java`：`447–450`、`452–460`、`519–528`（贝塞尔求根见 `440–444`） |

### 6.2 落点结论

1. **存在哪个本地配置文件**：
   - 推荐沿用 **`m1_hall/config/demo.properties`**，新增一个键（建议名 `hall.fpsMode`，取值 `60` / `120` / `display`，缺省 `60` 保持现有行为完全不变）。它与现有 `hall.*` 命名一致，由 `DemoConfig.load` 集中读取。
   - 现有 `--fps-cap` 命令行（`LaunchOptions`）建议保留并定义为**最高优先级覆盖**：显式传 `--fps-cap` 时覆盖配置文件；`hall.fpsMode=display` 对应关闭固定 FPS 上限并开启 VSync。不要把“跟随显示器”硬塞进一个整数 `fpsCap`（用 `0` 或 `-1` 等特殊值容易误传给 `setForegroundFPS`），用枚举字符串 `fpsMode` 更清晰。

2. **是否需重启生效**：
   - **只改 `demo.properties` 文件：必须重启进程才生效。** 原因是 `Workspace.detect()` 只在启动时读一次，`DemoConfig` 字段 `final` 且无监听文件变更机制（`Workspace.java:51, 72–95`）。
   - **若在大厅设置界面里提供选项切换：可以做到不重启即时生效**，但当前代码尚未实现这层逻辑（本轮红线也不实现）。实现时需在点击选项处同时做两件事：①把选择写回 `demo.properties`（保留其它键与注释）；②在渲染线程调用 `Gdx.graphics.setVSync(...)` / `Gdx.graphics.setForegroundFPS(...)`。
   - 三档对应的 LWJGL3 运行时映射建议：
     - `60`：先 `Gdx.graphics.setVSync(false)`，再 `Gdx.graphics.setForegroundFPS(60)`（启动时对应 `useVsync(false)` + `setForegroundFPS(60)`，与现状一致）。
     - `120`：先 `Gdx.graphics.setVSync(false)`，再 `Gdx.graphics.setForegroundFPS(120)`；实际能否稳定到 120 还受显示器刷新率与 compositor 限制，验收看实测而非仅看参数。
     - 跟随显示器（`display`）：调用 `Gdx.graphics.setVSync(true)`（启动参数对应 `config.useVsync(true)`，此时不要再设一个过小的 `setForegroundFPS` 上限；若 `useVsync(true)` 生效则 GLFW swap interval=1 跟随屏幕刷新率）。注意 `DesktopLauncher.java:23` 目前硬编码 `useVsync(false)`，若纯靠启动配置切到 VSync，需同步调整这一行——本轮不改代码，只记录该落点。

3. **动画采样是否有按帧步长推进的依赖（核实结论：没有，60/120/VSync 天然兼容）**：
   - 时间推进完全由真实帧间隔 `getDeltaTime()` 秒数换算成毫秒 `dtSec * 1000f` 累加到 `timeMs`（`StartBtnSkActor.java:83`），没有 `timeMs += 16.67` 或“每帧固定加一帧”之类的逻辑。
   - 采样端 `SkAnimator.sample` 接收的是任意浮点毫秒 `timeMs`（`SkAnimator.java:520–528`），关键帧查找 `selectKeyframe` 比较的是关键帧 `timeMs`（`413–423`），线性插值按 `dt / durationMs` 计算（`447–450`），贝塞尔曲线也按归一化进度求解（`440–444`）。
   - 因此在 120Hz（`delta ≈ 8.33ms`）或跟随显示器（如 144Hz/60Hz 波动）下，**动画墙钟时长、循环周期与 `play`→`play2` 切换时机不变**，只是同一动画每秒被采样的姿态帧数变多，画面更顺滑。
   - 唯一需要留意的边界是 `advance()` 中 `guard++ < 8` 的防死循环保护（`StartBtnSkActor.java:85–86`）：它只在单帧卡顿超过 8 个完整动画周期时才少计循环，与 60/120 帧率无关，120fps 反而更不容易触发。
   - 性能影响提示：提高到 120fps 后，每秒的 draw 遍历、矩阵计算与 `sample()` 次数约翻倍（纹理显存占用不变）；在 P3 皮肤页接入更多 `.sk`/Spine 后，建议用 Demo 已有的 `samplePerf` 统计（`HallGame.java:316` 起）实测 120 档是否掉帧。

---

## 七、M2 实现顺序建议（按依赖 / 资源量 / 复杂度排序）

### 7.1 建议顺序总表

| 建议顺序 | 模块 | 依赖关系 | 资源体量（按本规格口径） | 实现复杂度与排序理由 |
|---|---|---|---|---|
| **第 0 步（并行前置，不占 UI 顺序）** | **数据整备（免费模型按 `m2_data_needs.md` 执行）+ 帧率选项（T3）** | 无 UI 依赖 | 数据整备一次性拉全约 **31,055** 个文件（含清单外 1 张必需图集贴图） | 数据先行是四页共同前提，避免实现到一半缺图/缺语音。T3 帧率改动极小、互不耦合，建议顺手在 P3 动态皮肤大量接入前完成，方便用 120 档压测多皮肤动画。 |
| **第 1 个实现** | **设置 `NSUserSettingWindow`** | 几乎不依赖武将/皮肤数据；只需先有“本地设置持久化层” | **最小**：核心 UI 仅 `newStyleUserSetting.atlas/.png` 一组（UI 组解析后连同其它窗口组总共才 28 个文件） | **最简单、最适合开路**。用它先把本地配置读写（对应 `m1_hall/config/demo.properties` 或独立 `user_settings.properties`）和 T3 帧率切换入口跑通；音频音量/静音可对接 libGDX 音量或本地配置，服务端项离线存本地并明确标注。 |
| **第 2 个实现** | **图鉴 `NSGeneralWindow` + 详情 `NewStyleGameGeneralInfoWindow`** | 只依赖本地三张 JSON（`dianjiang`/`character`/`lamp`）+ 默认皮肤立绘资源；后续皮肤页与详情页跳转都依赖它的武将数据模型 | **中等**：静态立绘/头像 4 个前缀共 5,963 张 PNG，详情动态立绘若首版只给静态大立绘可先不加载动态目录 | **纯数据驱动、最适合建立离线数据模型**。先把字符串枚举→数值映射、`GeneralConf`+`Character` 字段合并、`BaseGeneralID` 去重、灯分组滚动和详情三子页立住；动态立绘首版可降级为静态大立绘（明确标注差异），不接服务端购买/升阶协议。 |
| **第 3 个实现** | **皮肤 `NSGeneralSkinWindow` + 皮肤详情 `NSGeneralSkinInfoWindow`** | 强依赖第 2 步的武将对象、`GeneralInfo` 查询与详情跳转；也复用 `GeneralSkinAvatar` 立绘加载逻辑 | **大**：座位缩略图已含在上述 5,963 中；另需动态皮肤目录 4,320 文件、皮肤技能语音 16,711 个文件及鉴赏语音 3,125 个文件、皮肤特效/套装目录等 | **复杂度最高、资源量最大**。要处理静态本体 vs 动态关联道具（`isRelation`/`RelationSkinItemID`）、多形态 `awakeType`、炫彩 `colorfulSkinID`、拥有/默认皮肤 `IsUsed` 模拟、以及 `SkAnimator`（`.sk`）与 Spine（`.skel`）两种骨骼渲染路径。穿戴状态离线落本地模拟（标注对应 `CMSG_CREQSKINSETDEFAULT` 语义），复用第 2 步的武将详情跳转。 |
| **第 4 个实现** | **皮肤收藏册 `NSSkinCollectWindow` + 套装详情/海报** | 强依赖第 3 步的皮肤基础池（`GetSkinByItemId`）与永久拥有进度 `HasForever` 模型；套装卡片直接复用第 3 步的皮肤卡片组件 | **中小（但图片/海报专属性强）**：`skinCollect` 目录 756 文件 + `generalSkin/` 特效 22 文件（背景 `.sk` 及贴图已在 UI 组） | **放在皮肤之后最省力**。皮肤卡片、拥有态判断和数据查询全部现成；主要新增工作是 80 套套装的过滤/排序、766 行 `SkinSuitPosConf` 海报坐标拼贴（`GeneralSkinGroupMaxWindow`）以及故事页 8 个故事组的画布摆位。奖励部分因依赖服务端任务 `CanGetReward`，离线版先展示进度和任务状态占位。 |

### 7.2 离线 M2 统一原则（给后续实现轮次的约束建议）
1. **服务端依赖显式降级，不伪造成功**：拥有武将数、拥有皮肤数 `ItemNum`、默认穿戴 `IsUsed`、套装领奖 `CanGetReward` 在真实客户端都来自服务器。离线 Demo 若做成本地可交互模拟，界面或 README 必须注明“本地模拟拥有/穿戴数据，未接服务端协议”。
2. **区分两类 `.atlas` 与两种骨骼文件**：UI 图集是 Laya JSON `.atlas`（`meta.image` 指贴图），需要转图集或按 frames 裁切；动态皮肤目录里的 `.atlas` 是 Spine/libGDX 文本图集，配的是 `.skel`（Spine，可用 M1.5-A 的 Spine 链路）或 `.sk`（自研格式，复用 B 线 `SkAnimator`，但注意 B 线解析器对网格蒙皮等特性的既有边界）。
3. **566 不作为验收数**：图鉴列表验收以“给定模式、时间戳与模拟拥有集下，过滤/去重/灯分组结果与规则一致”为准。
