# M14-0 授权开源包中心决议（核查日期 2026-12-30）

## Decision: Pilot
- **Target Repo**: `libnoname/noname`、`lieren2023/noname-for-dummies` 与 12 个候选扩展/美术仓（全表见 `docs/authorized_pack_catalog.tsv`）
- **Context / Constraints**: 公开线免费、无真实充值、非商业；按「包自身许可证与作者声明」准入，代码 GPL-3.0/LGPL-2.1/AGPL-3.0-or-later/AGPL-3.0/MIT 可用（AGPL 须履行网络条款、授权与署名同源公示），美术按包自身许可证与作者声明（Ykinya README L99 明确排除媒体）；官网分发为「本体包 ＋ 完整扩展包（本体以外全部资源一次性打包下载）」两次到位，第八批交叉补采（77 纳入仓 / 46 排除仓）重打包实测本体 **9,445,494,357 B（8.797 GiB）**、完整扩展包 **7,668,814,455 B（7.142 GiB）**，随授权源并入按实测回填、不写死「约 20G」；不合成 30+ GB 单包，严禁整包入 Git
- **Executive Rationale**: 目录清单实计 2,271 个 GPL 角色定义（满足 2000+ 规则层计数），但懒人包 146 套 `.skel/.atlas` 全部位于「十周年UI」，属明显官方素材已排除；授权骨骼缺口未闭合，故只给 Pilot，待 M14-1 替换与 M14-2 文本重写后复评。

## 5W1H 速览
| 维度 | 一句话回答 | 证据等级 | 关键证据 |
|---|---|---|---|
| **What** | 可插拔 GPL 规则代码 + CC0/CC-BY 美术层的四层包中心 | [已验证] | `ExtPackManifest.java`、`ExtPackManager.java`、`tools/public_pack_import.py` |
| **Why** | 本体与扩展分两次到位（不合成 30+ GB 单包），先清单→分层→去重→M6 manifest 一键导入 | [已验证] | `lieren2023/noname-for-dummies` 树 14,604 blob / 1.68GB；jsDelivr 50MB 上限拒绝 |
| **Who** | 上游 libnoname（GPL-3.0, 5,443★）、lieren2023（GPL-3.0, 818★）等 14 仓 | [已验证] | `docs/authorized_pack_catalog.tsv` 采集于 2026-12-30 |
| **When** | 本体 2013 起、2026-12-30 仍在提交；懒人包 2026-11-30 更新 | [已验证] | GitHub `/commits/{branch}` HEAD 日期与 SHA |
| **Where** | 仅公开线 `public_packs/imported/`，与自用线 `laya-client/` 物理隔离 | [已验证] | `public_packs/imported/state.json` |
| **How** | zip 导入→SHA256/许可证校验→生成 M6 manifest→开关/排序热重启 | [已验证] | 实测导入 2 包，41+39 文件，0 路径穿越 |

## 分层与去重（真实计数）
- **代码层（纳入）**：`lieren2023/noname-for-dummies` 的 `character/` 39 个 JS（12,667,989 B），实计 **2,271** 条角色定义；`libnoname/noname` 495 个 character 代码文件作规则参考。全部 GPL-3.0，须同协议开源并保留出处。
- **素材层（排除）**：懒人包 146 `.skel` + 147 `.atlas` 全在 `extension/十周年UI/assets/`，本体 9,892 `.mp3` / 3,782 `.jpg` / 881 `.png` / 9 `.ttf` 未提供 CC 授权 → **0 进入公开分发**。已排除无 LICENSE 的 `acalmlake/noname_dynamic_skin`、`sturgeone/noname-skin-switch-modded` 及 `Tipx-L/decade-ui` UI 美化包。
- **授权小包（纳入实测）**：`juanowen/cc3-spine-clothes` CC0-1.0（41 文件，333,828 B，SHA256 `00509c03…094bf`）。
- **跨库去重**：`noname` 15,660 唯一 blob + `dummies` 13,422，重叠 8,811，合并唯一 20,271 文件；按 blob SHA 去重，不重复入库。

## 一键导入实测
| 包 | 层 | 许可证 | 文件 | zip SHA256 | 结果 |
|---|---|---|---|---|---|
| cc3-spine-clothes | UiThemePack | CC0-1.0 | 41 | `00509c03…094bf` | 通过，0 拒收 |
| dummies-character-rules | RulePack | GPL-3.0 | 39 | `8b34d140…75cd` | 通过，2,271 角色定义 |

## 缺口与闸门
1. **授权骨骼 0 套**：146 套官方骨骼已排除，公开线须继续筛 CC0/CC-BY 骨骼包或自研程序化骨骼，再满足「全套动画骨骼」硬判据。
2. **专有文本 9 处（M14-2 已清零）**：按 `docs/public_naming_map.json` 将 GPL 角色代码 9 处专有文本与 UI 风格层显示名/配置键/子主题同批避让改名重写，四重零残留扫描含 UI 风格层 8 文件复扫 **PASS（0 命中）**（`docs/public_zero_residue_report.md`）。
3. **闸门（现行）**：M14-2 四重扫描 **PASS（0）** → **M15 官网闸门解锁**；M15 官网未上线前 **M16 两分钟 CG 保持锁死**。三处同源署名见 `docs/site/credits.html`、`m1_hall/config/credits.txt`、`public_packs/imported/NOTICE_ATTRIBUTION.md`。

## 磁盘使用（2026-12-30）
根分区 125G，已用 9.4G，可用 110G（8%）；本轮新增 `public_packs/` 约 13M（39 个 GPL 规则 JS + CC0 材质小包 + manifest），未落任何 30GB 整包。
