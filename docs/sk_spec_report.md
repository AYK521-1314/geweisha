# `.sk` 段一侦察报告：`SF_fuqin_kaishi.sk`（T1.1–T1.3）

> 结论：**段一完成**。规格卡 `docs/sk_format_spec.md` 已覆盖到关键帧段及公共扩展区；逐字段探针 `tools/sk_probe.py` 在目标文件上零警告、无失同步读至文件尾（剩余 **0 B**），前 **200 B** 被非重叠实际读取字段 **100%（200/200 B）** 覆盖并可无歧义解释。
> 范围纪律：本轮**未开始段二**（无 `tools/sk_parse.py`、无 `sk_b1.json`、无 `docs/sk_b1_report.md`、未做 1,412 个 `.sk` 头部统计、未做 B2 渲染）；未修改 `AnimTestScreen.java`、`build.gradle` 或任何已有项目文件；本轮对 `.sk` 与配套 PNG **均为 0 下载、0 写入**（只读本地已有文件，PNG 仅核对 CRC32）。

## 1. 输入、依据与复现命令

| 项 | 实测值 / 说明 |
|---|---|
| 目标文件 | `/workspace/assets/web/animate/fuqinyizhou/SF_fuqin_kaishi.sk`（此前已存在） |
| 大小 / CRC32 | **142,546 B** / **`f15d31ec`**（与指令一致） |
| 配套 PNG | 同目录 `SF_fuqin_kaishi.png`，292,640 B，本地只读实测 CRC32 = **`76e3df86`**（未下载、未解码） |
| 一级格式依据 | 当前网页客户端实际加载的引擎包 `https://web.sanguosha.com/10/pc/libs/min/laya.sgs?v=75f034c81`（带 `Referer: https://web.sanguosha.com/10/pc/` 获取，526,407 B，ZIP 整体 CRC32 `75f034c8`）内的 `laya.ani.min.js`（72,001 B）与 `laya.core.min.js`；`SgsTemplet` 继承 `Laya.Templet` 且不重写 `parse` |
| 二级交叉依据 | GitHub 官方 `layabox/LayaAir` 提交 `4669ab50545cb7b1fca4b4f6d0cc82b9df2b1ef2`（`src/layaAir/laya/ani/AnimationTemplet.ts` 等）；1.6.0 beta AS 镜像 `DemigodRTGX/layaair` 提交 `bbd8442efcc6710a49d2f944dee4f41304f30447`（`src/ani/src/laya/ani/AnimationTemplet.as`、`bone/Templet.as`） |
| 引擎源码获取说明 | 为 T1.1 核对读取器实现，下载了上述 1 个官方引擎 ZIP（非 `.sk`/PNG 业务资源）；目标 `.sk` 直接用本地文件，未发生任何 `.sk` 网络下载 |

复现命令（纯 Python 标准库，默认校验文件大小与 CRC32，只读输入文件）：

```bash
python3 /workspace/tools/sk_probe.py
# 默认输出逐字段明细到 /workspace/docs/sk_probe_trace.tsv，并在 stdout 打印汇总 JSON
```

### TSV 打点口径

- 文件：`docs/sk_probe_trace.tsv`，**41,037 行（1 行表头 + 41,036 条打点）**，约 3.74 MB。
- 列：`seq, section, field, mode, offset, size, hex, value`。
  - `offset` **统一为文件绝对偏移**（包括公共参数区和公共扩展区内部字段，均已换算回文件绝对坐标）。
  - `mode=field`：实际从主游标/切片游标消费的字节，记录非空 `hex` 与解析值，参与非重叠字节覆盖统计。
  - `mode=view`：同一字段的解码视图（如完整 UTF-8 文本、`strList[i]` 子串与分隔符），用于可读核对，**不重复计入覆盖字节**。
- 公共参数区是随机访问的描述子池，同一描述子可能被多个 node 引用；探针对每次实际解析均打点，覆盖并集单独计算（见第 2 节）。

## 2. 探针核心结论（全部实测）

### 2.1 总体对齐与结构计数

| 模块 | 实测结果 | 对齐/校验结论 |
|---|---|---|
| Header | `version="LAYAANIMATION:1.6.0"`；`aniClassName="DragonBone"`（10 字符，单数 Bone）；`strList` 627 B、按 `\n` 分 **76** 项；`aniCount=3`；`publicDataPos=17457`；`publicExtDataPos=17753`；`useParent=0` | Header 主游标精确结束于 **672**；字符串池 payload 区间 `[35, 662)` |
| 动画 `play` | `playTime=1000 ms`，`nodeCount=26`，关键帧总数 **93**，`lerpType` 节点分布 `{2:16, 1:10}` | 块结束绝对偏移 **4931** |
| 动画 `play2` | `playTime=4000 ms`，`nodeCount=24`，关键帧总数 **216**，`lerpType` 分布 `{2:16, 1:8}` | 块结束绝对偏移 **13416** |
| 动画 `play3` | `playTime=1000 ms`，`nodeCount=23`，关键帧总数 **67**，`lerpType` 分布 `{2:16, 1:7}` | 块结束绝对偏移 **17457**，**精确等于 `publicDataPos`** |
| 公共参数区 | 区间 `[17457, 17753)`，大小 **296 B**；各 node 描述子引用区间并集 **296 B**，未引用 **0 B** | 描述子宽度分布：骨骼轨宽 **8**、插槽轨宽 **6**（节点总数分别为 48、25）；`lerpType=1` 公共插值编号只出现 `0`（125 次）与 `5`（25 次），均在合法表 0..7 内 |
| `lerpType=2` 首控制字 `L` | `5.0` 42 次、`254.0` 40 次、`255.0` 17 次、`0.0` 29 次、`6.0` 11 次 | 快捷码 `254`/`255` 只消费 1 个 float 后仍正确对齐后续 `data[0..F-1]`；自定义分支按 `U` 个 float 消费后对齐 |
| 时间轴 | 三个动画 `playTime` 均 `>0`；所有关键帧 `duration>=0` 且有限，累计时间单调不减；存在 `0 ms` 帧（73 个） | 允许 0 ms 帧；末帧运行态 `startTime` 被运行库覆盖为 `playTime`（见卡点清单） |
| 公共扩展区 `aniSections` | `[[16,10,0,0], [16,8,0,0], [16,7,0,0]]` | 四段之和分别为 **26 / 24 / 23**，与三个动画 `nodeCount` 完全一致（IK/Path 段均为 0） |
| 骨骼树 | **16** 根骨；根 `root` 父名字面量为字符串 `"null"`；其余父名均在先前骨骼中出现；无重名、无环 | `tMatrixDataLen=8`、`tLen=128` → 初始 Transform **16** 个（16×8=128） |
| 插槽 / 皮肤 / Display | 插槽 **10**、皮肤 **1**、Display 合计 **120** | 插槽所属骨骼均可在骨骼表找到；Skin/Slot/Display 名称从 `skinNameTable` 顺序消费 |
| 名称表 | `skinNameTable.split("\n")` 共 **252** 项，实际消费 **251** 项 | 最后一项为空串，来自名称表末尾自带的 `\n`，属正常编码 |
| 其余扩展段 | IK **0**、TF 约束 **0**、Path 约束 **0**、Deform **3**、DrawOrder **3**、Event **3**、AttachmentNames **118**、`tReverse`（Y 翻转）**1** | Event 为 1.6.0 分支，**无 `audioValue` 字段**；所有段顺序读取后结束于 **142546**，`remainingBytes=0` |
| 纹理引用 | `tTextureLen=117` 组子图，117 组的源图路径**全部**为 `SF_fuqin_kaishi.png`；拼接目录后为 `res/assets/animate/fuqinyizhou/SF_fuqin_kaishi.png` | 唯一外部源图只有 1 张；子图名（如 `anniu/...`）不是 PNG 文件名 |

### 2.2 源图与 PNG CRC 对照（关系到段二校验第 5 条）

| 核对位置 | 结果 |
|---|---|
| `data/web_assets.tsv` | **1/1 命中**：`res/assets/animate/fuqinyizhou/SF_fuqin_kaishi.png`（第 693 行） |
| `work/m0/version.json` | 该路径键对应哈希为 **`76e3df86`**，与期望一致 |
| 本地 PNG 实测 CRC32 | **`76e3df86`**，与期望一致 |
| `data/entries.tsv` | **0 命中**。原因已查明：`entries.tsv` 是此前安卓 APK 的 ZIP 条目清单（如 `AndroidManifest.xml`），并不收录网页端 `res/assets/animate/...` 资源路径 |

## 3. 前 200 字节逐字段无歧义解释

区间统一写成左闭右开 `[start, end)`，所有数字为多字节 **小端（LE）**。非重叠 `field` 记录合并后恰好是 `[0, 200)`，无空洞、无重叠（`view` 行不重复计入）。

### 3.1 Header 固定与前缀部分（0–34）

| 区间（十进制） | 长度 | 原始 hex | 字段与解析值 | 依据 |
|---|---:|---|---|---|
| `[0, 2)` | 2 B | `13 00` | `version.byteLength`：`u16 LE = 19` | `readUTFString()` 先读 `getUint16()` |
| `[2, 21)` | 19 B | `4c 41 59 41 41 4e 49 4d 41 54 49 4f 4e 3a 31 2e 36 2e 30` | `version` UTF-8 内容 = `"LAYAANIMATION:1.6.0"`（19 字符） | 19 B 恰为 19 个 ASCII 字符，无 `\0` 结尾 |
| `[21, 23)` | 2 B | `0a 00` | `aniClassName.byteLength`：`u16 LE = 10` | 它就是 `10`，**不是**“换行 `\n` + 空标志字节” |
| `[23, 33)` | 10 B | `44 72 61 67 6f 6e 42 6f 6e 65` | `aniClassName` UTF-8 内容 = **`"DragonBone"`** | 精确 10 字节，到 offset 32 的 `'e'` 结束 |
| `[33, 35)` | 2 B | `73 02` | `strList.byteLength`：`u16 LE = 0x0273 = 627` | offset 33 的 `0x73`（ASCII `'s'`）是长度低字节，不是类名末尾；627 B payload 为 `[35, 662)`，紧接 `[662]` 的 `aniCount=3` |

> 指令“已知事实”中写的 `\n\x00 + DragonBones` 是对 hex 的肉眼连读误读：真实字节流为 `... 36 2e 30 | 0a 00 | 44...65 | 73 02`，即 `u16(10) + "DragonBone" + u16(627)`。若按 `"DragonBones"`（11 字符）或把 `73` 并入类名，下一长度将读错并整体失同步。

### 3.2 `strList` 内部在 `[35, 200)` 中的 22 个完整字符串项

`strList` 没有元素计数前缀，而是 627 B 的 UTF-8 文本，内部用换行字节 `0x0a`（`\n`）分隔。下表每项的 hex 均包含末尾 `0a` 分隔符：

| 下标 | 区间 `[start, end)` | 原始 hex（含末尾 `0a`） | 字符串值（不含 `\n`） |
|---:|---|---|---|
| 0 | `[35, 40)` | `72 6f 6f 74 0a` | `root` |
| 1 | `[40, 43)` | `73 66 0a` | `sf` |
| 2 | `[43, 52)` | `74 78 5f 6c 67 68 75 6f 0a` | `tx_lghuo` |
| 3 | `[52, 57)` | `62 6f 6e 65 0a` | `bone` |
| 4 | `[57, 63)` | `62 6f 6e 65 32 0a` | `bone2` |
| 5 | `[63, 69)` | `62 6f 6e 65 33 0a` | `bone3` |
| 6 | `[69, 75)` | `62 6f 6e 65 34 0a` | `bone4` |
| 7 | `[75, 81)` | `62 6f 6e 65 35 0a` | `bone5` |
| 8 | `[81, 84)` | `64 69 0a` | `di` |
| 9 | `[84, 88)` | `64 69 32 0a` | `di2` |
| 10 | `[88, 98)` | `74 78 5f 67 75 61 6e 67 32 0a` | `tx_guang2` |
| 11 | `[98, 106)` | `74 78 5f 71 75 61 6e 0a` | `tx_quan` |
| 12 | `[106, 115)` | `74 78 5f 71 75 61 6e 33 0a` | `tx_quan3` |
| 13 | `[115, 128)` | `74 78 5f 73 61 6f 67 75 61 6e 67 32 0a` | `tx_saoguang2` |
| 14 | `[128, 139)` | `74 78 5f 73 61 6f 67 75 6e 67 0a` | `tx_saogung`（原文件即此拼写，少 `l`） |
| 15 | `[139, 142)` | `7a 69 0a` | `zi` |
| 16 | `[142, 145)` | `64 69 0a` | `di`（名称允许重复，后续靠下标区分） |
| 17 | `[145, 152)` | `6c 67 5f 68 75 6f 0a` | `lg_huo` |
| 18 | `[152, 155)` | `7a 69 0a` | `zi` |
| 19 | `[155, 171)` | `71 75 61 6e 33 5f 30 30 5f 62 6c 5f 61 64 64 0a` | `quan3_00_bl_add` |
| 20 | `[171, 186)` | `71 75 61 6e 33 5f 30 5f 62 6c 5f 61 64 64 0a` | `quan3_0_bl_add` |
| 21 | `[186, 200)` | `67 6c 6f 77 5f 36 5f 62 6c 5f 61 64 64 0a` | 字符在 `[186, 199)` = `glow_6_bl_add`；**offset 199 为 `0a` 分隔符** |

因此第 200 字节（offset 199）恰好是 `strList[21]` 后的换行分隔符；第 23 项（下标 22，`quan1_bl_add`）从 **offset 200** 的 `0x71 ('q')` 开始，边界严丝合缝。往后到 offset 661 为最后一项 `play3`（`[657, 662)`，末尾**无**换行符），随后 offset 662 为 `03`（`aniCount`），663–666 为 `31 44 00 00`（`17457`），667–670 为 `59 45 00 00`（`17753`），671 为 `00`（`useParent=0`）。

## 4. 失同步止损机制与实测

### 4.1 机制

- 所有读取经过 `Cursor.raw(n)`：一旦 `n<0` 或越过当前区尾/文件尾，立即抛出 `ProbeError`，**不继续读后续字段**。
- 结构性校验失败立即抛出：非有限 `float`、UTF-8 解码失败、`lerpType ∉ {0,1,2}`、公共插值编号超出 `0..7`、父节点索引不满足 `-1 <= parentIndex < j`（防引用未实例化节点及前向成环）、`keyframeParamsOffset` 指向公共参数区外、时间轴非法回退、名称表下标越界、骨骼父名异常、动画表结束位置不等于 `publicDataPos` 等。
- 默认先做文件大小 `142546` 与 CRC32 `f15d31ec` 预检：文件被改动时默认在入口拦截（不进入深层解析）。`--skip-crc-check` 仅供显式损坏副本测试使用。
- 触发 `ProbeError` 时：
  1. 立即停止，进程退出码 = **2**；
  2. stderr 输出错误原因、卡点偏移（十进制与十六进制）以及以卡点为中心的上下文 hex dump（标准为中心前后各 64 B；靠近文件头/尾时在合法边界截断，例如卡点 35 输出 `[0, 99)`），并标记卡点所在行 `>>`；
  3. 将中断前已完成的打点行写出到指定 TSV，便于回溯最后一个正常字段，绝不硬猜填充。

### 4.2 损坏副本实测（在临时目录完成，测试后已自动清理）

把临时副本 offset 33–34 的 `strList` 长度由 `73 02`（627）改为 `ff ff`（65535），加 `--skip-crc-check` 运行：

- 退出码：**2**；
- 停止原因：`strList: UTF-8 解码失败: ... byte 0xff ...`，卡点偏移 = **35 (`0x23`)**（字符串池 payload 起点）；
- 上下文输出范围：`[0, 99)`，其中 `>>` 行清楚显示 `65 ff ff 72 6f 6f 74 ...`（`"DragonBone"` 的 `e` 后紧接被改坏的 `ff ff`）；
- 中断前已保存 **8 行**有效打点（version、aniClassName 及其长度/字节记录），随后立即停止，未继续按 65535 长度去切错位数据。

## 5. 卡点、口径差异与风险清单

1. **官方仓库路径与历史起点偏差**：指令提示的 `src/laya/ani/AnimationTemplet.ts` 在官方 `layabox/LayaAir` 公开 master 历史中并不存在；官方公开提交从 2019 年开始且路径为 `src/layaAir/laya/ani/AnimationTemplet.ts`。已通过 1.6.0 beta AS 镜像 + **当前网页端实际运行的 `laya.sgs` 引擎包**双重交叉确认，字段顺序以实际运行库为准。
2. **`aniClassName` 是 `"DragonBone"` 而非 `"DragonBones"`/`"Dragon"`**：运行库在公共扩展区写死 `isSpine = (aniClassName != "Dragon")`，故本文件该布尔值为 `true`、骨骼方向因子 `d=-1`。段二若输出 `isDragonBones` 字段，必须自己定义口径并同时保留原始 `aniClassName` 与运行库 `isSpine` 结果，不要按肉眼把字符串改成 `"Dragon"` 或 `"DragonBones"`。
3. **`entries.tsv` 校验目标不适用网页 PNG**（影响段二 T2.2 第 5 条）：`entries.tsv` 是 APK 内条目表，本资源在其中 0 命中；真正的网页资源对账位置是 `data/web_assets.tsv` 与 `work/m0/version.json`（均命中且 CRC `76e3df86` 一致）。段二不能为了“过第 5 条”伪造 `entries.tsv` 命中。
4. **`frameRate` 未序列化在 1.6.0 文件中**：文件只存毫秒 `playTime` 与每帧 `duration`（毫秒）。`Templet.parseData(..., playbackRate=30)` 默认 30，而 `AnimationPlayer.cacheFrameRate` 默认 60。段二 JSON 若必须输出数值 `frameRate`，需注明来源/默认值，不可宣称从文件解析所得。
5. **插槽第 0 列不是 `bool visible`**：宽 6 的插槽轨中，第 0 列是附件索引控制值（`-2` = 保持当前显示项不切换，非 -2 时索引 `attachmentNames[0..117]`，本文件范围 `-2..117`），第 1 列才是 `alpha`，第 2–5 列是恒 0 预留位。映射到指令要求的 `visible` 时应明确建模为“附件切换/显示索引 + alpha”，或显式定义 `visible = (附件控制值 != 隐藏哨兵)` 并说明本格式无独立 bool visible 列（本文件未观察到 -1 等约定隐藏值，只确认到 `-2` 语义）。
6. **骨骼轨列顺序不是直觉的 x,y,rot,scale**：8 列顺序为 `scX, skX, skY, scY, x, y, skewX, skewY`，且缩放是**乘**初始 Transform、旋转/位移/skew 是**加**初始 Transform，角度单位为度（角度→弧度在矩阵化时处理）。
7. **时间轴存在 0 ms 帧与 float 累加微差**：本文件有 73 个 `0.0 ms` 帧（如 33.3/33.4 ms 交替或零时长保持帧），单调校验只能要求“非降”，不能要求严格递增。运行库原始 `startTime` 用 float 累加（如 1000 累成 `999.99997`），且每个节点最后一帧 `startTime` 被覆盖为 `ani.playTime`；`_calculateKeyFrame` 计算 `dData/nextData` 时末帧的下一帧临时环绕到第 0 帧。
8. **`lerpType=2` 的 `interDataLength` 是 float 字数而非字节数，且 254/255 有特殊消费规则**：文件总消费为 `u8(U) + 1 个 f32(L)`，仅当 `L` 非 254/255 时再读 `U-1` 个 `f32`（合计 `U` 个 float）；254/255 只在内存里展开成 `F` 个 0 或 5，不从文件补读。若误把 `U` 当字节数或对 254 也读满 `U` 个 float，会立刻错位。
9. **计数位宽与字符串池规则多样**：`aniCount`、`boneCount`（动画 node 数）、`skin`/`slot`/`display` 数是 `u8`；骨骼数、关键帧数、Deform/Event 等计数是 `i16`/`u16`；纹理组数 `tTextureLen` 是 `i32`。名称池（`strList`）与 Skin 段名称表（`skinNameTable`）都是 `utf` 后 `split("\n")`、按游标顺序消费，其中 Skin 名称表末尾 `\n` 产生末尾空项（252 项消费 251 项），不能误判为解析错误。
10. **类名运行时布尔值与 2D/3D 命名误导**：`nodeCount`（源码局部变量 `boneCount`）包含骨骼轨 + 插槽轨节点（本文件 26/24/23），而真正的骨骼树只有 **16** 根骨、`Skeleton` 播放时先消费前 `骨骼数` 个骨骼节点、再消费插槽节点（本文件 `aniSections` 均为 `[16, slotNodes, 0, 0]`）。段二不能直接把 `nodeCount=26` 当骨骼数。

## 6. 给段二正式解析器（`tools/sk_parse.py`）的建议

1. **直接复用探针的 `Cursor` 边界与校验骨架，去掉逐字段 TSV 大数组**：正式解析器只把 JSON 需要的结构留在内存，避免输出 4 万行调试记录；保留文件大小/CRC 预检和“失同步即停、报偏移与上下文”的异常路径。
2. **严格区分三套偏移坐标系**：
   - 主文件游标绝对坐标读 Header 和动画 node/关键帧；
   - 公共参数描述子用相对偏移 `pos = keyframeParamsOffset` 在 `data[publicDataPos:publicExtDataPos]` 切片中读取（换算绝对偏移要加 `publicDataPos`）；
   - 公共扩展区在 `data[publicExtDataPos:]` 切片中从 `pos=0` 连续读到尾。两个对齐断言：`动画表游标 == publicDataPos`、`扩展区游标 == fileSize`。
3. **骨骼、插槽、皮肤的提取路径**：
   - `bones[]` 从公共扩展区读（名字、父名、`length`、继承标志、初始 Transform 合成后的 8 列值），父名 `"null"` 映射为 JSON `null`，校验无环；
   - `slots[]` 用公共扩展区 `BoneSlot` 列表（10 个：名字、所属骨骼、默认附件名、`displayIndex`、派生 `blendType`）；
   - `skins[]` 输出皮肤名、其下 Slot/Display 结构，并把 117 组纹理矩形的源图解析到 `res/assets/animate/fuqinyizhou/SF_fuqin_kaishi.png`；子图名保留为 attachment 标识。
4. **动画与关键帧导出建议（兼顾 B1 字段要求与保真）**：
   - `animations[]` 按 `name`（经 `strList[nameIndex]`）、`playTimeMs`（1000/4000/1000）、`nodes[]` 组织；骨骼轨节点与插槽轨节点按 `aniSections`（前 16 个骨骼节点，其后插槽节点）分类挂到对应 bone/slot，同时保留 `nodeName`、`parentIndex`（注明是本动画 `nodes` 下标）和 `lerpType`。
   - 每帧保留 `durationMs` 与 `rawStartTimeMs`，另给运行态 `startTimeMs`（普通帧为原始累加值，末帧为 `playTime`），JSON 数值用 float 输出前消除无意义浮点噪声（如保留 4–6 位小数）但时间轴单调性以容差 `1e-3 ms` 判定。
   - 骨骼轨导出明确键名 `scaleX/rotation/skewY`（或 `skX`）等时务必注明对应的是增量列还是合成后值；建议同时给 `rawData`（原始 8/6 列）和语义字段（`scaleX, skX/rotation, skY, scaleY, x, y, skewX, skewY`），B2 渲染直接按规格卡公式与初始 Transform 合成，避免歧义。
   - 插槽轨导出 `attachmentControl`（原始第 0 列，保留 `-2` 语义）、解析后的 `attachmentName`（非 `-2` 且 `0<=int(v)<len(attachmentNames)` 时给 `attachmentNames[int(v)]`）与 `alpha`；若输出 `visible`，在 schema 说明中写明派生规则，不把 `-2` 当成 false。
   - 补间信息保留 `lerpType`、公共 `interpolationMethod`（0..7 编号数组）或 `lerpType=2` 的展开控制描述（快捷分支标 `linearAll`/`noInterpolationAll`，自定义分支保留 `interData` 原数组），不必在 B1 重实现全部曲线求值，但要保证数据可供 B2 使用。
5. **`isDragonBones`、`isSpine`、`frameRate` 建议显式标注来源**：例如输出 `aniClassName: "DragonBone"`、`isDragonBones: true`（按业务 DragonBones 系导出类名归类的口径说明）、`runtimeIsSpineFlag: true`（`aniClassName != "Dragon"` 的原版公式结果，避免与 Spine 格式混淆），以及 `frameRate: 30` 配合 `frameRateSource: "Templet.parseData default playbackRate (not serialized)"`。
6. **对 T2.2 六项校验的预判与处理**：
   - 第 1、2、3、4、6 条按本报告基线均可直接通过（注意第 4 条用“单调不减 + epsilon”，允许 0 ms 帧；`sk_b1.json` 控制在 20 MB 内很容易，目标关键帧仅 376 个左右汇总值/帧矩阵）；
   - 第 5 条建议同时输出 `webAssetsTsvHit: true`、`versionJsonCrc32: "76e3df86"`、`localPngCrc32: "76e3df86"`、`entriesTsvHit: false` 及原因说明；若上游坚持必须命中 `entries.tsv`，先向上游确认清单口径，不要改数据硬凑。
7. **段二执行纪律**：仍只处理本地这一个目标 `.sk`（和只读核对 PNG CRC），不批量下载 1,412 个 `.sk` 正文；T2.3 头部统计仅在本地已具备 1,412 个头文件或指令另行明确允许 HTTP Range 只读头时才做；不改 `AnimTestScreen.java`，不做 B2 渲染。若正式解析连续 2 次失败，立即停止并回报卡点，不修改格式假设硬凑。
