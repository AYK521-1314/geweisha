# R2 · B1 `.sk` 正式解析器报告（段二 / B1 MVP）

> 结论：**B1 MVP 完成，六项自洽校验与段一锚点核对全部通过。**
> 目标文件：`SF_fuqin_kaishi.sk`（142,546 B，CRC32 `f15d31ec`）。未做 B2 渲染，未修改 `AnimTestScreen.java`，未做 T2.3（1,412 个 `.sk` 头部统计），未联网下载任何资源。

## 1. 产物与复现方式

| 产物 | 路径 | 说明 |
|---|---|---|
| 正式解析器 | `tools/sk_parse.py` | 直接 `from sk_probe import Cursor, ProbeError, ...` 复用探针的小端数值、`u16` 长度 UTF-8、边界与有限 float 检查；用无落盘的空打点 Sink 替代 TSV 记录，避免 4 万行调试数据开销；禁用字节码写入，不新增 `__pycache__` 文件 |
| 解析 JSON | `sk_b1.json`（工作区根目录 `/workspace/sk_b1.json`） | 紧凑 UTF-8 JSON，`json.dumps(..., allow_nan=False)` 序列化；落盘后又回读反序列化验证 |
| 本报告 | `docs/sk_b1_report.md` | 统计、六项校验、锚点对比、风险清单 |

复现命令（只读本地 `.sk` 和本地清单/PNG，默认校验大小与 CRC32）：

```bash
python3 /workspace/tools/sk_parse.py
# 可选：-o 指定输出路径；解析、六项校验或锚点核对任一不通过时不写出正式 JSON，退出码 1 或 2
```

## 2. JSON 结构与字段口径

顶层头信息字段（按要求平铺在 JSON 根对象）：

- `source = "SF_fuqin_kaishi.sk"`、`bytes = 142546`、`crc32 = "f15d31ec"`、`version = "LAYAANIMATION:1.6.0"`、`className = "DragonBone"`；
- `frameRate = 30`，`frameRateSource` 明确注明：`Templet.playbackRate / parseData playbackRate default = 30 (not serialized in file)`（文件内未序列化该字段）；
- 辅助口径字段：`isDragonBones = true`（业务类名 DragonBone 系），同时保留 `runtimeIsSpineFlag = (className != "Dragon") = true` 及 `header`（`aniCount/publicDataPos/publicExtDataPos/useParent/yReverse` 等），避免与运行库内部布尔变量名混淆。

各数组结构：

| 数组 | 字段与口径 |
|---|---|
| `bones[]`（16） | `name`、父索引 `parent`（根 = `-1`）、`parentName`、`length`、`inheritRotation/inheritScale`、初始 `transform`：`{x, y, scaleX, scaleY, skewX, skewY}`，并额外保留原 Transform 的旋转分量 `skX/skY`（源顺序为 `scX, skX, skY, scY, x, y, skewX, skewY`） |
| `slots[]`（10） | `name`、`bone`（所属骨骼名字符串引用）+ `boneIndex`（骨骼下标）；初始属性：`attachmentName`、`displayIndex`、`blendType`（按运行库名字规则推导）及运行库默认 `alpha = 1` |
| `skins[]`（1） | 保留骨骼蒙皮结构：皮肤 `name`（`"default"`）、其下 `slots[].displays[]`（共 120 个 Display，含名称、附件名、初始 6 列变换、宽高、类型与匹配到的 `subTextureIndex`）。同时每个皮肤对象带 `subTextures[]`（117 组），逐项给出**子图名 `name` 与贴图文件名 `textureFile`（及完整 `texturePath`）**，这样既满足“每组子图名+贴图文件名”，又保证 `len(skins) == 1` 皮肤锚点不冲突 |
| `animations[]`（3） | `name`、`durationMs`、`nodeCount`、`keyframeCount`、`nodes[]`。节点含 `name`、`parentIndex`（相对本动画 nodes 下标）、`trackType`（按 `aniSections` 分段判定：`bone`/`slot`）、`keyframeWidth`、`lerpType`、`interpolationIds/Names`、`keyframeCount` 与 `keyframes[]` |
| 关键帧 `keyframes[]` | 公共字段：`timeMs`（运行态 `startTime`：按 `duration` 累加，每节点末帧按运行库规则置为 `playTime`）、`durationMs`（毫秒）、`tweenType`（`Linear`/`NoInterpolation`/`mixed`/`custom`，`mixed` 附 `interpolationIds`，`custom` 附原始展开 `interData` 供 B2 求贝塞尔曲线）。骨骼轨（宽 8）输出 `transform`（`scaleX, skX, skY, scaleY, x, y, skewX, skewY`）；插槽轨（宽 6）输出 `attachmentIndexControl`（第 0 列原值，`-2` = 不切换附件）、解析到的 `attachmentName`（`-2` 时为 `null`）和第 1 列 `alpha`。**没有把第 0 列写成 bool `visible`** |

补充：顶层还保留 `attachmentNames`（118 个，供还原插槽切换）、`textureCheck`（贴图对账证据）和 `constraintsSummary`（IK/Transform/Path 均为 0，Deform/DrawOrder/Event 各 3）。

## 3. JSON 统计

| 指标 | 实测值 |
|---|---:|
| `sk_b1.json` 文件大小 | **116,585 B**（**0.111184 MiB**，约为 20 MiB 上限的 0.56%） |
| 源文件大小 / CRC32 | 142,546 B / `f15d31ec` |
| `frameRate` / 来源 | 30 / `Templet.playbackRate`（`parseData` 默认 `playbackRate`）默认值，未序列化 |
| 骨骼数 / 插槽数 / 皮肤数 | **16 / 10 / 1** |
| Display 总数 | **120**（59 个 type=0 非零尺寸；61 个 type=1 宽高为 0） |
| 子图纹理组 `subTextures` | **117** 组，唯一源贴图文件 `SF_fuqin_kaishi.png` |
| `attachmentNames` 数量 | **118** |
| 动画数 / 总节点数 / 关键帧总数 | **3 / 73 / 376**（骨骼轨节点 48 个全部为 `lerpType=2`、宽 8；插槽轨节点 25 个全部为 `lerpType=1`、宽 6） |
| 关键帧 `tweenType` 分布 | `mixed` 237、`custom` 82、`Linear` 40（L=254 快捷码）、`NoInterpolation` 17（L=255 快捷码） |
| 关键帧 `durationMs == 0` 的帧数 | **73**（其中每节点末帧覆盖 `startTime=playTime` 后常形成 0 ms 收尾帧） |
| 最长动画 | `play2`，**4000 ms** |

## 4. 六项自洽校验结果表（全过）

| # | 校验项 | 结果 | 实测证据 |
|---:|---|---|---|
| 1 | 读至文件尾剩余 0 B | ✅ 通过 | 公共扩展区结束偏移 **142546** = 文件大小，剩余 **0 B**；动画主表结束 **17457** = `publicDataPos`（无遗留或越界） |
| 2 | 骨骼父索引合法无环 | ✅ 通过 | 16 根骨骼 `parent` 均为 `-1` 或先前骨骼合法下标（根 `root` 的 `"null"` 映射为 `-1`）；对每个节点做祖先链遍历均无环，落盘 JSON 独立复核也通过 |
| 3 | `animations` 数 ≥1 且时长 >0 | ✅ 通过 | 共 **3** 个：`play` 1000 ms、`play2` 4000 ms、`play3` 1000 ms，均 >0 |
| 4 | 每节点关键帧时间轴单调不减 | ✅ 通过 | 检查 **73** 个节点、**376** 帧（含内部未四舍五入累加值校验与落盘 `timeMs` 复核），非单调节点数 **0**；允许 0 ms 帧相等 |
| 5 | 贴图名在 `web_assets.tsv` 与 `version.json` 均命中且 PNG CRC=`76e3df86` | ✅ 通过 | 完整路径 `res/assets/animate/fuqinyizhou/SF_fuqin_kaishi.png`：`web_assets.tsv` 精确命中 **1/1**；`version.json` 对应值 **`76e3df86`**；本地 PNG 实测 CRC32 **`76e3df86`**（PNG 未下载、未解码）。`entries.tsv` 命中 **0** 次，已如实记录于 JSON `textureCheck`，属 APK 清单口径差异的正常现象，未做硬凑 |
| 6 | JSON 可序列化且 <20MB | ✅ 通过 | `json.dumps(ensure_ascii=False, allow_nan=False)` 成功；落盘 UTF-8 大小 **116,585 B < 20,971,520 B**，并已回读 `json.loads` 验证 |

### 附加：异常/失同步安全测试（临时目录执行，已自动清理）

| 测试 | 预期 | 实测 |
|---|---|---|
| 篡改任一字节后不加 `--skip-crc-check` | CRC32 预检拦截，退出码非 0，不写输出 JSON | 退出码 **2**，`o1.json` **未生成** |
| 篡改 `strList` 长度为 `ff ff` 并加 `--skip-crc-check` | 深层失同步立即停，报卡点偏移与上下文，不写残缺 JSON | 退出码 **2**，报错偏移 **35 (`0x23`)** UTF-8 解码失败并打印上下文 hex，`o2.json` **未生成** |

## 5. 与段一锚点对比表（全一致）

| 锚点项 | 段一实测（期望） | 段二 `sk_b1.json` 实测 | 一致 |
|---|---:|---:|---|
| 骨骼 `bones[]` | 16 | 16 | ✅ |
| 插槽 `slots[]` | 10 | 10 | ✅ |
| 皮肤 `skins[]` | 1 | 1 | ✅ |
| Display 总数 | 120 | 120 | ✅ |
| `play` `durationMs` | 1000 | 1000 | ✅ |
| `play` 节点数 | 26 | 26 | ✅ |
| `play` 关键帧总数 | 93 | 93 | ✅ |
| `play2` `durationMs` | 4000 | 4000 | ✅ |
| `play2` 节点数 | 24 | 24 | ✅ |
| `play2` 关键帧总数 | 216 | 216 | ✅ |
| `play3` `durationMs` | 1000 | 1000 | ✅ |
| `play3` 节点数 | 23 | 23 | ✅ |
| `play3` 关键帧总数 | 67 | 67 | ✅ |

另核对：三个动画中，前 16 个 `trackType="bone"` 节点的名字与骨骼树 16 根骨骼顺序**逐一相同**（`play` 第 17 个节点起才是插槽轨），后续 B2 可按此稳定绑定骨骼和插槽。

## 6. 遗留风险与给 B2 的建议

1. **1/120 个 Display 未匹配到子图纹理（119/120 已匹配）**：插槽 `lg_huo` 下有一个 Display 名为 `anniu/lg_huo_0`（`type=1`、`width=height=0`、`verLen=0`），它既不在 117 个图集子图名中，也不在 118 个 `attachmentNames` 中（图集中存在的是 `anniu/lg_huo_00` 及 `_01.._59`）。已在 JSON 中如实标 `subTextureIndex: -1`。因其宽高为 0 且疑似虚拟/空显示项，建议 B2 默认跳过 `subTextureIndex < 0` 或零尺寸 Display，并在接入官方画面对照时留意该节点是否承担特殊逻辑（不擅自改名硬配到 `_00`）。
2. **末帧 0 ms 时长与时间覆盖**：运行库把每节点最后一帧 `startTime` 覆盖为 `ani.playTime`，导致末帧 `durationMs` 常为 0（本文件共 73 个 0 ms 帧）。B2 采样时若用 `(t - startTime) / durationMs`，必须对 `durationMs == 0` 特判（运行库此时 `dData=0`），避免除零；同时 `timeMs` 是毫秒，不是秒或帧号。
3. **插槽可见性与附件切换的建模**：`attachmentIndexControl = -2` 表示“沿用上一显示项”，不是隐藏；非 `-2` 时本解析器已给出 `attachmentName`（范围 `-2..117`，另有 `attachmentNames` 全表）。B2 跨帧保持当前附件状态，并在 alpha=0（如 `play` 中 `di` 初始 alpha 为 0）时做透明绘制或跳过绘制；不要把 `-2` 当 `visible=false`。
4. **变换分量含义**：关键帧 `transform` 是相对初始 Transform 的增量/倍率（`scaleX/scaleY` 相乘，`skX/skY/x/y/skewX/skewY` 相加，角度为度）；骨骼 `transform` 初始值里 `skX` 是旋转角，`skewX/skewY` 是额外斜切角（本文件初始 `skX/skY/skewX/skewY` 全为 0，但动画 `skX` 非 0）。最终矩阵合成顺序需与 Laya `Transform.getMatrix()` 对齐（scale → skew → rotate → translate，另受 `yReverse=1` 与运行库 `d=-1` 影响），这一点应在 B2 首帧对照时重点校验。
5. **补间求值尚未替 B2 执行**：本 MVP 忠实导出 `tweenType`、公共 `interpolationIds`（编号 5 = `NoInterpolation`、0 = `Linear`）和自定义帧的 `interData`（含 type 6 贝塞尔的 5 字步长参数）。B2 若直接线性插值会丢失 `NoInterpolation`（附件切换常用的跳变）与贝塞尔曲线效果；建议 B2 先实现编号 0/5 和 `interData` 的 type 6 即可覆盖本文件绝大多数情形。
6. **范围外未做事项**：未与官方网页客户端做像素级渲染对照；未做 B2 渲染；未做 T2.3（1,412 个 `.sk` 头部统计）；其他 `.sk` 若有 IK/TF/Path 约束非零、宽非 8/6 的特殊轨或 1.7.0 音频字段，超出当前 B1 MVP 已实测范围（代码保留了相应段读取结构，但未在其他文件实测）。
