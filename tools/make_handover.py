#!/usr/bin/env python3
# 用法：python3 tools/make_handover.py --help（参数与默认值详见脚本 argparse/顶部常量；资源下载须带 Referer 并校验 CRC32）
"""Build a reproducible handover ZIP, SHA256 files and 90 MiB split volumes (H1-H4).

Usage:
    python3 /workspace/tools/make_handover.py
    python3 /workspace/tools/make_handover.py --dist-dir /workspace/handover_dist

Reads the original workspace read-only (never touches Java code or protected data files),
builds handover_20261228.zip in memory-streaming mode with fixed timestamps (reproducible),
writes MANIFEST.tsv (no header; MANIFEST.tsv self row has sha256 SELF so line count equals
total archived file count), splits into handover.zip.001/.002... only when ZIP > 95 MiB,
then merges/extracts into /tmp and runs verify.sh automatically.
"""
import argparse
import hashlib
import json
import os
import shutil
import subprocess
import zipfile
from pathlib import Path

ROOT = Path("/workspace")
DATE_STR = "20261228"
ZIP_NAME = f"handover_{DATE_STR}.zip"
VOL_SIZE = 90 * 1024 * 1024  # split -b 90m == 90 MiB
LIMIT_95 = 95 * 1024 * 1024
FIXED_DT = (2026, 12, 28, 14, 0, 0)
PRUNE_DIRS = {"build", ".gradle", ".git", "__pycache__", "tmp", ".codebuddy", ".ai-memory"}

SK_B1_SHA256 = "92176ab6a23054543db298377eb7e331df2b853dcd3a9155adc72d559125fbcc"
SK_SHA256 = "92176ab6a23054543db298377eb7e331df2b853dcd3a9155adc72d559125fbcc"

EXCLUDED_LIST = [
    ("Gradle 全局/项目缓存", "~/.gradle、/root/.gradle-m1、src/.gradle、/root/.sdkman（含缓存发行版与依赖 jar）", "新环境用 GRADLE_USER_HOME 联网经 wrapper 重新拉取"),
    ("构建产物 build/", "m1_hall 所有 build/（含 game-0.1.0.jar 等）及根目录 dist/ 预构建 fat jar", "可由 src/ 一条 :game:jar 命令重建，属可再生产物"),
    (".git 与版本元数据", ".git、.codebuddy、.ai-memory（会话/代理运行元数据）", "非项目运行数据"),
    ("日志与临时文件", "*.log（如 work/a2/jadx.log）、*.part、tmp/、__pycache__", "H1.3 固定排除"),
    ("密钥/token 配置", "未发现 .env / api_key / token 命中文件（扫描仅命中商城业务名 SecretShop*.lua，非密钥）", "若有亦只记录不进包，新环境重新填写"),
    ("重复同名原始加密 zip", "work/e1/launcher.zip、game.zip、config.zip（与已进包的 *_dec.zip 一一对应）", "进包保留可直接反编译的 *_dec.zip 避免双份"),
    ("网页解包重复中间态", "work/m0/sgsGame.sgs.dec、sgsGame.sgs_zip/（已由保留的 sgsGame.sgs 原包解出，重复副本）", "保留原包 sgsGame.sgs + main.pretty.js + version.json"),
    ("网页 Laya 运行库中间目录", "work/laya/（LayaAir 引擎源码与 loader 中间文件）", "与 M2/M3 数据/规则无关，main.pretty.js 已进包"),
    ("安卓 Java 壳逆向中间二进制", "work/a2/jadx/、classes*.dex、lib*.so、apktool_out；work/e0/（与 work/a2 重复 dex/.so 副本）", "结论已在 docs/a2_shell.md、e1_entry.md、e3_decrypt.md，原始解密 zip 与 entries.tsv 已保留"),
    ("未生成的未来资源", "assets_m2/（本轮尚未拉取，不存在）", "新账号按 docs/m2_data_needs.md 脚本拉全 31,055 文件"),
]


def build_handover_md():
    return r"""# HANDOVER — 交接说明书（新账号唯一入口）

> 代号：M2-M7 Offline Rebuild ｜ 包版本：handover_20261228 ｜ 原则：可复现、可校验、无遗漏；先 `bash verify.sh` 再开工。

## 新账号 5 步恢复（铺到 /workspace，与旧沙盒同构，别用 /workspace/project）
> 前提：在**干净的新沙盒**操作（`/workspace` 当前不存在或为空；若非空请自行备份，切勿覆盖已有工程）。以下命令假定分卷已下载到 `/tmp/dl`。本包唯一交接说明就是本文件（已核实根目录 11 章一份，`docs/` 下无第二份 7 章 HANDOVER）。
1. **解压铺平到 `/workspace`**：`mkdir -p /tmp/dl /workspace && cat /tmp/dl/handover.zip.001 /tmp/dl/handover.zip.002 > /tmp/dl/handover.zip && (cd /tmp/dl && sha256sum -c handover.zip.sha256) && unzip /tmp/dl/handover.zip -d /workspace`。检查 `/workspace/HANDOVER.md` 与 `/workspace/data/hall_layout.json` 直接存在（**不要**变成 `/workspace/project/HANDOVER.md`）。随后建运行兼容软链使默认路径原样命中：`ln -sfn /workspace/src /workspace/m1_hall && ln -sfn /workspace/assets/assets_sk /workspace/assets_sk && ln -sfn /workspace/data/sk_b1.json /workspace/sk_b1.json && mkdir -p /workspace/work/m0 && ln -sfn /workspace/data/version.json /workspace/work/m0/version.json && ln -sfn /workspace/data/web_js/main.pretty.js /workspace/work/m0/main.pretty.js`。
2. **装 JDK**：原环境实测 **Zulu OpenJDK 20（20.28+85-CA，build 20+36）**，工程 `sourceCompatibility/targetCompatibility = 17`。新沙盒 Ubuntu 24.04 apt 源无 openjdk-20 包、提供 OpenJDK 21/17，执行：`apt-get update && DEBIAN_FRONTEND=noninteractive apt-get install -y openjdk-21-jdk xvfb`（已核候选版本 21.0.13；装 `openjdk-17-jdk` 同样可编 target 17；无头运行必须带 `xvfb`）。装完执行 `java -version && javac -version` 确认。
3. **设 GRADLE_USER_HOME**：`export GRADLE_USER_HOME=/root/.gradle-m1`（必须；避免 `/root/.gradle/init.gradle` 中 `mavelCentral()` 拼写错误，不改原文件）。首次拉 wrapper 与依赖需联网。
4. **构建**：`cd /workspace/src && GRADLE_USER_HOME=/root/.gradle-m1 ./gradlew build`（`src/` 即原 `m1_hall/` 工程根；产出 fat jar `/workspace/src/game/build/libs/game-0.1.0.jar`；随后 `bash /workspace/src/scripts/check_core_pure.sh` 应 PASS）。
5. **跑大厅与 `--screen sk`（写全参数）**：无头环境在 `/workspace` 执行——大厅完整命令：`cd /workspace && xvfb-run -a -s "-screen 0 1600x900x24" env LIBGL_ALWAYS_SOFTWARE=1 java -Dsgs.workspace=/workspace -Dsk.json=/workspace/data/sk_b1.json -Dsk.png=/workspace/assets/web/animate/fuqinyizhou/SF_fuqin_kaishi.png -jar /workspace/src/game/build/libs/game-0.1.0.jar --screen hall`；`.sk` 屏完整命令：`cd /workspace && xvfb-run -a -s "-screen 0 1600x900x24" env LIBGL_ALWAYS_SOFTWARE=1 java -Dsgs.workspace=/workspace -Dsk.json=/workspace/data/sk_b1.json -Dsk.png=/workspace/assets/web/animate/fuqinyizhou/SF_fuqin_kaishi.png -jar /workspace/src/game/build/libs/game-0.1.0.jar --screen sk --sk-step 0 --auto /tmp/sk_accept`（B3 锁相截图基线复现用大厅命令末尾改 `--screen hall --hall-b3 --auto /tmp/b3_accept`）。

## 路径约定（铺平 /workspace 原样跑 vs 换目录）
- **铺平到 `/workspace` + 上面第 1 步软链**：Java 与 Python 工具里的默认绝对路径全部原样命中，不改任何代码即可跑。软链补齐了三处包内归并镜像与旧默认路径的差异：Java 工程在 `src/`（默认找 `m1_hall/config`）、`.sk` 库在 `assets/assets_sk`（原顶层 `assets_sk`）、`sk_b1.json` 在 `data/sk_b1.json`（原根目录）、`version.json` 与 `main.pretty.js` 在 `data/` 下（原 `work/m0/`）。另外 `sk_head_scan.py:26` 的默认输出路径是 `/workspace/sk_heads.tsv`（输出文件非读取路径，重跑扫描想覆盖请谨慎，建议先备份或显式 `-o`）。
- **换到非 `/workspace` 目录 `<R>` 时需改哪些**（源码默认绝对路径共 4 处 Java + Python 常量）：
  - Java 4 处（只传 `-D` 即可不改源码）：`src/game/src/main/java/com/sgsreplica/game/HallScene.java:71`（`sk.json` 默认 `/workspace/sk_b1.json`）、`:72`（`sk.png` 默认 `/workspace/assets/web/animate/fuqinyizhou/SF_fuqin_kaishi.png`）；`src/game/src/main/java/com/sgsreplica/game/SkAnimScreen.java:109`（同 `sk.json`）、`:114`（同 `sk.png`）。换目录时把第 5 步命令中 `-Dsgs.workspace=/workspace`、`-Dsk.json=...`、`-Dsk.png=...` 换成 `<R>/...`，并去掉或重建第 1 步软链。`Workspace.detect` 还支持环境变量 `SGS_WORKSPACE`。
  - Python 脚本 `/workspace` 常量清单：`tools/build_rule_spec.py:6`、`fetch_hall_assets.py:11`、`hall_layout.py:15`、`build_datapack.py:13`（`ROOT="/workspace"`）；`tools/js_index.py:13,16,17`（`/workspace/work/m0`、`/workspace/data/web_js_index.tsv`、`/workspace/data/web_scenes.tsv`）；`tools/sk_head_scan.py:24–27`（`/workspace/assets_sk`、`/workspace/work/m0/version.json`、`/workspace/sk_heads.tsv`、`/workspace/docs/sk_head_scan_report.md`）；`tools/sk_parse.py:31–34,713`（`/workspace/sk_b1.json`、`/workspace/data/web_assets.tsv`、`/workspace/data/entries.tsv`、`/workspace/work/m0/version.json`）；`tools/sk_probe.py:20–21,480–481,490,493`（`/workspace/assets/web/...`、`/workspace/docs/sk_probe_trace.tsv`、`/workspace/data/entries.tsv`、`/workspace/data/web_assets.tsv`、`/workspace/work/m0/version.json`）。换目录需改这些脚本常量或用各脚本 CLI 参数覆盖。
  - `tools/make_handover.py` 顶部 `ROOT = Path("/workspace")`：它是面向原始工作区（存在 `m1_hall/`）重打包用的脚本，普通恢复运行**不需要执行它**；若在恢复后的新目录重打包需先调 `ROOT` 与路径映射。
  - **完整 grep 原始输出**：按 `grep -rn "/workspace" src/ tools/` 对包内归档最终字节逐行生成的完整清单（含 `make_handover.py` 模板自引用行）已附在包内 **`docs/workspace_paths_grep.txt`**（另可在解包根直接重跑该 grep 复核）。
- **Python 依赖一条安装命令**：已用 AST 扫全部 `tools/*.py` 的 `import`：除标准库与内部模块（`sk_parse`/`sk_probe`）外，唯一第三方包是解 `.sgs` 用的 **`wasmtime`**，执行：`python3 -m pip install wasmtime`。（仅截图 MAD 对比可选 Pillow，非脚本运行必需。）

## 明确未做清单（接手边界，避免误以为已完成）
- **M2 实现未做**：设置/图鉴/收藏册/皮肤四页 Java UI 与 T3 帧率切换逻辑均未编码，只有 `docs/m2_spec.md` 规格。
- **M2 数据整备未做**：`docs/m2_data_needs.md` 中的 D0–D2 正式派生表（`general_catalog.tsv`、`skin_catalog.tsv`、`skin_voice_index.tsv` 等）未在包内生成正式交付文件（只在临时目录做过脚本正确性预演），需新账号正式跑一遍脚本。
- **M2 资源未下载**：**只有 `assets/assets_sk/` 的 1,412 个 `.sk`（已进包）和 M0 首屏 `assets/web/` 已下载**；`m2_data_needs.md` 定义的 31,055 个 `assets_m2` 目标资源**未下载、不在包内**。
- **P3.5 unknown 分类未做**：`skills.tsv` 剩余 **2,398 条 `hero_id=unknown`（68.49%）**未继续分类（本轮交接更未动它，SHA-256 不变）。
- **全量资源体积统计未做**：只对本地已下载文件统计了实测字节数，未对 M2 全量 31,055 个远端 CDN 文件逐个头查/下载求和得到“全量资源总字节数”，接手拉取前如需预估体积须自行 HEAD 抽样或实测并汇报 `df`。

## 接手验收基线（恢复后必达）
- **编译通过**：`cd /workspace/src && GRADLE_USER_HOME=/root/.gradle-m1 ./gradlew build` 退出码 **0**，生成 `game/build/libs/game-0.1.0.jar`，且 `bash scripts/check_core_pure.sh` PASS。
- **大厅截图 diff ≤ 0.5/255**：统一用 B3 同相位基线判定——跑大厅命令末尾参数 `--screen hall --hall-b3 --auto /tmp/b3_accept`（锁 `play@300ms` 等相位），将新生成的 `/tmp/b3_accept/1_hall_t0300ms.png` 与包内基线 **`docs/shots/hall/1_hall_t0300ms.png`** 做全屏 RGB 平均绝对差（MAD），要求 **≤ 0.5/255**（同相位理论接近 0；勿拿动态 startBtn 普通截图去比无动画的 M1 静态图 `docs/shots/m1/1_initial.png` 当 0.5 判据）。示例命令：`python3 -c "from PIL import Image,ImageChops,ImageStat; a=Image.open('docs/shots/hall/1_hall_t0300ms.png').convert('RGB'); b=Image.open('/tmp/b3_accept/1_hall_t0300ms.png').convert('RGB'); print('MAD=',sum(ImageStat.Stat(ImageChops.difference(a,b)).mean)/3)"`（需 `python3 -m pip install pillow`）。
- **`--screen sk` 性能基线**：跑第 5 步 `--screen sk --sk-step 0 --auto /tmp/sk_accept` 命令，退出码 0 且标准输出末尾 `[B2-RESULT]` JSON 满足 **`"ok":true`、`firstFrameMs < 1000`（首帧 <1s）且 `"avgFps" >= 55`（≥55fps）**。原环境参考实测：首帧 498.0ms、avg 59.55fps、`play` 连续段 60.00fps（B2 报告）。

## 1) 项目一句话定位 + 技术栈
复刻一款卡牌策略游戏的离线单机可玩 Demo：Java + libGDX 1.14.2（LWJGL3 后端，LWJGL 3.3.3）+ `spine-libgdx:4.0.18.1`（Spine 运行时）+ 自研 Laya `.sk`（`LAYAANIMATION:1.6.0`）解析/采样渲染器。素材来自网页端官方包与安卓包静态解包；规则权威在服务端，Lua 只作效果描述/条件规格书，规则引擎自建。

## 2) 完成度总表（状态 / 产物 / 验收证据）

| 阶段 | 状态与结论 | 产物路径（包内相对路径） | 验收证据（详见 docs/） |
|---|---|---|---|
| P0 字节码还原 | 100%：3,133 Proto 还原，抽样 100/100 反编译成功 | `tools/lua_undump.py`、`tools/unluac-patched.jar` | `p0_format.md`、`p0_failures.md` |
| P1 索引 | 3,501 个 `app.skill.*` 模块索引 | `data/skill_index.tsv`（3,501 行） | `p1_summary.md` |
| P2 规则判定 | 规则在服务端（客户端为预检+参数+表现） | 判定文档 | `p2_verdict.md`（755 处服务端消息更新入口） |
| P3 数据包 | 471 主表 JSON + 98 并列子表 JSON（477 模块清单） | `data/datapack/config/`、`config_tables/` | `config_manifest.tsv`（478 行含表头） |
| M0 网页索引 | 47,512 资源清单与索引完成 | `data/web_assets.tsv`、`data/version.json`、`data/default.res.json`、`data/web_js/main.pretty.js` | `m0_web_map.md` |
| M1 大厅 Demo | 26 控件 1600×900 还原，startBtn 换动画前基线 | `src/`（工程）+ `data/hall_layout.json` + `assets/web/` | `m1_report.md`：全屏 MAD 0.20/255 |
| M1.5-A Spine | 骨架资产版本 **4.0.56** 实播通过（运行库 `spine-libgdx 4.0.18.1`，勿混淆二者） | `src/game/assets/spine/8105201/` | `anim_a_report.md` |
| B1 `.sk` 解析 | `SF_fuqin_kaishi.sk` 全字段解析成 JSON | `data/sk_b1.json` | `sk_b1_report.md`、`sk_format_spec.md` |
| B2 `.sk` 渲染 | 独立 `--screen sk` 渲染采样通过 | `SkAnimator.java`、`SkAnimScreen.java` | `sk_b2_report.md`：首帧 498.0ms，avg 59.55fps（play 段 60.00） |
| B3 接大厅 | `startBtn` 换 `.sk` 实播并联动点击 | `StartBtnSkActor.java`、`HallScene.java` | `sk_b3_report.md`：首帧 803.7ms、avg 60.00fps、矩形外 MAD=0 |
| P3.5 归属 | 3,501 行补 3 列；新增归属 534（强214/中271/弱49），未知 68.49% | `data/skills.tsv`（同 `data/datapack/skills.tsv`） | `p35_report.md`；`backup/p35_skills_backup/` |
| 任务 A 头部统计 | 1,412 个 `.sk` 下载 CRC 全过且头部结构 100% 合法 | `assets/assets_sk/`、`data/sk_heads.tsv` | `sk_head_scan_report.md`：115,701,783 B |
| M2-0 规格 | **仅规格未实现**：四页规格 + 帧率结论 + 数据外包清单 | `docs/m2_spec.md`、`docs/m2_data_needs.md` | 本轮交付验收通过 |

## 3) 环境与复现（含 build/缓存被排除后的首次恢复）
- **JDK / Gradle**：实测 OpenJDK **Zulu 20（20+36）**（Gradle `sourceCompatibility/targetCompatibility = 17`，JDK 17+ 可编）；Gradle wrapper **9.8.2**（`distributionUrl=gradle-9.8.2-bin.zip`）。`verify.sh` 检查 java 与 gradle（系统 `gradle` 或 `src/gradlew -v`）。
- **Gradle 缓存与拼写红线**：必须用 `GRADLE_USER_HOME=/root/.gradle-m1`（原沙盒路径）。`/root/.gradle/init.gradle` 内有 `mavelCentral()` 拼写错误（`mavenCentral` 写错），**不要修改原文件**；新沙盒若没有 `/root/.gradle/init.gradle` 则无需担心，但保留 `GRADLE_USER_HOME=/root/.gradle-m1` 习惯。包不含 `~/.gradle*` 与 `build/`，首次构建需联网下载 wrapper 发行版和 Maven 依赖。
- **依赖清单**：`com.badlogicgames.gdx:gdx:1.14.2`、`gdx-backend-lwjgl3:1.14.2`、`gdx-platform:1.14.2:natives-desktop`、`gdx-freetype:1.14.2`、`gdx-freetype-platform:1.14.2:natives-desktop`、`com.esotericsoftware.spine:spine-libgdx:4.0.18.1`（exclude gdx）、`org.lwjgl:lwjgl-opengl:3.3.3`（含 `natives-linux`）、`org.lwjgl:lwjgl-glfw:3.3.3`（含 `natives-linux`）。模块 `core` 纯 Java 零 libGDX（`src/scripts/check_core_pure.sh` 守护）；`game` 主类 `com.sgsreplica.game.DesktopLauncher`。
- **构建与 5 分钟路径映射（不改 Java 代码）**：包根解压后执行一次软链兼容（`src/` 即原 `m1_hall/`，恢复运行脚本默认查找的 `m1_hall/` 与 `work/m0/version.json`）：
  `cd <解包根> && ln -sfn src m1_hall && mkdir -p work/m0 && ln -sfn ../../data/version.json work/m0/version.json && ln -sfn assets/assets_sk assets_sk`
  构建：`cd src && GRADLE_USER_HOME=/root/.gradle-m1 ./gradlew :game:jar`（联网拉依赖；已缓存可加 `--offline`），产出 `src/game/build/libs/game-0.1.0.jar`（fat jar）。
- **启动命令（从 `<解包根>` 执行，显式传 `-D` 覆盖源码默认绝对路径 `/workspace/...`）**：无头沙盒前置 `xvfb-run -a -s "-screen 0 1600x900x24" env LIBGL_ALWAYS_SOFTWARE=1`。
  - 大厅：`java -Dsgs.workspace="$PWD" -Dsk.json="$PWD/data/sk_b1.json" -Dsk.png="$PWD/assets/web/animate/fuqinyizhou/SF_fuqin_kaishi.png" -jar src/game/build/libs/game-0.1.0.jar`（大厅默认 `--screen hall`；B3 自动验收加 `--hall-b3 --auto <目录>`）。
  - B2 独立 `.sk` 屏：`同上命令末尾加 --screen sk --auto <目录>`（`SkAnimScreen` 读 `-Dsk.json` 与 `-Dsk.png`）。
  - M1.5-A Spine 测试屏：同上命令末尾加 `--screen anim`（资源已打进 jar 内 `spine/8105201/`）。`AnimTestScreen.java` 禁改。
- **资源相对路径约定**：`assets/web/` = M0 已拉的首屏网页资源（对应 CDN `res/assets/...`，Java 用 `ws.resolve("assets/web/"+f)` 直接读）；`assets/assets_sk/` 内是镜像相对路径 `res/assets/...`（如 `assets/assets_sk/res/assets/animate/...`），代码里 `.sk` 原始 CDN 路径字符串去掉前导 `/` 拼在 `assets/assets_sk/` 后即本地路径。未来 `assets_m2/`（未随包拉取）约定落盘 `<工作区>/assets_m2/<version_key>` 或调整脚本 `DEST_ROOT`。

## 4) 关键锚点表（自检对照，实测值）
- `sk_b1.json`：`bones=16`、`slots=10`、`skins=1`、全部 skin `slots[].displays` 合计 **120**；`version="LAYAANIMATION:1.6.0"`、`className="DragonBone"`、`source="SF_fuqin_kaishi.sk"`。
- 三动画（时长 / 节点数 `nodeCount` / 关键帧数 `keyframeCount`）：`play` **1000ms / 26 / 93**，`play2` **4000ms / 24 / 216**，`play3` **1000ms / 23 / 67**（73 节点共 376 帧）。
- 文件与 CRC：`SF_fuqin_kaishi.sk` = **142,546 B、CRC32 `f15d31ec`**（`assets/assets_sk/res/assets/animate/fuqinyizhou/` 与 `assets/web/animate/fuqinyizhou/` 两处均有）；`SF_fuqin_kaishi.png` = **CRC32 `76e3df86`、292,640 B、IHDR 尺寸 1383×1543**（位于 `assets/web/animate/fuqinyizhou/`）。**口径更正**：早期交接指令提示写“2048², 5,233,573B”，本地实测该 CRC 对应文件为 292,640 B / 1383×1543，未找到 5,233,573 B 的同名 PNG 实体，验收以实测 CRC/尺寸为准。
- `.sk` 全量格式：任务 A 1,412/1,412（100%）为 `LAYAANIMATION:1.6.0` + 类名 **`DragonBone`**（单数 Bone），头部 `0x13 0x00` + `LAYAANIMATION:...`。
- 像素与性能锚点：M1 全屏 MAD **0.20/255**；B2 首帧 **498.0ms**、整体 **59.55fps**（`play` 连续段 **60.00fps**）；B3 首帧 **803.7ms**、avg **60.00fps**、p99 16.71ms、startBtn 矩形外 **MAD=0.000000**（非零像素 0）。
- 数据锚点：P3.5 未知率 **68.49%（2,398 / 3,501）**、新增归属 **534**（含原 569 共 1,103 已归属）；`sk_heads.tsv` **1,412 数据行（加表头 1,413 行）**、`.sk` 磁盘总字节 **115,701,783 B**；1,412 个 `.sk` 只有 **505 个唯一文件名**，其中 **33 组重名**（`daiji2.sk` 252 个、`chuchang.sk` 219 个、`daiji.sk` 116 个等），按相对路径镜像存放，**切勿按文件名扁平合并**（见下节 assets 路径）。

## 5) 数据格式说明（避免读错）
- `skills.tsv`（包内 `data/skills.tsv` 与 `data/datapack/skills.tsv` 同一文件镜像）：**UTF-8、Tab（`\t`）分隔、无表头、3,501 行**，原 4 列字节一字未改再追加 3 列，共 **7 列**。列顺序（逻辑列名）：`1=skill_module`（Lua 模块路径，如 `app.skill.BasicCardSkill`）、`2=active_mode`（触发/继承方式说明）、`3=methods_features`（核心方法与特征，含 `SkillId=`）、`4=owner_note`（原归属说明长文本，读取归属请用第 5 列而非解析它）、`5=hero_id`（数值 CharacterId，多候选同名用 `|` 分隔，未归属=`unknown`）、`6=evidence`（`strong:`/`medium:`/`weak:`/`none:` 证据文本）、`7=confidence`（`high`/`medium`/`low`/`none`）。文本字段内若含换行需以行级 `split('\t')` 并校验列数=7（实测全部单行 3,501 行）。
- `data/skill_index.tsv`：无表头 Tab 分隔 3,501 行（模块名 / 所属包或标识 / 触发时机与方法特征 / 效果摘要，见 `p1_summary.md`）。`data/web_assets.tsv`：47,512 行无表头，每行一个 `res/assets/...` 资源键；`data/entries.tsv`：15,694 行 APK 条目路径。
- `sk_heads.tsv`：**1 行中文表头 + 1,412 数据行 = 1,413 行**，Tab 分隔共 **9 列**：`文件名（实为 res/... 相对路径）, 字节数, 版本串, 类名, 动画数, 动画名(|分隔), 时长ms(|分隔), 节点数(|分隔), 是否解析到文件尾`。第 9 列 `true` 的**真实含义是解析游标精确到达 `publicDataPos`（动画主表末尾）**，不是物理 EOF（其后还有 `publicExtDataPos` 公共扩展参数区数据），切勿误读为 EOF==文件大小。
- `sk_b1.json` 结构与时间/单位约定：顶层 `source, bytes, crc32, version, className, isDragonBones, runtimeIsSpineFlag, frameRate, frameRateSource, header, bones[], slots[], skins[], animations[], attachmentNames, textureCheck...`。`header` 含 `aniCount=3, strListCount=76, publicDataPos=17457, publicExtDataPos=17753, yReverse=1` 等。`frameRate=30` 只是 `Templet.parseData` 的 `playbackRate` 默认值，**文件内未序列化帧率字段**，关键帧时间不均匀（33.3/33.4/500/1000ms 等），采样**只能用毫秒 `timeMs`/`durationMs`，不能用“第几帧×固定步长”**。`keyframes[].timeMs` 为动画内绝对毫秒时间；末帧 `durationMs=0`（本文件 73 个）必须防除零。骨骼 `transform` 8 列顺序 `scaleX, skX, skY, scaleY, x, y, skewX, skewY`（平移像素/逻辑单位、缩放倍率、斜切角度制由 `SkAnimator` 转弧度），插槽 6 列第 0 列 `attachmentIndexControl`（`-2` 不切换附件，不要写成 bool visible）与第 1 列 `alpha`，另有 `attachmentName`、`lerpType`、`tweenType`、`interData`（贝塞尔自定义插值）。
- datapack 结构：`data/datapack/config/` **471** 个主表 JSON（多为顶层记录数组）+ `data/datapack/config_tables/` **98** 个并列子表无损副本 JSON（一个模块有多张非空主表时存于此）+ `config_manifest.tsv`（477 模块映射与主表名、行数、备注）+ `skills.tsv`；读取套装 `SkinSuitStoryConf` 等并列子表要去 `config_tables/` 对应文件取子键。枚举注意：离线表多为手游字符串枚举（如 `GGMTFigur`、`GETJie`），与 JS 数值枚举不同（详见 `m2_spec.md` 枚举实测说明）。

## 6) 逆向链路速查
- 资源加密 XXTEA：参数 `sign = "sgsEpadGsign28k"`、`key = "sgsYpad7Lo0khJf"`（`e1_entry.md` 在 native 常量地址 `0x7f5969` / `0x7f5979` 核实）；解密脚本 `tools/sgs_decrypt.py`（依赖 wasm `tools/resc`，OFB 解密 + gzip/zip 自动识别，对 `*_dec.zip` 的 Lua 条目头 `uaQ` 补 `1b 4c`）。
- 网页资源基础 URL：`https://web.sanguosha.com/10/pc/`，下载完整 URL 为 `<base>/<version_key>?v=<crc_hex>`，**必需请求头 `Referer: https://web.sanguosha.com/10/pc/`**（不带常被拒）；目录大小写敏感（如 `generalSkin` 小写 k，源码误写 `generalSKin` 会 404）。`version.json` 是 `{ "<带 res/ 前缀的路径>": "<无前导0的CRC32十六进制串>" }` 映射，共 **47,512** 条；比较 CRC 用 `f"{int(v,16):08x}"` 对 `f"{zlib.crc32(data)&0xffffffff:08x}"`。注意网页图集配套 PNG 偶有未登记 `version.json` 的例外（`generalSkinImage.png` 已在 `m2_data_needs.md` 钉死哈希处理）。线上合并配置 `res/config/*.json` 直连 404，M2 用 `data/datapack/` 本地已解包表。
- Lua 5.1 定制字节码要点（`p0_format.md`）：① 字符串 `size_t n` **含结尾 `\0`**（`sizeof(size_t)=4`，读满 n 字节而非 n-1）；② `launcher_dec.zip` 部分条目缺前两字节 `1b 4c`（以 `uaQ` 开头），读取前自动补 `1b 4c` 还原 `1b 4c 75 61`；③ 指令布局 `POS_A=6, POS_B=23, POS_C=14, SIZE_OP=6` 标准、opcode 在低 6 位但**38 个 opcode 编号顺序被游卡重排**（`lua_undump.py` 映射回标准号，不可按 so 中标准顺序字符串表猜）；④ **`SETLIST`（标准 op=34，new_op=29）`C==0` 时下一 32 位字是伪数据字 `cast_int(*pc++)`，原样透传跳过重映射**（unluac 补丁同时跳过该行防分支错乱）。
- 安卓静态解包结论：`com.yoka.sgstenth.mi` v**1.0.349 (349)**（`a2_shell.md`/`e1_entry.md`/`e3_decrypt.md`）：Application `com.yoka.pack.YokaApplication`、入口 Activity `org.cocos2dx.lua.AppActivity`（Cocos2dx-Lua 主壳内嵌 Unity/IL2CPP 桥）；无整体 DEX 加固壳，`com.yoka.jiagu` 是云砺风控/设备指纹 SDK 非脱壳壳；Lua 字节码与 zip 资源加密在 native 层，已离线解密出 `launcher_dec.zip`/`game_dec.zip`/`config_dec.zip`（包内 `data/android_zips/`）及全量反编译 Lua（`data/lua_src/lua` 9,487 模块、`lua_config` 478 模块、`lua_launcher` 120 模块）。

## 7) 口径与红线（逐条执行）
- **100MB 估算已正式撤销**：资源拉取不设体积上限，按功能完整拉全，不裁剪、不跳过、不只下部分；逐个 CRC32/SHA-256 校验；磁盘/带宽不够先报 `df -h` 与预计占用由用户定分批；每次资源汇报“实际文件数、总字节数、校验通过数、缺失数（必须为 0）”。
- **规则权威**：规则在服务端；Lua 只作规则条件与效果规格书，M3 自建规则引擎，不把客户端预检/UI 回调当结算真源。
- **动画边界**：不做网格蒙皮（B 线遗留；含网格蒙皮的 `.sk` 遇不支持项须记录并降级，不静默画错）；B 线 `.sk` 不是 Spine，勿混用 Spine loader。
- **代码与数据红线**：不改 `AnimTestScreen.java`；core 模块保持零 libGDX 引用（跑 `src/scripts/check_core_pure.sh`）；P3.5 剩余 unknown 归属只在有证据时增量做，改前备份 `skills.tsv` 且原 4 列字节不变。
- **安全与合规红线**：任何 API key / token / Cookie / `.env` 不进包、不贴报告（密钥若存在只记“存在但未打包、需重新填写”）；公开传播前必须**换素材（去官方立绘/语音/字体）、改名（去官方名称）、零收益、双声明（非官方声明 + 素材版权归原权利人声明）**，内部使用不公开传播。

## 8) 下一步排程（可直接开工；每阶段独立截图 + 数值 + 回归验收）
- **M2 四外围页 + 帧率**（数据源 `docs/m2_spec.md` 与 `docs/m2_data_needs.md`；先由免费模型按 `m2_data_needs.md` 跑离线 D0–D2 与拉取 B1–B5 31,055 文件，`--verify-only` 全 PASS 后做 UI）：
  1. **设置页** `NSUserSettingWindow`：先落地本地设置持久化，**含帧率选项 60 / 120 / 跟随显示器（默认 60）**，落点按 `m2_spec.md` T3：`demo.properties` 加 `hall.fpsMode`（60/120/display），界面切换即时调 `Gdx.graphics.setVSync`/`setForegroundFPS` 并写回 properties（仅改文件需重启），动画已是毫秒时间轴+delta 插值兼容。每改一项给存储键/即时生效验证与回归截图。
  2. **图鉴**（列表 + 详情）：`NSGeneralWindow` + `NewStyleGameGeneralInfoWindow`；数据用 `GeneralConf`+`Character`+`GeneralLampConf` 三表，处理手游字符串枚举映射、`BaseGeneralID||id` 去重与灯分组。**注意“566”未在源码/离线复算证实为固定数**（指令排程沿用了“566”叫法，实现验收按 `m2_spec.md` 过滤规则与给定模式/拥有集数值核对，不硬编码 566）；验收：列表截图、筛选命中数/详情三子页/立绘与头像资源加载数值、M1 大厅回归。
  3. **收藏册** `NSSkinCollectWindow`（用户指定排程在皮肤前；`m2_spec.md` 依赖视角曾建议皮肤卡片组件先就绪，若严格按本顺序做，先实现轻量套装内皮肤格占位，待第 4 步皮肤卡片完成后替换复用）：80 套装/8 故事组/766 摆位、臻品/集传/故事三页签、海报拼贴坐标与进度展示；奖励离线展示进度与任务状态占位，不接假服务端。
  4. **皮肤/换装** `NSGeneralSkinWindow` + `NSGeneralSkinInfoWindow`：静态本体与动态关联项（`isRelation`/`RelationSkinItemID`）、`UseDynamic`/`awakeType`/`colorfulSkinID`、立绘（`seat/static` vs `big/static`）与动态骨骼目录、动作表与技能语音切换；穿戴走本地模拟默认皮肤 `SkinItemID` 并标注对应线上 `CMSG_CREQSKINSETDEFAULT` 语义。验收：换肤前后立绘/骨骼/动作/语音路径核对截图与数值表 + 前 3 页回归。若“换装”另指三国秀 `AvatarShowWindow`，见 `m2_spec.md` 5.4。
- **M3 自建规则引擎**：骨架（身份/座位/回合/阶段/出牌/判定/距离，先把 `rule_spec.md` 的 **R01–R08** 距离/攻防天气/闪电判定与免疫/兵粮寸断/铁索目标/攻击范围转成单元测试）→ 单局完整流程（摸打弃、响应栈、胜负结算、固定种子可复现）→ 标准包技能（按 `skills.tsv` 中已高/中置信归属与 `character.Spell` 交集分批）→ 扩展包批量（每批独立单测 + 500 局 AI 对局无死锁验收；规则公式以服务端语义自建，Lua 仅参考）。
- **M4–M7 PVE 与模拟充值**：严格按包内 `docs/后续规划_M3之后_PVE与模拟充值.md` 推进：**M4 经济与存档底座 + 模拟充值账本（幂等 txId、只本地模拟不碰真实支付）→ M5 活动副本（PVE 框架、掉落与 AI）→ M6 将灵/精灵（养成与局内助战、模型版本兼容）→ M7 运营日常（签到/战令/限时活动）+ 合规收尾（换素材/改名/零收益/双声明/清密钥）**。

## 9) 模型与积分策略（含历史教训）
- **主力 `Kimi-K3.2-Flash`（0.10x）**：常规开发、定位、文档、修复主战场。**`Step-5`（0.33x）仅用于 M3 核心规则引擎/复杂战斗状态机攻坚**，非核心任务不用它以免倍率烧钱。
- **`Hy4.1 flash`（免费）**：只做**结果可被脚本机械校验**的数据整备（如按 `m2_data_needs.md` 拉文件算 CRC、生成行数固定的 TSV、批量枚举转表）；产出必须跑脚本验收，不采信自由发挥文本。
- **血泪教训（M2-0 复盘）**：M2-0 因模型输出超长报告/大段代码粘贴，单轮耗费 **121 分（当时上限 20 分）**。以后强制纪律：**任何报告/汇报正文 ≤120 行**（`handover_report.md` 额外要求 ≤80 行）；**禁止在回复里贴文档全文或大段代码**（写文件用工具，只给路径 + 关键数值摘要）；单次取证脚本输出超过 ~200 行就落临时文件再定向读片段，不反复打印大 JSON/大文件。

## 10) 已知坑与排错
- 沙盒只有 x86_64、**无 ARM 设备/真机**：不能运行时 dump 手游内存或 Frida 跟机（历史上靠 native 静态交叉引用 + 离线 wasm 解密解决）；`unidbg` 只适合定点函数辅助，不要指望替代整包运行。
- **`V4-Pro` 模型不支持图片输入**：看截图验收像素/布局要交给支持视觉的模型或写 PIL 像素差脚本，别把截图发给纯文本模型空评。
- **网页下载 `web.sanguosha.com` 必须带 `Referer: https://web.sanguosha.com/10/pc/`**；不带 Referer 或目录大小写错（`generalSKin`）会 403/404。`entries.tsv` 是安卓 APK 清单，**查不到网页 `.sk` 对应贴图 `.png` 属正常**（0 命中正常），去 `data/web_assets.tsv` / `data/version.json` 找。
- **`.sk` 不是 Spine**：`LAYAANIMATION:1.6.0`（类名 `DragonBone`），必须用自研 `SkAnimator`/`sk_parse.py` 链路；Spine 资产另有 3.6.38（多为 JSON）与 4.0.56（`.skel`）两版，运行库是 `spine-libgdx 4.0.18.1`，跨版本新资产先小样验证。
- **`play@0ms` 全透明是源数据特性**（首帧 alpha/插值起始使然），不是贴图丢失或 alpha bug，不要为了截图好看改源数据；B3 截图阈值帧应锁在 `play@300ms` 等可见时刻。
- **Gradle 离线坑**：新沙盒排除 Gradle 缓存后 `--offline` 首次必失败，先联网构建一次填充 `GRADLE_USER_HOME`；若 `JAVA_TOOL_OPTIONS` 或 `-Dsk.json` 没传，代码默认找 `/workspace/sk_b1.json`（见第 3 节命令已显式传参规避）。

## 11) 交接验收清单（verify.sh 期望输出逐项对照）
- 运行方式：合并分卷（若有分卷）后解压到目录，`cd <解包目录> && bash verify.sh`；退出码 **0** 且最后一行单独为 **`PASS`** 才合格；任何一行出现 `FAIL` 都会非 0 退出。首次在新沙盒跑时若系统无 `gradle` 而触发 wrapper 下载 Gradle 9.8.2，需保持网络可用。
- 期望输出关键行（顺序与 verify.sh 一致；`(N)` 为本次打包实际文件数基准，新解压未增删文件时与 MANIFEST 完全一致）：
  - `PASS: required paths exist (dirs & core files)`：含 `HANDOVER.md`、`README.md`、`MANIFEST.tsv`、`verify.sh`、`src`、`tools`、`data`、`assets`、`docs` 及规格文档。
  - `PASS: java -version -> ...`（OpenJDK 20 或兼容 JDK）与 `PASS: gradle version -> Gradle 9.8.2`。
  - `PASS: CRC SF_fuqin_kaishi.sk = f15d31ec (142546 B; both copies checked)`（`assets/web/...` 与 `assets/assets_sk/res/...` 两份均过）。
  - `PASS: CRC SF_fuqin_kaishi.png = 76e3df86 (292640 B, IHDR 1383x1543)`。
  - `PASS: sha256 sk_b1.json = 92176ab6...fbcc`（完整 64 位哈希，verify 内全值比对）。
  - `PASS: line counts skills.tsv=3501 (both), sk_heads.tsv=1413, skill_index.tsv=3501`。
  - `PASS: anchors sk_b1 bones=16 slots=10 skins=1 displays=120` 与 `PASS: anim anchors play=1000ms/26/93, play2=4000ms/24/216, play3=1000ms/23/67`。
  - `PASS: sk cache count=1412, unique basenames=505, version=LAYAANIMATION:1.6.0, class=DragonBone` 与 `PASS: datapack config JSON=471, config_tables JSON=98`。
  - `PASS: MANIFEST.tsv rows == actual file count (...)` 与 `PASS: MANIFEST sha256/size all match`。
  - 末行：`PASS`。若中途任何检查失败则打印对应 `FAIL: ...`、末行 `FAIL`、退出码 1。
"""


def build_readme_md():
    return r"""# 5 分钟上手（解压 → 验证 → 构建 → 跑起来）

## 1. 下载合并与解压（若下载的是分卷）
```bash
# 分卷文件名为 handover.zip.001、handover.zip.002 ...
cat handover.zip.001 handover.zip.002 > handover.zip && sha256sum -c handover.zip.sha256
# 若只拿到单卷 handover_20261228.zip，则校验：sha256sum -c handover_20261228.zip.sha256
unzip handover.zip -d handover_restored   # 单卷对应写 unzip handover_20261228.zip -d handover_restored
cd handover_restored
```
包内文件平铺在根目录（`HANDOVER.md`、`src/`、`tools/`、`data/`、`assets/`、`docs/` 等），**不要多套一层目录**（若解压软件自动多套了一层，以含 `verify.sh` 的那层作为 `<解包根>`）。

## 2. 一键完整校验（新账号第一件事）
```bash
bash verify.sh
```
- 必须输出最后一行 `PASS`、退出码 0（核对项与期望输出见 `HANDOVER.md` 第 11 节）。
- 它会检查关键路径、java/gradle 版本、关键 `.sk`/`.png` CRC32 与 `sk_b1.json` SHA-256、行数、骨骼/动画锚点、471+98 表数量、1,412 个 `.sk`（505 唯一名/33 组重名）以及 **`MANIFEST.tsv` 全量逐文件大小和 SHA-256**。
- 若新沙盒 PATH 无系统 `gradle`，verify 会调 `src/gradlew -v`；首次运行 wrapper 若需下载 Gradle 9.8.2 请保证联网。

## 3. 构建（Java 工程在 `src/`，已排除 `build/` 与缓存）
```bash
# 恢复运行期查找原路径用的软链（不修改任何 Java 源码；已存在同名真实目录时跳过）
[ -e m1_hall ] || ln -s src m1_hall
mkdir -p work/m0
[ -e work/m0/version.json ] || ln -s ../../data/version.json work/m0/version.json

cd src
GRADLE_USER_HOME=/root/.gradle-m1 ./gradlew :game:jar
# 产物：src/game/build/libs/game-0.1.0.jar（自包含 fat jar）
cd ..
```
注意：`/root/.gradle/init.gradle` 若有 `mavelCentral()` 拼写错误不要改它，用 `GRADLE_USER_HOME=/root/.gradle-m1` 隔离（新环境无此文件时同样指定该变量即可）。首次构建需联网拉依赖；已有缓存后可加 `--offline`。

## 4. 跑起来（无显示沙盒用 xvfb-run；有桌面可去掉前缀）
公共 JVM 参数（源码默认写死了 `/workspace/...`，这里显式用 `-D` 指到解包根，不改代码）：
```bash
COMMON_JVM="-Dsgs.workspace=$PWD -Dsk.json=$PWD/data/sk_b1.json -Dsk.png=$PWD/assets/web/animate/fuqinyizhou/SF_fuqin_kaishi.png"
# 大厅（默认 --screen hall）
xvfb-run -a -s "-screen 0 1600x900x24" env LIBGL_ALWAYS_SOFTWARE=1 java $COMMON_JVM -jar src/game/build/libs/game-0.1.0.jar
# B2 独立 .sk 渲染屏（加 --screen sk，可附 --auto <截图输出目录>）
xvfb-run -a -s "-screen 0 1600x900x24" env LIBGL_ALWAYS_SOFTWARE=1 java $COMMON_JVM -jar src/game/build/libs/game-0.1.0.jar --screen sk --auto /tmp/sk_check
# B3 大厅 startBtn 实播验收（加 --hall-b3）
xvfb-run -a -s "-screen 0 1600x900x24" env LIBGL_ALWAYS_SOFTWARE=1 java $COMMON_JVM -jar src/game/build/libs/game-0.1.0.jar --screen hall --hall-b3 --auto /tmp/b3_check
# M1.5-A Spine 测试屏（加 --screen anim；Spine 资源已打进 jar）
xvfb-run -a -s "-screen 0 1600x900x24" env LIBGL_ALWAYS_SOFTWARE=1 java $COMMON_JVM -jar src/game/build/libs/game-0.1.0.jar --screen anim
```

## 5. 然后从 M2 开工
1. 先通读 **`HANDOVER.md`**（11 章唯一入口）与 `docs/INDEX.md`。
2. 按 `HANDOVER.md` 第 8 节排程：M2 设置（含 60/120/跟随显示器帧率）→ 图鉴 → 收藏册 → 皮肤/换装 → M3 规则引擎 → M4–M7（见 `docs/后续规划_M3之后_PVE与模拟充值.md`）。
3. 资源拉取按 `docs/m2_data_needs.md`（无体积上限、全量 CRC、四项汇报指标）。脚本里默认绝对路径 `/workspace/...` 若解包在别处，用环境变量覆盖或改脚本常量路径（不改工程 Java 代码逻辑）。
"""


VERIFY_SH = r'''#!/usr/bin/env bash
# Handover one-shot verifier (H4). Run: bash verify.sh
set -u
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$ROOT"
FAILS=0
pass() { echo "PASS: $1"; }
fail() { echo "FAIL: $1"; FAILS=$((FAILS+1)); }

# 1) Required paths
REQ_OK=1
for d in src tools data assets docs; do [ -d "$ROOT/$d" ] || { echo "missing dir: $d"; REQ_OK=0; }; done
for f in HANDOVER.md README.md MANIFEST.tsv verify.sh docs/INDEX.md docs/m2_spec.md docs/m2_data_needs.md docs/sk_format_spec.md "docs/后续规划_M3之后_PVE与模拟充值.md" src/build.gradle src/settings.gradle data/sk_b1.json data/sk_heads.tsv data/skill_index.tsv; do
  [ -f "$ROOT/$f" ] || { echo "missing file: $f"; REQ_OK=0; }
done
if [ "$REQ_OK" -eq 1 ]; then pass "required paths exist (dirs & core files)"; else fail "required paths missing"; fi

# 2) Java & Gradle versions (run gradle in temp cwd so project root stays clean for MANIFEST check)
JV="$(java -version 2>&1 | head -n 1 || true)"
if [ -n "$JV" ] && echo "$JV" | grep -qi 'version'; then pass "java -version -> $JV"; else fail "java unavailable"; fi
GTMP="$(mktemp -d /tmp/handover_gradle_check.XXXXXX)"
GRC=0
if command -v gradle >/dev/null 2>&1; then
  GV="$( (cd "$GTMP" && gradle -v 2>&1) )" || GRC=$?
elif [ -f "$ROOT/src/gradlew" ]; then
  GV="$( (cd "$GTMP" && GRADLE_USER_HOME="${GRADLE_USER_HOME:-/root/.gradle-m1}" bash "$ROOT/src/gradlew" -v 2>&1) )" || GRC=$?
else
  GV="no gradle binary and no src/gradlew"; GRC=1
fi
rm -rf "$GTMP"
GVER_LINE="$(echo "$GV" | grep -E '^Gradle [0-9]' | head -n 1 || true)"
if [ "$GRC" -eq 0 ] && [ -n "$GVER_LINE" ]; then pass "gradle version -> $GVER_LINE"; else fail "gradle unavailable (rc=$GRC)"; echo "$GV" | tail -n 5; fi

# 3) CRC / SHA256 / line counts / anchors (stdlib python3)
if python3 - <<'PY'
import hashlib, json, struct, sys, zlib
from collections import Counter
from pathlib import Path

root = Path.cwd()
fails = 0

def check(ok, good, bad=None):
    global fails
    if ok:
        print("PASS: " + good)
    else:
        fails += 1
        print("FAIL: " + (bad or good))

def crc32(p):
    return f"{zlib.crc32(Path(p).read_bytes()) & 0xffffffff:08x}"

sk_web = root / "assets/web/animate/fuqinyizhou/SF_fuqin_kaishi.sk"
sk_cache = root / "assets/assets_sk/res/assets/animate/fuqinyizhou/SF_fuqin_kaishi.sk"
ok_sk = sk_web.is_file() and sk_cache.is_file() and crc32(sk_web) == "f15d31ec" and crc32(sk_cache) == "f15d31ec" and sk_web.stat().st_size == 142546 and sk_cache.stat().st_size == 142546
check(ok_sk, "CRC SF_fuqin_kaishi.sk = f15d31ec (142546 B; both copies checked)", "SF_fuqin_kaishi.sk CRC/size/copy mismatch")

png_p = root / "assets/web/animate/fuqinyizhou/SF_fuqin_kaishi.png"
ihdr = None
if png_p.is_file():
    b = png_p.read_bytes()[:24]
    if len(b) == 24 and b[:8] == b"\x89PNG\r\n\x1a\n":
        ihdr = struct.unpack(">II", b[16:24])
ok_png = png_p.is_file() and crc32(png_p) == "76e3df86" and png_p.stat().st_size == 292640 and ihdr == (1383, 1543)
check(ok_png, "CRC SF_fuqin_kaishi.png = 76e3df86 (292640 B, IHDR 1383x1543)", f"png CRC/size/IHDR mismatch: ihdr={ihdr}")

b1 = root / "data/sk_b1.json"
ok_b1_sha = b1.is_file() and hashlib.sha256(b1.read_bytes()).hexdigest() == "92176ab6a23054543db298377eb7e331df2b853dcd3a9155adc72d559125fbcc"
check(ok_b1_sha, "sha256 sk_b1.json = 92176ab6...fbcc", "sk_b1.json sha256 mismatch")

def lc(p):
    with open(root / p, "rb") as f:
        return sum(1 for _ in f)

ok_lc = lc("data/skills.tsv") == 3501 and lc("data/datapack/skills.tsv") == 3501 and lc("data/sk_heads.tsv") == 1413 and lc("data/skill_index.tsv") == 3501
check(ok_lc, "line counts skills.tsv=3501 (both), sk_heads.tsv=1413, skill_index.tsv=3501", "line count mismatch")

d = json.loads(b1.read_text(encoding="utf-8"))
displays = sum(len(s.get("displays", [])) for sk in d.get("skins", []) for s in sk.get("slots", []))
check(len(d.get("bones", [])) == 16 and len(d.get("slots", [])) == 10 and len(d.get("skins", [])) == 1 and displays == 120,
      "anchors sk_b1 bones=16 slots=10 skins=1 displays=120", "sk_b1 bones/slots/skins/displays mismatch")

amap = {a["name"]: a for a in d.get("animations", [])}
exp_anim = {"play": (1000, 26, 93), "play2": (4000, 24, 216), "play3": (1000, 23, 67)}
got_anim = {k: (amap.get(k, {}).get("durationMs"), amap.get(k, {}).get("nodeCount"), amap.get(k, {}).get("keyframeCount")) for k in exp_anim}
check(got_anim == exp_anim, "anim anchors play=1000ms/26/93, play2=4000ms/24/216, play3=1000ms/23/67", f"anim anchors mismatch {got_anim}")

sks = list((root / "assets/assets_sk").rglob("*.sk"))
names = Counter(p.name for p in sks)
check(len(sks) == 1412 and len(names) == 505 and sum(1 for v in names.values() if v > 1) == 33 and d.get("version") == "LAYAANIMATION:1.6.0" and d.get("className") == "DragonBone",
      "sk cache count=1412, unique basenames=505, version=LAYAANIMATION:1.6.0, class=DragonBone", "sk cache count/version/class mismatch")

n_main = len(list((root / "data/datapack/config").glob("*.json")))
n_par = len(list((root / "data/datapack/config_tables").glob("*.json")))
check(n_main == 471 and n_par == 98, "datapack config JSON=471, config_tables JSON=98", f"datapack json count mismatch {n_main}/{n_par}")

sys.exit(1 if fails else 0)
PY
then pass "anchor python block exit 0"; else fail "anchor python block failed (see FAIL lines above)"; fi

# 4) MANIFEST.tsv line count == actual file count, exact path set and sha256/size verification
if python3 - <<'PY'
import hashlib, sys
from pathlib import Path

root = Path.cwd()
actual = {}
for p in root.rglob("*"):
    if p.is_file() and not p.is_symlink():
        actual[p.relative_to(root).as_posix()] = p

lines = (root / "MANIFEST.tsv").read_text(encoding="utf-8").splitlines()
rows = [ln.split("\t") for ln in lines if ln != ""]
paths_ok = all(len(r) == 3 for r in rows)
mpaths = [r[0] for r in rows if len(r) == 3]
count_ok = len(lines) == len(rows) and len(rows) == len(actual) and set(mpaths) == set(actual.keys()) and len(set(mpaths)) == len(mpaths)
if count_ok and paths_ok:
    print(f"PASS: MANIFEST.tsv rows == actual file count ({len(rows)} == {len(actual)})")
else:
    print(f"FAIL: MANIFEST count mismatch (manifest_rows={len(rows)}, actual_files={len(actual)}, dup_rows={len(mpaths)-len(set(mpaths))})")
    sys.exit(1)

bad = []
for rel, size_s, sha in rows:
    p = actual.get(rel)
    if p is None:
        bad.append(rel + ":missing")
        continue
    if sha == "SELF" and rel == "MANIFEST.tsv":
        continue
    if p.stat().st_size != int(size_s):
        bad.append(rel + ":size")
        continue
    h = hashlib.sha256()
    with open(p, "rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    if h.hexdigest() != sha:
        bad.append(rel + ":sha256")
if bad:
    print("FAIL: MANIFEST mismatch sample: " + ", ".join(bad[:10]) + f" (total bad={len(bad)})")
    sys.exit(1)
print("PASS: MANIFEST sha256/size all match")
sys.exit(0)
PY
then pass "MANIFEST verification exit 0"; else fail "MANIFEST verification failed"; fi

if [ "$FAILS" -eq 0 ]; then
  echo "PASS"
  exit 0
else
  echo "FAIL"
  exit 1
fi
'''


def safe_rel(p):
    return p.as_posix()


def is_secret_name(name):
    low = name.lower()
    return low.startswith(".env") or low in ("credentials", "credentials.json", "secrets.json", "apikey", "api_keys.json")


def collect_entries():
    """Return list of dicts: {arc, src(Path|None), data(bytes|None), mode, kind}."""
    items = {}
    seen_sources = {}

    def put_file(arc, src=None, data=None, mode=0o100644):
        if arc in items:
            return
        items[arc] = {"arc": arc, "src": src, "data": data, "mode": mode}

    def put_tree(src_dir, dst_prefix, extra_skip_file=None):
        src_dir = Path(src_dir)
        for root, dirs, files in os.walk(src_dir):
            dirs[:] = sorted(d for d in dirs if d not in PRUNE_DIRS)
            for fn in sorted(files):
                if fn.endswith(".log") or fn.endswith(".part") or fn.endswith(".class") or is_secret_name(fn):
                    continue
                sp = Path(root) / fn
                if sp.is_symlink() or not sp.is_file():
                    continue
                if extra_skip_file and extra_skip_file(sp):
                    continue
                rel = sp.relative_to(src_dir).as_posix()
                arc = f"{dst_prefix}/{rel}" if dst_prefix else rel
                st = sp.stat()
                mode = (0o100755 if (st.st_mode & 0o111) else 0o100644)
                put_file(arc, src=sp, mode=mode)
                seen_sources.setdefault(str(sp), []).append(arc)

    # src/ <- Java project (m1_hall) without build/, .gradle/
    put_tree(ROOT / "m1_hall", "src")

    # tools/ <- all tools scripts (with usage header in archive copy only) + extra helpers
    for p in sorted((ROOT / "tools").iterdir()):
        if p.is_dir() and p.name != "__pycache__":
            put_tree(p, f"tools/{p.name}")
        elif p.is_file() and not p.name.endswith((".log", ".pyc")) and "__pycache__" not in p.parts:
            if p.suffix not in (".py", ".sh") and p.name != "unluac-patched.jar":
                continue
            put_file(f"tools/{p.name}", src=p, mode=0o100755 if (p.stat().st_mode & 0o111) or p.suffix == ".sh" else 0o100644)

    extra_tools = [
        (ROOT / "work/m0/sgs_decrypt.py", "tools/sgs_decrypt.py"),
        (ROOT / "apk_cd.py", "tools/apk_cd.py"),
        (ROOT / "work/e1/arm_xref.py", "tools/arm_xref.py"),
        (ROOT / "work/m0/resc", "tools/resc"),
    ]
    for sp, arc in extra_tools:
        if sp.is_file():
            put_file(arc, src=sp, mode=0o100644)

    # data/ <- /workspace/data whole + required root/m0/rule_spec mirrors
    put_tree(ROOT / "data", "data")
    mirrors = [
        (ROOT / "data/datapack/skills.tsv", "data/skills.tsv"),
        (ROOT / "sk_heads.tsv", "data/sk_heads.tsv"),
        (ROOT / "sk_b1.json", "data/sk_b1.json"),
        (ROOT / "work/m0/version.json", "data/version.json"),
        (ROOT / "work/m0/default.res.json", "data/default.res.json"),
        (ROOT / "docs/rule_spec.md", "data/rule_spec.md"),
    ]
    for sp, arc in mirrors:
        if sp.is_file():
            put_file(arc, src=sp)

    # Full decompiled Lua trees (compress extremely well, ~25MB total) so no Lua spec source is lost
    put_tree(ROOT / "work/p1/lua", "data/lua_src/lua")
    put_tree(ROOT / "work/p1/lua_config", "data/lua_src/lua_config")
    put_tree(ROOT / "work/p1/lua_launcher", "data/lua_src/lua_launcher")

    # Android decrypted zips (avoid duplicate non-dec original zip copies)
    for fn in ("launcher_dec.zip", "game_dec.zip", "config_dec.zip"):
        sp = ROOT / "work/e1" / fn
        if sp.is_file():
            put_file(f"data/android_zips/{fn}", src=sp)
    for sp, arc in [
        (ROOT / "work/a2/manifest_only.zip", "data/android_zips/manifest_only.zip"),
        (ROOT / "work/a2/AndroidManifest.xml", "data/android_zips/AndroidManifest.xml"),
    ]:
        if sp.is_file():
            put_file(arc, src=sp)

    # Web JS extraction essentials + original encrypted bundle (for reproducible chain)
    for fn in ("main.pretty.js", "sgsGame.sgs", "assets_fetch_report.json", "atlas_frames.json"):
        sp = ROOT / "work/m0" / fn
        if sp.is_file():
            put_file(f"data/web_js/{fn}", src=sp)

    # assets/
    put_tree(ROOT / "assets_sk", "assets/assets_sk")
    put_tree(ROOT / "assets/web", "assets/web")
    put_file("assets/README.txt", data=(
        "assets/ 目录说明：\n"
        "1. assets_sk/ 为任务 A 已拉取的 1,412 个 .sk（115,701,783 B），内部保持 res/assets/... 原相对路径。\n"
        "   注意：1,412 个 .sk 只有 505 个唯一文件名（33 组重名），严禁按文件名扁平合并。\n"
        "2. web/ 为 M0 已下载的大厅首屏网页资源（Java 通过 assets/web/... 读取）。\n"
        "3. assets_m2/ 尚未拉取（M2-0 只出规格未实现）；新账号按 docs/m2_data_needs.md 拉取 31,055 文件，\n"
        "   默认生成到工作区 assets_m2/（若脚本 DEST_ROOT 未改则为 /workspace/assets_m2）。\n"
    ).encode("utf-8"))

    # backup/
    bak = ROOT / ".backup-p35-20261228_124431/skills.tsv"
    if bak.is_file():
        put_file("backup/p35_skills_backup/skills.tsv", src=bak)
    put_file("backup/baseline_sha256.txt", data=(
        "P3.5 后受保护数据基线 SHA-256（交接打包前实测）：\n"
        f"sk_b1.json  {SK_B1_SHA256}\n"
        f"skills.tsv (data/datapack/skills.tsv)  39f2441a0032cfeac1701be28a411986171976fa107144dd79863dfc011ea8a5\n"
        "sk_heads.tsv  e1c75778f17c433c346ee254b881e4611bf3c6153416e265a62db9a8329d2571\n"
    ).encode("utf-8"))

    # docs/ <- all docs (INDEX.md already refreshed on disk before collect; post-build external reports excluded to keep ZIP hash stable on rerun)
    put_tree(ROOT / "docs", "docs", extra_skip_file=lambda sp: sp.name in ("handover_report.md", "handover_link.md"))

    # root generated docs
    put_file("HANDOVER.md", data=build_handover_md().encode("utf-8"))
    put_file("README.md", data=build_readme_md().encode("utf-8"))
    put_file("verify.sh", data=VERIFY_SH.encode("utf-8"), mode=0o100755)

    # patch tools .py/.sh in-archive headers with explicit usage note (disk originals untouched)
    for arc, ent in list(items.items()):
        if arc.startswith("tools/") and ent["src"] is not None and arc.endswith((".py", ".sh")):
            raw = Path(ent["src"]).read_bytes()
            txt = raw.decode("utf-8", errors="replace")
            lines = txt.splitlines(True)
            base = arc.rsplit("/", 1)[-1]
            if arc.endswith(".py"):
                note = f"# 用法：python3 tools/{base} --help（参数与默认值详见脚本 argparse/顶部常量；资源下载须带 Referer 并校验 CRC32）\n"
            else:
                note = f"# 用法：bash tools/{base} [参数]（具体参数见脚本内注释与变量默认值）\n"
            if note.strip() not in txt:
                if lines and lines[0].startswith("#!"):
                    lines.insert(1, note)
                else:
                    lines.insert(0, note)
                ent["data"] = "".join(lines).encode("utf-8")
                ent["src"] = None

    # Generate exact `grep -rn "/workspace" src/ tools/` output from final in-archive bytes
    grep_lines = []
    for ent in sorted(items.values(), key=lambda e: e["arc"]):
        arc = ent["arc"]
        if not (arc.startswith("src/") or arc.startswith("tools/")):
            continue
        raw = entry_bytes(ent)
        if b"\x00" in raw[:4096]:
            continue
        for lineno, line in enumerate(raw.decode("utf-8", errors="replace").splitlines(), 1):
            if "/workspace" in line:
                grep_lines.append(f"{arc}:{lineno}:{line}")
    items["docs/workspace_paths_grep.txt"] = {
        "arc": "docs/workspace_paths_grep.txt",
        "src": None,
        "data": ("\n".join(grep_lines) + "\n").encode("utf-8"),
        "mode": 0o100644,
    }
    return [items[k] for k in sorted(items.keys())]


def entry_bytes(ent):
    if ent["data"] is not None:
        return ent["data"]
    return Path(ent["src"]).read_bytes()


def file_sha256_and_size(ent):
    if ent["data"] is not None:
        b = ent["data"]
        return len(b), hashlib.sha256(b).hexdigest()
    h = hashlib.sha256()
    size = 0
    with open(ent["src"], "rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            size += len(chunk)
            h.update(chunk)
    return size, h.hexdigest()


def build_index_md():
    desc_map = {
        "a2_shell.md": "安卓 A2 壳层静态分析：包名 com.yoka.sgstenth.mi v1.0.349、Activity/Application 与风控 SDK 结论。",
        "android_layout.md": "安卓布局与界面结构分析报告。",
        "anim_a_report.md": "A 线 M1.5-A Spine 实播验收报告（Spine 资产版本 4.0.56 与运行时 4.0.18.1 口径）。",
        "anim_report.md": "动画资产格式盘点（.sk LAYAANIMATION 1.6.0 与 Spine 3.6.38/4.0.56 分布）。",
        "e1_entry.md": "E1 入口定位与 native 加解密参数（XXTEA sign/key 地址）报告。",
        "e3_decrypt.md": "E3 离线资源解密链路与结果验证报告。",
        "g0_diff.md": "G0 价值门/反编译方案对比评估记录。",
        "m0_web_map.md": "M0 网页端解包、version.json/default.res.json 与首屏资源映射说明。",
        "m1_report.md": "M1 大厅 Demo 四步验收报告（26 控件、0.20/255 MAD、60fps 与 jar 打包）。",
        "m2_spec.md": "M2-0 四外围页（图鉴/收藏册/设置/皮肤）源码规格、T3 帧率结论与实现顺序。",
        "m2_data_needs.md": "M2 数据整备外包自包含手册（离线 D0–D2 与 CDN B1–B5 共 31,055 文件全量 CRC 脚本）。",
        "p0_failures.md": "P0 反编译失败案例、unluac 补丁修复与回归记录。",
        "p0_format.md": "P0 Lua 5.1 定制字节码格式规格（size_t 含 NUL、uaQ 补头、38 opcode 重排、SETLIST C=0）。",
        "p1_summary.md": "P1 全量 Lua 反编译与 3,501 个技能模块索引总结。",
        "p2_verdict.md": "P2 规则归属判定：规则在服务端，Lua 仅作规则条件与表现参考。",
        "p35_report.md": "P3.5 skills.tsv 归属补全报告（3,501 行 7 列、强/中/弱证据、未知率 68.49%）。",
        "rule_spec.md": "规则规格书总表：R01–R08 八条纯规则（距离、天气修正、闪电/兵粮/铁索/攻击范围）与出处。",
        "sk_b1_report.md": "B1 sk_b1.json 解析产物规格与锚点核验报告（16 骨/10 槽/120 display 等）。",
        "sk_b2_report.md": "B2 独立 .sk 渲染测试屏（--screen sk）实现与性能/像素验收报告。",
        "sk_b3_report.md": "B3 大厅 startBtn 换 .sk 实播接入与五项验收报告（首帧 803.7ms、区域外 MAD=0）。",
        "sk_format_spec.md": ".sk（LAYAANIMATION:1.6.0）二进制格式规格卡（Header/公共区/关键帧/插值逐字段定义）。",
        "sk_head_scan_report.md": "任务 A 1,412 个 .sk 头部全量扫描报告（115,701,783 B、100% 版本/类名锚点）。",
        "sk_spec_report.md": ".sk 段一格式侦察报告（游标位置、字符串池、publicDataPos 边界实测）。",
        "后续规划_M3之后_PVE与模拟充值.md": "M3 之后 M4–M7 排程规划：经济与存档底座/模拟充值 → 活动副本 → 将灵精灵 → 运营日常与合规收尾。",
        "INDEX.md": "本目录索引（每份文档一句话说明）。",
    }
    lines = [
        "# docs/ 文档索引（每份一句话说明）",
        "",
        "> 生成方式：`tools/make_handover.py` 自动汇总。除下列文档外，`rule_spec/` 子目录内另有 R01–R08 逐条详表，`shots/` 内为各轮验收截图基线（M1、M1.5-A、B2、B3 等）。",
        "",
        "| 文档（包内路径以 `docs/` 开头） | 一句话说明 |",
        "|---|---|",
    ]
    docs_dir = ROOT / "docs"
    md_names = sorted((set(p.name for p in docs_dir.glob("*.md")) | {"INDEX.md"}) - {"handover_report.md", "handover_link.md"})
    for name in md_names:
        p = docs_dir / name
        desc = desc_map.get(p.name)
        if not desc:
            title = p.stem
            with open(p, encoding="utf-8", errors="ignore") as f:
                for ln in f:
                    if ln.startswith("# "):
                        title = ln[2:].strip()[:80]
                        break
            desc = f"{title}（详见文件正文）。"
        lines.append(f"| `{p.name}` | {desc} |")
    lines += [
        "",
        "其它非 Markdown 产物：",
        "- `docs/sk_probe_trace.tsv`：`.sk` 段一解析游标追踪明细。",
        "- `docs/rule_spec/R01_*.md`–`R08_*.md`：八条规则的完整出处、原文片段与纯函数参考实现。",
        "- `docs/shots/`：M1/M1.5-A/B2/B3 等验收截图与基准图（B3 矩形外 MAD=0 对比基线依赖 `shots/m1/1_initial.png`）。",
        "",
        "> 包外交付说明：`docs/handover_report.md` 与 `docs/handover_link.md` 含最终 ZIP 哈希、/tmp 验收实测与外部下载链接，在打包完成后生成，随下载页/包外文件单独交付，未收进 ZIP 以免自引用哈希不一致。",
    ]
    return "\n".join(lines) + "\n"


def write_zip(entries, zip_path):
    # Build manifest first (no header; SELF row for MANIFEST.tsv so line count == file count)
    manifest_rows = []
    for ent in entries:
        size, sha = file_sha256_and_size(ent)
        manifest_rows.append(f"{ent['arc']}\t{size}\t{sha}")
    manifest_rows.append("MANIFEST.tsv\t0\tSELF")
    manifest_bytes = ("\n".join(manifest_rows) + "\n").encode("utf-8")

    zip_path.parent.mkdir(parents=True, exist_ok=True)
    if zip_path.exists():
        zip_path.unlink()
    with zipfile.ZipFile(zip_path, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=6, allowZip64=True) as zf:
        all_payload = [(ent["arc"], ent, False) for ent in entries] + [("MANIFEST.tsv", None, True)]
        all_payload.sort(key=lambda x: x[0])
        for arc, ent, is_manifest in all_payload:
            zi = zipfile.ZipInfo(arc, date_time=FIXED_DT)
            zi.compress_type = zipfile.ZIP_DEFLATED
            mode = 0o100755 if (arc == "verify.sh" or arc == "src/gradlew") else (ent["mode"] if ent else 0o100644)
            zi.external_attr = (mode & 0xFFFF) << 16
            if is_manifest:
                data = manifest_bytes
            else:
                data = entry_bytes(ent)
            zf.writestr(zi, data, compress_type=zipfile.ZIP_DEFLATED, compresslevel=6)
    total_files = len(entries) + 1
    return total_files


def sha256_file(p):
    h = hashlib.sha256()
    with open(p, "rb") as f:
        for chunk in iter(lambda: f.read(4 * 1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def make_volumes(zip_path, dist_dir):
    zip_size = zip_path.stat().st_size
    zsha = sha256_file(zip_path)
    # sha256 files usable by exact commands in prompt
    (dist_dir / f"{ZIP_NAME}.sha256").write_text(f"{zsha}  {ZIP_NAME}\n", encoding="utf-8")
    (dist_dir / "handover.zip.sha256").write_text(f"{zsha}  handover.zip\n", encoding="utf-8")

    # clean old volumes
    for old in dist_dir.glob("handover.zip.[0-9]*"):
        old.unlink()
    parts = []
    if zip_size > LIMIT_95:
        with open(zip_path, "rb") as f:
            idx = 1
            while True:
                chunk = f.read(VOL_SIZE)
                if not chunk:
                    break
                p = dist_dir / f"handover.zip.{idx:03d}"
                p.write_bytes(chunk)
                parts.append(p)
                idx += 1
    return {
        "zip_path": str(zip_path),
        "zip_name": ZIP_NAME,
        "zip_bytes": zip_size,
        "zip_sha256": zsha,
        "split_threshold_95mib": LIMIT_95,
        "split_performed": zip_size > LIMIT_95,
        "volumes": [{"name": p.name, "bytes": p.stat().st_size, "sha256": sha256_file(p)} for p in parts],
    }


def run_tmp_verify(dist_info):
    """H4: merge into /tmp, sha256sum -c, unzip, bash verify.sh, and verify MANIFEST lines==file count."""
    base = Path(f"/tmp/handover_verify_{os.getpid()}")
    if base.exists():
        shutil.rmtree(base)
    base.mkdir(parents=True)
    src_dir = Path(dist_info["zip_path"]).parent

    if dist_info["split_performed"]:
        # copy/symlink volumes into temp dir with exact names so glob handover.zip.0* works cleanly
        for v in dist_info["volumes"]:
            shutil.copy2(src_dir / v["name"], base / v["name"])
        shutil.copy2(src_dir / "handover.zip.sha256", base / "handover.zip.sha256")
        merge_cmd = "cat handover.zip.001 handover.zip.002 > handover.zip && sha256sum -c handover.zip.sha256"
        m = subprocess.run(["bash", "-c", merge_cmd], cwd=base, capture_output=True, text=True)
        merged_zip = base / "handover.zip"
    else:
        shutil.copy2(dist_info["zip_path"], base / ZIP_NAME)
        shutil.copy2(src_dir / f"{ZIP_NAME}.sha256", base / f"{ZIP_NAME}.sha256")
        merge_cmd = f"sha256sum -c {ZIP_NAME}.sha256"
        m = subprocess.run(["bash", "-c", merge_cmd], cwd=base, capture_output=True, text=True)
        merged_zip = base / ZIP_NAME

    ex_dir = base / "extracted"
    ex_dir.mkdir()
    u = subprocess.run(["unzip", "-q", str(merged_zip), "-d", str(ex_dir)], capture_output=True, text=True)
    v = subprocess.run(["bash", "verify.sh"], cwd=ex_dir, capture_output=True, text=True)

    # MANIFEST rows vs actual file count explicit check
    mf = ex_dir / "MANIFEST.tsv"
    mf_rows = len(mf.read_text(encoding="utf-8").splitlines()) if mf.is_file() else -1
    actual_files = sum(1 for p in ex_dir.rglob("*") if p.is_file() and not p.is_symlink())

    res = {
        "tmp_root": str(base),
        "merge_or_sha_cmd": merge_cmd,
        "merge_or_sha_returncode": m.returncode,
        "merge_or_sha_output": (m.stdout + m.stderr).strip(),
        "unzip_returncode": u.returncode,
        "unzip_stderr_tail": u.stderr[-500:],
        "verify_returncode": v.returncode,
        "verify_stdout": v.stdout.strip(),
        "verify_stderr_tail": v.stderr[-800:],
        "manifest_rows": mf_rows,
        "actual_extracted_files": actual_files,
        "manifest_matches_actual": mf_rows == actual_files and mf_rows > 0,
        "handover_sections_11_check": all(f"## {i}) " in (ex_dir / "HANDOVER.md").read_text(encoding="utf-8") for i in range(1, 12)),
        "all_pass": (m.returncode == 0 and u.returncode == 0 and v.returncode == 0 and mf_rows == actual_files and v.stdout.strip().endswith("PASS")),
    }
    with open("/tmp/handover_verify_result.json", "w", encoding="utf-8") as f:
        json.dump(res, f, ensure_ascii=False, indent=2)
    return res


def main():
    ap = argparse.ArgumentParser(description="Build reproducible handover ZIP + volumes + /tmp verify.")
    ap.add_argument("--dist-dir", default=str(ROOT / "handover_dist"))
    args = ap.parse_args()
    dist_dir = Path(args.dist_dir)
    dist_dir.mkdir(parents=True, exist_ok=True)

    # Ensure docs planning doc exists (created alongside; keep never overwritten silently unless missing)
    plan_doc = ROOT / "docs/后续规划_M3之后_PVE与模拟充值.md"
    if not plan_doc.is_file():
        raise SystemExit(f"missing planning doc: {plan_doc}")

    # Refresh docs/INDEX.md on disk and include inside ZIP
    (ROOT / "docs/INDEX.md").write_text(build_index_md(), encoding="utf-8")

    hm = build_handover_md()
    rm = build_readme_md()
    assert all(f"## {i}) " in hm for i in range(1, 12)), "HANDOVER 11 sections incomplete"
    hm_lines = len(hm.splitlines())
    print(f"HANDOVER.md lines={hm_lines} (target <=120); README.md lines={len(rm.splitlines())}")

    entries = collect_entries()
    zip_path = dist_dir / ZIP_NAME
    total_files = write_zip(entries, zip_path)
    info = make_volumes(zip_path, dist_dir)
    info["payload_entries_excl_manifest"] = len(entries)
    info["expected_files_in_zip"] = total_files
    vres = run_tmp_verify(info)
    info["tmp_verify"] = vres

    out_json = dist_dir / "handover_build_summary.json"
    out_json.write_text(json.dumps(info, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps({k: info[k] for k in ("zip_name", "zip_bytes", "zip_sha256", "split_performed", "volumes", "expected_files_in_zip")}, ensure_ascii=False, indent=2))
    print("TMP_VERIFY all_pass =", vres["all_pass"], "manifest_rows =", vres["manifest_rows"], "actual_files =", vres["actual_extracted_files"])
    print("VERIFY_RC =", vres["verify_returncode"], "TMP_ROOT =", vres["tmp_root"])
    if not vres["all_pass"]:
        print(vres["verify_stdout"])
        print(vres["verify_stderr_tail"])
        raise SystemExit(2)


if __name__ == "__main__":
    main()
