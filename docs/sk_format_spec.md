# LayaAir `.sk`（`LAYAANIMATION:1.6.0`）二进制格式规格卡（段一）

> 状态：段一侦察规格；覆盖 header、公共参数区、动画节点与关键帧、公共扩展区（骨骼/插槽/皮肤/网格/约束/事件）。
> 本文件对应目标：`SF_fuqin_kaishi.sk`，142,546 B，CRC32 `f15d31ec`。
> 字节序：**小端（little-endian）**。依据：运行库 `Byte` 构造默认 `_xd_ = true`，所有 `DataView.getX(pos, this._xd_)` 均按小端读取（`laya.core.pretty.js` 中 Byte 定义）。例外：`byte/u8` 单字节无字节序。

## 0. 权威来源与版本对齐

### 0.1 第一依据：当前网页客户端实际运行的引擎包

1. 官方入口 `https://web.sanguosha.com/10/pc/index.php`（带 `Referer: https://web.sanguosha.com/10/pc/`）声明：
   `window.layaPack = "laya.sgs"`、`window.layaVersion = "75f034c81"`。
2. loader（`libs/min/sgsGame.min.js?v=deb0222f1`）拼接出实际包 URL：
   **`https://web.sanguosha.com/10/pc/libs/min/laya.sgs?v=75f034c81`**。
3. 该 ZIP 大小 **526,407 B**，实测 ZIP 整体 CRC32 = **`75f034c8`**，与 `layaVersion` 前 8 位一致。
4. 包内 `laya.ani.min.js` 原始大小 72,001 B，格式化阅读副本在本地工作目录 `work/laya/runtime/laya.ani.pretty.js`（**过程文件，不作为交付**）：
   - `AnimationParser01`：行 8–71（主 parse）；
   - `AnimationTemplet`：行 290–445（`parse`、`_calculateKeyFrame`、`getOriginalData`）；
   - 2D 骨骼 `Templet`：行 1455–1706（`_parseTexturePath`、`_parsePublicExtData`、关键字段）。
5. 业务类 `SgsTemplet`（`work/m0/main.pretty.js:25376-25463`）继承 `Laya.Templet`，只覆盖资源清理和生命周期保护，**不重写 `parse`**。

### 0.2 GitHub 开源代码交叉核对

- 用户提示的路径 `src/laya/ani/AnimationTemplet.ts` 在官方 `layabox/LayaAir` 的公开 master 历史中最早见于 2019 年，实际路径为 `src/layaAir/laya/ani/AnimationTemplet.ts`，提交 `4669ab50545cb7b1fca4b4f6d0cc82b9df2b1ef2`：
  - `https://github.com/layabox/LayaAir/blob/4669ab50545cb7b1fca4b4f6d0cc82b9df2b1ef2/src/layaAir/laya/ani/AnimationTemplet.ts`
  - 同目录 `AnimationParser01.ts`、`bone/Templet.ts`、`bone/Skeleton.ts`、`bone/Transform.ts`、`Byte.ts`（Byte 在 `src/layaAir/laya/utils/Byte.ts`）。
  - 该版常量同时包含 `LAYAANIMATION:1.6.0` 和 `1.7.0`；1.6.0 时 `_isParseAudio=false`。
- 更早的 LayaAir **1.6.0 beta Release**（提交 `bbd8442efcc6710a49d2f944dee4f41304f30447`，2016-12-23，仓库镜像 `DemigodRTGX/layaair`）：
  - `src/ani/src/laya/ani/AnimationTemplet.as`
  - `src/ani/src/laya/ani/bone/Templet.as`
  - `src/core/src/laya/utils/Byte.as`
  - `https://github.com/DemigodRTGX/layaair/blob/bbd8442efcc6710a49d2f944dee4f41304f30447/src/ani/src/laya/ani/AnimationTemplet.as`
  - 其 `readUTFString()` 为 `getUint16()` 后 `readUTFBytes(len)`；动画主表、公共参数区和 1.6 公共扩展区字段顺序与当前运行库一致。

**结论**：无需自定义解码；只需严格按原版 1.6 `Templet` 读取。下面若 GitHub 注释与实际运行库代码冲突，**以实际运行库代码行为为准并显式标注**。

---

## 1. 基础类型与通用读取约定

| 类型记号 | 字节数 | 字节序/编码 | 说明与校验 |
|---|---:|---|---|
| `u8` / `byte` | 1 | 无 | `getUint8()`，0..255 |
| `i8` | 1 | 有符号 | `getByte()`，-128..127 |
| `u16` | 2 | LE | `getUint16()`，0..65535 |
| `i16` | 2 | LE | `getInt16()`，-32768..32767 |
| `u32` | 4 | LE | `getUint32()`，0..2^32-1 |
| `i32` | 4 | LE | `getInt32()`，有符号 |
| `f32` | 4 | LE IEEE-754 | `getFloat32()`；动画关键帧中近零值 `|v|<1e-8` 运行时归零（原始字节仍保留） |
| `utf` / `utf16str` | 2 + N | 长度 u16 LE，内容 UTF-8 | `readUTFString()`：**N 是字节数，不含 `\0`**；N=0 返回空串；读前校验 `pos+N<=区尾` |
| `raw[N]` | N | 原字节 | 长度由前置字段 `privateDataLen` 等给出 |

**三个不同的坐标系，段二最容易混淆：**

1. 主文件游标 `reader`：绝对文件偏移 `0 .. fileSize`。
2. `publicRead = new Byte(publicData)`：构造时传入的是切片 `data.slice(publicDataPos, publicExtDataPos)`，因此 `publicRead.pos = keyframeParamsOffset` 的 `keyframeParamsOffset` **相对于公共参数区起点**，换算文件绝对偏移为 `publicDataPos + keyframeParamsOffset`。
3. 公共扩展区游标 `extByte = new Byte(_publicExtData)`：切片为 `data.slice(publicExtDataPos, fileSize)`，内部 `pos` 从 0 开始；换算文件绝对偏移为 `publicExtDataPos + extPos`。

**所有变长结构一览**（详细位置见后表）：
- `utf`：2 字节长度前缀 + 任意 UTF-8 字节；
- 以 `utf` 存储后 `.split("\n")` 的列表：字符串本身有长度前缀，元素由 `\n`（`0x0a`）分隔，**没有元素计数前缀**；末尾若有 `\n`，`split` 会产生末尾空元素；
- 数组/循环：由前置 `u8`、`u16`、`i16` 或 `i32` 计数控制，不同段计数宽度不同，**不能统一按 u16 读**；
- `keyframeWidth`：来自公共参数区 `u16`，决定每帧 `data` 的 `f32` 个数；
- `lerpType=2` 的 `interDataLength`：`u8` 表示本关键帧插值控制区一共包含多少个 `f32` 字（包含第一个控制字 `L`）；对 254/255 两种快捷码源码实际只从文件读取这 1 个控制字 `f32`、不再读取后续 float（见 4.3）；
- `privateDataLen`：`u16` 字节数，后面原样跳过对应数量的字节；
- 网格/蒙皮数组：`bones`、`uvs`、`weights`、`triangles`、`vertices`、`lengths` 各有自己的 `u16` 元素数；元素类型分别为 `u16`、`f32`、`f32`、`u16`、`f32`、`f32`，各不相同。

---

## 2. 文件分区与 Header（读取顺序 1）

整个文件只有一个主游标从 0 顺序读取 Header，随后顺序读取 `aniCount` 个动画块；公共参数区和公共扩展区通过绝对偏移切片访问。

| 顺序 | 字段名 | 类型/长度 | 字节序 | 含义 | 校验点 | 本文件实测 |
|---:|---|---|---|---|---|---|
| 1 | `version` | `utf`（2+19 B） | LE | 格式版本 | 必须支持 `LAYAANIMATION:1.6.0` | offset 0，`u16=19`，文本 `LAYAANIMATION:1.6.0` |
| 2 | `aniClassName` | `utf` | LE | 动画播放器类名 | UTF-8 合法、非超长 | offset 21，`u16=10`，文本 **`DragonBone`**（单数，10 字符） |
| 3 | `strListRaw` | `utf` | LE | 名称字符串池，UTF-8 内部以 `\n` 分隔 | 长度在文件内；UTF-8 合法 | offset 33，`u16=627`，payload 为 `[35, 662)` |
| 3a | `strList` | 内存数组（不额外占字节） | — | `strListRaw.split("\n")` | 非空 | 76 项（名称可重复） |
| 4 | `aniCount` | `u8` | — | 动画块数 | 合理上限，且后续必须恰好落在 `publicDataPos` | offset 662，值 **3** |
| 5 | `publicDataPos` | `u32` | LE | 公共参数区绝对起点 | `headerEnd <= publicDataPos < publicExtDataPos` | offset 663，值 **17457** |
| 6 | `publicExtDataPos` | `u32` | LE | 公共扩展区绝对起点 | `publicDataPos < publicExtDataPos <= fileSize` | offset 667，值 **17753** |
| 7 | `useParent` | `u8` | — | 是否采用对象树数据格式（`!!byte`） | 0/1 | offset 671，值 **0** |

Header 主游标结束于 **672**。随后动画块从 **672** 开始读取。

> **已澄清的视觉误读**：offset 21–22 是 `0a 00`（长度 10）；23–32 是 `"DragonBone"`；offset 33 的 `0x73`（`'s'`）与 offset 34 的 `0x02` 合起来是 `u16 LE = 0x0273 = 627`（字符串表字节长度）。把 21–22 当成“`\n\0` 固定标志”或把 offset 33 的 `s` 当成类名最后一字符，都会导致错位。

### 与类名相关的运行时分支

- `AnimationTemplet` 本身不根据类名选另一套主表解析器；1.6 文件默认进入 Parser01。
- 公共扩展区里源码写 `isSpine = (aniClassName != "Dragon")`，骨骼的 `d` 方向因子取 `isSpine ? -1 : 1`。
- 因本文件类名是 `"DragonBone"`（不等于 `"Dragon"`），运行库分支结果 `isSpineByRuntimeRule = true`、`d = -1`。**不要自作主张把类名改成 `"Dragon"` 或 `"DragonBones"`。**

---

## 3. 动画主表（读取顺序 2：文件区间 `[672, 17457)`）

### 3.1 每个动画块（循环 `ai = 0 .. aniCount-1`）

| 顺序 | 字段名 | 类型 | 字节序 | 含义 | 校验点 |
|---:|---|---|---|---|---|
| 1 | `ani.nameIndex` | `u16` | LE | 动画名在 `strList` 中的下标 | `< strList.length` |
| 2 | `ani.playTime` | `f32` | LE | 动画总时长，**单位毫秒** | 有限数且 `>0` |
| 3 | `ani.boneCount` | `u8` | — | 本动画的 **动画节点（nodes）数**，不一定等于骨骼树骨数 | 本文件为 26 / 24 / 23，包含插槽轨节点 |

注意：源码变量名叫 `boneCount` 和 `nodes`，但骨骼 `Skeleton` 播放时先消费 `srcBoneMatrixArr.length` 个骨骼节点，再消费插槽节点，所以这里的 node 数 = 骨骼变换轨数 + 插槽轨数（本文件 IK/path 轨段均为 0）。

### 3.2 每个动画节点（循环 `j = 0 .. ani.boneCount-1`，主游标顺序读）

| 顺序 | 字段名 | 类型 | 字节序 | 含义 | 校验点 |
|---:|---|---|---|---|---|
| 1 | `node.nameIndex` | `i16` | LE | 节点名在 `strList` 的下标；`<0` 时无名 | 必须 `-1 <= idx < strList.length` |
| 2 | `node.parentIndex` | `i16` | LE | 相对**本动画 `nodes` 数组**的父节点下标，`-1` 无父 | `-1` 或 `0 <= parentIndex < j`（运行库当场引用 `ani.nodes[parentIndex]`，要求已实例化） |
| 3 | `node.lerpType` | `u8` | — | 插值组织模式：0/1 从公共参数区读逐列插值类型，2 每帧自带插值控制流 | 只能 0、1、2 |
| 4 | `node.keyframeParamsOffset` | `u32` | LE | 公共参数区内的**相对偏移** | `publicDataPos + offset + 2 <= publicExtDataPos` |
| — | *跳转到公共参数区读取 node 参数，见 3.3* | — | — | 不推进主文件游标 | — |
| 5 | `node.privateDataLen` | `u16` | LE | 节点私有数据字节数 | `0 <= len <= remaining` |
| 6 | `node.extenData` | `raw[privateDataLen]` | — | 私有数据副本；path 相关节点首字节指示 position/spacing/mix | 主游标前进 `privateDataLen` 字节 |
| 7 | `node.keyframeCount` | `u16` | LE | 关键帧数量 | 允许 0（运行时后续访问需有帧，正式解析建议提示）；本文件节点均非 0 |
| 8 | `node.keyFrames[]` | 循环 `keyframeCount` 次 | 见 4.3 | 关键帧序列 | 每帧按 `keyframeWidth` 读 `f32` |

所有动画主块读完后，主游标必须**精确等于 `publicDataPos`**（本文件实测恰好 17457）。

### 3.3 公共参数区的节点描述子（切片内相对读取）

对每个 node，独立使用 `Byte` 游标定位到公共参数区相对位置 `keyframeParamsOffset`：

| 顺序 | 字段名 | 类型 | 字节序 | 条件/数量 | 含义与校验点 |
|---:|---|---|---|---|---|
| 1 | `keyframeDataCount`（`keyframeWidth`） | `u16` | LE | 1 个 | 每帧 `data` 的 `f32` 列数 `F`；>0；本文件骨骼轨为 8、插槽轨为 6 |
| 2 | `interpolationMethod[k]` | `u8[]` | — | 仅 `lerpType` 为 0 或 1 时读 `F` 个 | 每个值是 `interpolation[]` 函数表下标，须在 **0..7**；`lerpType=2` 时**不读这 F 个字节** |

公共参数区是**按偏移随机访问的描述子池**，不同 node 可指向相同或重叠区间，因此不能假设每个字节只被顺序读一次。本文件 296 B 公共参数区被各节点描述子区间的并集覆盖 **296/296 B**，未引用 **0 B**。

---

## 4. 关键帧段与补间（重点）

### 4.1 补间函数编号表

运行库 `AnimationTemplet.interpolation` 静态数组顺序固定：

| 编号 | 运行时名称 | 每次函数调用消耗的 `interData` 元素数（返回值） | 输出的数据列数（dataIndex 增量由外层另算，见 4.4） | 含义/参数 |
|---:|---|---:|---:|---|
| 0 | `Linear` | 1 | 1 | 线性：`data + dt * dData` |
| 1 | `Quaternion` | 1 | 4（函数内部写 4 元数） | 四元数 slerp（2D 本文件未使用） |
| 2 | `Angle` | 1 | 0（空实现） | 角度插值占位，返回 0 |
| 3 | `Radians` | 1 | 0（空实现） | 弧度插值占位，返回 0 |
| 4 | `Matrix4x4` | 1 | 16（连续写 16 个） | 矩阵线性插值 |
| 5 | `NoInterpolation` | 1 | 1 | 直接取当前帧 `data` |
| 6 | `Bezier` | **5** | 1 | 后跟 4 个 `f32`（或数组元素）作为贝塞尔控制参数 `x0,y0,x1,y1`；比例 `dt/duration` |
| 7 | `BezierOffset` | **9** | 1 | 后跟 8 个值：`[x0,y0,x1,y1,start,d,offTime,allTime]` |

### 4.2 主关键帧记录（主游标顺序）

`node.lerpType == 0` 或 `1` 时，每帧字节结构相同：

| 顺序 | 字段名 | 类型/字节数 | 字节序 | 含义 | 校验点 |
|---:|---|---|---|---|---|
| 1 | `duration` | `f32`（4 B） | LE | 当前帧到下一帧的持续时间，单位 **ms**；原始 `startTime = 之前所有 duration 之和` | 有限数、`>=0`；允许 `0ms` 帧（本文件实测有 73 个 `0.0` 帧），时间轴非降 |
| 2 | `data[0..F-1]` | `f32 × F` | LE | 本帧 F 个属性/变换分量 | `F = keyframeWidth`；解析时记录原始值，近零清理由运行时另行处理 |

其中 `F` 不在每帧重复存储，而是来自该 node 的公共参数描述子。

### 4.3 `lerpType == 2`（逐帧私有插值）的附加字段顺序

严格按源码执行顺序读取，**注意顺序不是先 length 后纯数组那么简单**：

| 顺序 | 字段名 | 类型 | 字节序 | 读取条件与行为 | 校验点 |
|---:|---|---|---|---|---|
| 1 | `duration` | `f32` | LE | 同 4.2，先读 duration | `>=0`，有限 |
| 2 | `interDataLength`（记 `U`） | `u8` | — | 插值数据长度参数 | 本文件均 `>=1`；为 0 时下一读取仍会发生，正式解析按失同步处理 |
| 3 | `L = firstFloat` | `f32` | LE | 无条件读取的第一个 `f32` | 分支判断值（比较 254、255，其余作为第一个控制类型值） |
| 3a | 快捷分支 `L == 254` | 不读额外字节 | — | 内存 `interpolationData` 填 `F` 个 **0**（全线性） | `interDataLength` 不从文件中扣减浮点个数，源码此处就是只读了 `L` |
| 3b | 快捷分支 `L == 255` | 不读额外字节 | — | 内存 `interpolationData` 填 `F` 个 **5**（全不插值） | 同上 |
| 3c | 默认分支（`L` 非 254/255） | `f32 × (U-1)` | LE | 先 `push(L)`，再执行 `for (m=1; m<U; m++)` 读 `U-1` 个 `f32`；最终内存数组为 `[L, float_2, ..., float_U]`，逻辑长度 `U` | `U` 必须与后续控制流步进匹配；总消费 `U` 个 `f32`（含 `L`） |
| 4 | `data[0..F-1]` | `f32 × F` | LE | 关键帧属性值 | `F=keyframeWidth` |

**不要误解 U 的含义**：源码写法是“先读 1 个 float 到 `L`，默认分支再循环 `m=1; m<U; m++` 读 `U-1` 个”，所以默认分支总共从文件消费 **`U` 个 float32（4U 字节）**，而不是 `4 + 4U` 字节，也不是 `interDataLength` 个字节。

本文件 `interData[0]` 原始首值分布：`5.0` 42 次、`254.0` 40 次、`255.0` 17 次、`0.0` 29 次、`6.0` 11 次（含贝塞尔 `type=6` 的自定义曲线帧）。正式解析器若要展示可读的关键帧补间参数，建议同时保存：
- 原始分支类型（`linearAll / noneAll / customWords`）与 `interData` 展开数组；
- 按控制流解析后的每列插值条目，避免 B2 自己再解一遍可变步长数组。

### 4.4 运行时内存后处理（不额外占文件字节）

段二输出 JSON 时，建议把这些派生值与原始字段分开标注：

1. **原始 `startTime`**：从 0 开始累加前面所有 `duration`（float32 累加有微小误差，例如 1000ms 被累成 `999.99997`）。
2. **运行库最后一帧 `startTime` 覆盖**：循环结束后，运行库执行 `最后一帧.startTime = ani.playTime`（`laya.ani.pretty.js:59`）。因此如果导出运行态时间轴，最后一帧用 `ani.playTime`；如果忠实还原序列化数据，则同时保留 `rawStartTime`。
3. **`dData` 与 `nextData`**：`_calculateKeyFrame` 临时令 `keyFrames[keyframeCount] = keyFrames[0]`（**下一帧环绕到第 0 帧**，不是 `nextData=0`），对每帧每列计算：
   - `duration == 0` 时 `dData = 0`；
   - 否则 `dData = (next.data - cur.data) / duration`；
   - `nextData = next.data`（最后一帧指向第 0 帧的数据）；
   - 最后将数组长度减回 `keyframeCount`。
4. **`lerpType=0` 分支细节**：反序列化时 `lerpType` 0 和 1 都读取了 `F` 个插值编号；在 `getOriginalData` 中，`if (lerpType)` 为假时会走 `else`，同样使用已保存的 `node.interpolationMethod[]` 逐列插值。注释写“0 为不插值”不等于忽略这 F 列插值编号。
5. **mode=2 控制流步进**：运行时遍历 `interpolationData` 的下标 `j`（步长由编号 1/5/9 等返回值决定），另用 `dataIndex` 指向 `data[]`；每处理完一个插值项 `dataIndex++`，而不是统一跳 `keyframeWidth`。对 type 6 参数从 `interData[j+1 .. j+4]` 取，函数步进返回 5；type 7 取 8 个参数，步进返回 9。

### 4.5 关键帧 `data[]` 各列的语义（2D 骨骼轨与插槽轨）

此映射不在单条关键帧记录里重复标注，而由节点所属类别（来自公共扩展区 `aniSectionDic` 分段表）和 `tMatrixDataLen` 决定：

#### A. 骨骼变换轨（`aniSectionArr[0]` 个节点）

`Skeleton` 代码顺序消费：

| 列 | 字段含义 | 与初始 Transform 的合成公式 | 单位/备注 |
|---:|---|---|---|
| 0 | `scX` | `result.scX = src.scX * data[0]` | 乘法缩放因子（本文件约 0.407..1.459） |
| 1 | `skX` | `result.skX = src.skX + data[1]` | 旋转角，**角度制**（Transform 应用矩阵时乘 `Math.PI/180`） |
| 2 | `skY` | `result.skY = src.skY + data[2]` | 角度制（本文件与 skX 同范围） |
| 3 | `scY` | `result.scY = src.scY * data[3]` | 乘法缩放因子 |
| 4 | `x` | `result.x = src.x + data[4]` | 平移偏移，像素/逻辑单位 |
| 5 | `y` | `result.y = src.y + data[5]` | 平移偏移 |
| 6 | `skewX` | `result.skewX = src.skewX + data[6]` | **仅 `tMatrixDataLen == 8`** 存在；角度制，矩阵化时乘 π/180 |
| 7 | `skewY` | `result.skewY = src.skewY + data[7]` | 同上；本文件第 6、7 列全为 0 |

本文件骨骼轨宽 **8**（共 48 个骨骼轨节点）。

#### B. 插槽轨（随后 `aniSectionArr[1]` 个节点）

| 列 | 字段含义 | 运行时行为 | 校验/实测 |
|---:|---|---|---|
| 0 | 附件/显示项控制值 | 若非 NaN 且 `!= -2`，调用 `showDisplayByName(attachmentNames[intValue])`（无 attachmentNames 时按索引）；`-2` 表示保持当前显示项、不切换 | 本文件范围 `-2..117`，有 116 个离散值；**不是 bool visible** |
| 1 | `alpha` | 若非 NaN，作为插槽 alpha 传给绘制；NaN 时走默认 alpha | 本文件范围 0..1 |
| 2..5 | 预留 4 格 | `Skeleton` 中直接 `tStartIndex += 4` 跳过 | 本文件四列全为 0 |

本文件插槽轨宽 **6**（共 25 个插槽轨节点；对应分段表第二项之和也是 25）。

---

## 5. 公共扩展区 `_publicExtData`（从 `publicExtDataPos` 顺序读到文件尾）

以下所有偏移均相对 `publicExtDataPos`（本文件 `E0=17753`）计算。所有读取都使用同一个连续游标 `extByte`，读完最后一个字节必须恰好等于文件大小。

### 5.1 纹理图集子图与分段表

| 顺序 | 字段名 | 类型 | 字节序 | 读取条件/数量 | 含义与校验点 |
|---:|---|---|---|---|---|
| 1 | `tTextureLen` | `i32` | LE | 1 个 | 纹理子图组数 `C`（注意不是 u8/u16）；`>=0`，本文件 **117** |
| 2 | `tTextureName` | `utf` | LE | 1 个 | UTF-8 字符串，按 `\n` 分为 `nameArr`；长度至少 `2*C` |
| 3 | 每组源图路径与矩形 | 循环见下 | LE | 重复 `C` 次 | 第 `i` 组源路径取 `nameArr[2*i]`（不带前缀），子图名取 `nameArr[2*i+1]` |
| 3a | `tX, tY, tWidth, tHeight` | `f32 × 4` | LE | 每组 4 个 | 源图上的裁剪矩形；尺寸 >0 |
| 3b | `tFrameX, tFrameY, tFrameWidth, tFrameHeight` | `f32 × 4` | LE | 每组 4 个 | 原始画布框；运行库对 NaN 做默认替换（前两项默认 0，后两项默认 tWidth/tHeight），裁剪时使用 `-tFrameX, -tFrameY` |

本文件 117 组的 `nameArr[2*i]` **全部是 `SF_fuqin_kaishi.png`**；拼接到文件目录后为 `res/assets/animate/fuqinyizhou/SF_fuqin_kaishi.png`。子图名（如 `anniu/lg_huo_00`）是附件/子贴图标识，**不是外部 PNG 文件名**。

| 顺序 | 字段名 | 类型 | 字节序 | 数量 | 含义与校验点 |
|---:|---|---|---|---|---|
| 4 | `tAniCount` | `u16` | LE | 1 | 分段表条目数，应等于 `aniCount`（本文件 3） |
| 5 | `tSectionArr[i]` | `u16 × 4` | LE | 每组 4 个，共 `tAniCount` 组 | `[骨骼轨节点数, 插槽轨节点数, IK 轨节点数, Path 轨节点数]`；四项之和应等于对应动画的 `node.boneCount` |

实测 `aniSectionDic`：`[[16,10,0,0], [16,8,0,0], [16,7,0,0]]`。

### 5.2 骨骼树与初始 Transform

| 顺序 | 字段名 | 类型 | 字节序 | 数量/条件 | 含义与校验点 |
|---:|---|---|---|---|---|
| 1 | `tBoneLen` | `i16` | LE | 1 | 骨骼数 `B`；本文件 **16** |
| 2 | `bones[i].name` | `utf` | LE | 每骨骼 1 | 骨骼名，唯一 |
| 3 | `bones[i].parentName` | `utf` | LE | 每骨骼 1 | 父骨名；根骨本文件为字面量字符串 **`"null"`** |
| 4 | `bones[i].length` | `f32` | LE | 每骨骼 1 | 骨长 |
| 5 | `disableInheritRotation` | `byte`（源码 `getByte`） | — | 每骨骼 1 | `==1` 时 `inheritRotation=false` |
| 6 | `disableInheritScale` | `byte` | — | 每骨骼 1 | `==1` 时 `inheritScale=false` |
| — | 树连接规则（派生） | — | — | 无字节 | 源码用已建立的字典 `boneDic[parentName]` 连接；根骨（第一个）或父名查不到时赋给 `mRootBone`；父引用应在前面已出现以保证父树无环 |

本文件骨骼树实测 16 根：第 0 根 `root`（父 `"null"`），第 1 根 `sf`（父 `root`），其余父引用均能在先前骨骼中找到，无环、无重名。

| 顺序 | 字段名 | 类型 | 字节序 | 含义与校验点 |
|---:|---|---|---|---|
| 7 | `tMatrixDataLen` | `u16` | LE | **每个初始 Transform 的 float 个数**（6 或 8），不是字节数；本文件 **8** |
| 8 | `tLen` | `u16` | LE | 初始矩阵区总 float 个数（不是字节数）；矩阵数 `Q = floor(tLen / tMatrixDataLen)`，要求整除且 `Q` 应等于 `B`；本文件 `tLen=128`，`Q=16` |
| 9 | `srcTransforms[q]` | `f32 × tMatrixDataLen` | LE | 按顺序 `scX, skX, skY, scY, x, y`；当 `tMatrixDataLen==8` 再读 `skewX, skewY`；赋给第 q 根骨骼 |

### 5.3 IK、Transform、Path 约束（本文件三者计数均为 0，但格式必须支持）

#### IK（外层计数 `u16`）

每个 IK 约束按序：
- `tIkBoneLen: u16`；
- 循环 `tIkBoneLen` 次：`boneName: utf`，然后 `boneIndex: i16`；
- `name: utf`、`targetBoneName: utf`、`targetBoneIndex: i16`、`bendDirection: f32`、`mix: f32`。

#### Transform 约束（外层计数 `u16`）

每个约束按序：
- `tTfBoneLen: u16`；
- 循环 `tTfBoneLen` 次：`boneIndex: i16`；
- `name: utf`（源码此处调用 `getUTFString`，与 `readUTFString` 完全等价）；
- `targetIndex: i16`；
- **10 个 `f32`**，顺序：`rotateMix, translateMix, scaleMix, shearMix, offsetRotation, offsetX, offsetY, offsetScaleX, offsetScaleY, offsetShearY`。

#### Path 约束（外层计数 `u16`）

每个约束按序：
- `name: utf`；
- `tPathBoneLen: u16`，循环读取 `boneIndex: i16 × tPathBoneLen`；
- 4 个 `utf`：`target, positionMode, spacingMode, rotateMode`；
- 5 个 `f32`：`offsetRotation, position, spacing, rotateMix, translateMix`。

### 5.4 顶点 Deform 动画（外层计数 `i16`，本文件 = 3）

嵌套变长结构，每一层计数宽度不同，**必须严格按下面宽度**：

1. `tDeformAniLen: i16`（本文件 3）：
   - 循环 `i`：`tDeformSkinLen: u8`（皮肤数）：
     - 循环 `f`：`skinName: utf`，然后 `tDeformSlotLen: i16`：
       - 循环 `j`：`tDeformSlotDisplayLen: i16`：
         - 循环 `k`：
           - `slotIndex: i16`
           - `attachment: utf`（源码 `getUTFString`）
           - `tDeformTimeLen: i16`（关键时间点数）
           - 循环 `l`：
             - `tween: u8`（`==1` 为 true，否则 false）
             - `time: f32`
             - `tDeformVecticesLen: i16`（顶点分量数）
             - `vertices: f32 × tDeformVecticesLen`

### 5.5 DrawOrder、Event、AttachmentNames（本文件分别为 3、3、118）

#### DrawOrder（外层 `tDrawOrderAniLen: i16`）

- 循环 `i`：`tDrawOrderLen: i16`（时间线条目数）：
  - 循环 `j`：`time: f32`，然后 `tDoLen: i16`，再读 `drawOrder: i16 × tDoLen`。

#### Event（外层 `tEventAniLen: i16`）

- 循环 `i`：`tEventLen: i16`：
  - 循环 `j`：
    - `name: utf`
    - **仅当 `_isParseAudio` 为 true（版本为 `LAYAANIMATION:1.7.0`）才读 `audioValue: utf`**；本文件是 1.6.0，所以**不读这个字段**；
    - `intValue: i32`、`floatValue: f32`、`stringValue: utf`、`time: f32`。

#### AttachmentNames（外层 `tAttachmentLen: i16`）

- 若 `tAttachmentLen > 0`：连续读 `tAttachmentLen` 个 `utf`；本文件 **118** 个。
- 插槽关键帧第 0 列的非 -2 数值就是索引这个数组，再映射到插槽的显示对象名称。这个间接层解释了为什么插槽第 0 列范围是 -2..117，而单个插槽显示对象数只有十几个。

### 5.6 插槽（BoneSlot）列表

| 顺序 | 字段名 | 类型 | 字节序 | 数量 | 含义与校验点 |
|---:|---|---|---|---|---|
| 1 | `tBoneSlotLen` | `i16` | LE | 1 | 插槽数，本文件 **10** |
| 2 | `slot.name` | `utf` | LE | 每插槽 1 | 插槽名（字典键） |
| 3 | `slot.parent` | `utf` | LE | 每插槽 1 | 所属骨骼名，应能在骨骼字典找到 |
| 4 | `slot.attachmentName` | `utf` | LE | 每插槽 1 | 默认附件名 |
| 5 | `srcDisplayIndex`（同时赋 `displayIndex`） | `i16` | LE | 每插槽 1 | 默认显示索引 |

运行库额外根据名字计算 `blendType`：`parent` 含 `_bl_add` 或 `name` 含 `_bl_add` 时 `blendType=1`；若 `name` 含 `_blend_`，取该子串后面的整数。这是派生字段，不在磁盘上单独占字节。

### 5.7 Skin / Slot / Display / Mesh 蒙皮段（变长重灾区）

先读一个**名称字符串表**和若干 8 位/16 位计数，皮肤名、插槽名、显示名、附件名都从名称表中按下标顺序消耗，而不是在每处写 `utf`：

1. `tNameString: utf` → `nameArray = tNameString.split("\n")`。
2. `tSkinDataLen: u8`（本文件 **1**）。
3. 循环 `i = 0 .. tSkinDataLen-1`（Skin）：
   - `skin.name = nameArray[nameCursor++]`（不占额外名字字节）；
   - `tSlotDataLen: u8`；
   - 循环 `j`（Slot）：
     - `slot.name = nameArray[nameCursor++]`；
     - `tDisplayDataLen: u8`；
     - 循环 `k`（Display）：
       - `display.name = nameArray[nameCursor++]`；
       - `display.attachmentName = nameArray[nameCursor++]`；
       - `transform: f32 × 6`（`scX, skX, skY, scY, x, y`）；
       - `width: f32`、`height: f32`；
       - `type: u8`、`verLen: u16`；
       - `tBoneLen: u16` → `boneIds: u16 × tBoneLen`；
       - `tUvLen: u16` → `uvs: f32 × tUvLen`；
       - `tWeightLen: u16` → `weights: f32 × tWeightLen`；
       - `tTriangleLen: u16` → `triangles: u16 × tTriangleLen`；
       - `tVerticeLen: u16` → `vertices: f32 × tVerticeLen`；
       - `tLengthLen: u16` → `lengths: f32 × tLengthLen`。

本文件实测：皮肤 **1**，Display 总数 **120**（跨皮肤/插槽累加），名称表 `split("\n")` 得到 **252** 项，实际消费 **251** 项；原因是名称表末尾自带 `\n`，最后一项是空字符串，属正常编码特征。

### 5.8 收尾字段

- `tReverse: u8`：本文件值 **1**，运行库据此给根骨设置 Y 翻转矩阵 `Matrix(1,0,0,-1,0,0)`。
- 其后**必须剩余 0 字节**（本文件结束偏移 142546，剩余 0）。

---

## 6. `frameRate`、时长与播放参数的边界说明

用户期望段二 JSON 里有 `frameRate`，但 **1.6.0 `.sk` 的序列化字段中没有独立的 `frameRate` 字段**：

- `parse()` 读取的是 `playTime`（ms）和各帧 `duration`（ms）；
- `Templet.parseData(texture, skeletonData, playbackRate = 30)` 的第三参数 `playbackRate` 存入 `_rate`，默认 **30**；
- `AnimationPlayer` 自身的 `cacheFrameRate` 默认 **60**（`laya.ani.pretty.js` 构造函数），属于播放器缓存采样率；
- `Skeleton` 源码通过 `getAniDuration(...) / 1000 * cacheFrameRate` 把 ms 时长换算为秒与帧数。

因此建议段二 JSON 的 `frameRate` 明确写为**来源标注的对象**（例如 `{"value":30,"source":"Templet.parseData default playbackRate, not serialized"}`），或若保持数值字段则置 30 并在报告注明默认值；不要把关键帧间隔当成固定帧率字段——本文件关键帧间隔既有 33.3/33.4ms，也有 500、1000、33ms、0ms 等多种值。

---

## 7. 与段二自洽校验直接相关的预期基线

| 校验项 | 本文件预期 | 注意点 |
|---|---|---|
| 文件大小 / CRC32 | 142,546 B / `f15d31ec` | 探针已核实 |
| version / class | `LAYAANIMATION:1.6.0` / `DragonBone` | 不是 `"DragonBones"` |
| aniCount / 动画名 / 时长 | 3 / `play` 1000ms、`play2` 4000ms、`play3` 1000ms | 每个 `playTime > 0` |
| 每动画 node 数 | 26、24、23 | 与分段表四项之和完全一致 |
| 骨骼树 bone 数 | 16（父 `"null"` 为根，无环） | 不等于动画 node 数 |
| 插槽数 / 皮肤数 / Display 数 | 10 / 1 / 120 | skin 名称来自字符串表 |
| 初始 Transform 数 | 16（`tMatrixDataLen=8`，`tLen=128`） | 6/8 个 float，不要按字节除 |
| 主关键帧时间轴 | 非降（允许 0ms 帧） | 原始累加浮点误差可用小 epsilon 比较；运行态末帧 startTime 改为 playTime |
| 读到文件尾 | 动画表止于 17457；扩展区止于 142546；剩余 0 | 两个独立对齐检查 |
| 外部 PNG | 唯一源图 `res/assets/animate/fuqinyizhou/SF_fuqin_kaishi.png`，CRC `76e3df86` | 117 组都指这一张 PNG；子图名不是 PNG 文件名 |
