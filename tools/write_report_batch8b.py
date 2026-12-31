#!/usr/bin/env python3
"""第八批·四条维度交叉补采：生成体积报告 §1–2 与 §6，同步合规/解析文档。"""
import collections, csv, json, re, subprocess
from pathlib import Path
ROOT=Path('/workspace')
m=json.loads((ROOT/'docs/site/download_manifest.json').read_text(encoding='utf-8'))
sk=json.loads((ROOT/'docs/public_skeleton_character_summary.json').read_text(encoding='utf-8'))
cov=json.loads((ROOT/'docs/public_character_coverage_summary.json').read_text(encoding='utf-8'))
gap=json.loads((ROOT/'docs/public_character_gap_summary.json').read_text(encoding='utf-8'))
b,e=m['packs']['body'],m['packs']['ext']
fmt=lambda n: format(n,',')
gi=lambda n:'%.3f GiB'%(n/1073741824)
cat=list(csv.DictReader((ROOT/'docs/authorized_pack_catalog.tsv').open(encoding='utf-8'),delimiter='\t'))
inc=[r for r in cat if r['纳入/排除'].startswith('纳入')]
exc=[r for r in cat if r['纳入/排除'].startswith('排除')]
bycat=collections.Counter((r['类别'],r['纳入/排除'][:2]) for r in cat)
offline=int(m['reconciliation']['note'].split('离线库 ')[1].split(' B')[0].replace(',',''))
dd_blob,dd_bytes=[int(x.replace(',','')) for x in m['reconciliation']['note'].split('去重 ')[1].split(' B')[0].split(' blob / ')]
ex=m['excludedAllSources']; kept=m['sharedAuthorizedKept']; st=m['stats']
bs=sk['by_structure']
servant=bs.get('image/servant/*.skel',0)+bs.get('image/servant/dynamic/*',0)+bs.get('assets/dynamic/servant/skin_*',0)
multi=bs.get('dynamic/<武将>/<皮肤>/多部件',0)

def crow(name,bcat):
    bb=bcat.get(name,{'files':0,'bytes':0}); ee=e['by_category'].get(name,{'files':0,'bytes':0})
    return '| %s | %s / %s | %s / %s |'%(name,fmt(bb['files']),fmt(bb['bytes']),fmt(ee['files']),fmt(ee['bytes']))

sec=f'''## 1. 全量采集实测（第八批·四条维度交叉补采后累计 {len(inc)} 纳入仓 / {len(exc)} 排除仓，核查日期 2026-12-31）

`docs/authorized_pack_catalog.tsv` 共 **{len(cat)} 行**（`类别`：`sanguosha` {bycat[('sanguosha','纳')]} 纳入 / {bycat[('sanguosha','排')]} 排除，`crossover` {bycat[('crossover','纳')]} 纳入 / {bycat[('crossover','排')]} 排除，`offline_bundle` {bycat[('offline_bundle','排')]} 排除登记）。全部逐仓实取 LICENSE 与作者声明核验（批次审计 `docs/batch5_license_audit.json`～`docs/batch8b_license_audit.json`），不凭 API `license` 字段放行；AI 生成素材源仍一律排除。**本轮不调整静态皮肤归属与本体/扩展切分，只补采缺口。**

| 批次 | 新增纳入 | 累计纳入 | 累计排除 | 说明 |
|---|---:|---:|---:|---|
| 首批～四批 | 19 | 19 | 15 | 本体、核心扩展、UI 风格层与大厅；无授权大仓维持排除 |
| 五批 | 21 | 40 | 28 | GB 级仓＋跨 IP 修订；跨 IP 6 仓纳入 |
| 六批 | 7 | 47 | 34 | i-m-ytmz/noname_Galextension(MIT) 等 7 仓 |
| 七批前置（数量判定与定向补采） | 2（仅代码层） | 49 | 38 | Mogara/QSanguosha、02berry 仅代码层；夜雨/倘若离线源登记 |
| 七批·修正检索策略与整包补采 | 10 | 59 | 44 | 改按 `stars:0 + size:>200000 + pushed:>2026-06-01` 补搜；10 仓 GPL 整包纳入 |
| **八批·四条维度交叉补采** | **18** | **{len(inc)}** | **{len(exc)}** | 作者/文件/平台/依赖链四维检索，新增 18 仓（含 `xiaojuqs/noname` 4.02GB、842 `.skel`＋913 `.atlas`）＋排除 2 仓 |

### 1.1 第八批四条维度交叉检索记录（`docs/batch8_*_discovery.json`）
1. **作者维度**：从 59 仓 README/致谢/info.json 提取 **161 个作者 handle**，逐个 `user:<作者>` 扫名下全部仓库 → **112 个候选**，实取 LICENSE 验证 **65 个**；新增 `polarbear037/personal-decadeUI`（708MB，100 `.skel`）、`RancherJie/noname_xingbei`、`Shu-Ying/noname-shuying`、`Buzzshock/decadeUI`、`nonameShijian/noname-shijian-android`、`iceburgy/noname-tractor-old`、`nineMangos/PS-character`(AGPL-3.0)、`KoWming/Noname-PSVita` 等。
2. **文件维度**：grep.app 触发 Vercel 校验、GitHub 未认证 Code Search 需登录；改以 GitHub Search API 按「`stars:0 size:>200000 pushed:>2026-06-01`」「无名杀 整合 in:name,description,readme」「十周年/手杀/懒人包」「QSanguosha」多组查询反查承载仓 → 新增 `Mogara/QSanguosha-v2`、`Mogara/QSanguosha-For-Hegemony`（GPL-3.0＋MCFR 非商业）、`orochiwhf123/Qsanguosha-v1-orochiwhf`、`yooruh/BTS_for_noname`、`a1544676809/QSanguosha-v2` 等。
3. **平台维度**：GitLab API 检出 17 项（4 项无名杀/QSanguosha 相关，多为镜像或小型扩展，已登记 `docs/batch8_gitlab_discovery.json`）；Gitee 搜索 API 空返回、Codeberg 拒绝本机 IP，未从此两平台采集。
4. **依赖链维度**：由 README「原千幻聆音扩展地址」「皮肤切换/十周年UI/千幻聆音」反查上游授权作者 → 新增 `xiaojuqs/noname`（GPL-3.0 全文，4.02GB zip，9,949 图 / 7,987 音 / **842 `.skel`＋913 `.atlas`**）与 `he2009/QianhuanLingyin`（GPL-3.0 全文，150MB，19 `.skel`＋20 `.atlas`）。
5. **新排除 2 仓**：`Ar-Ess/Split_Duty_NoNameBros`（MIT 但是非本系列像素 RPG）、`DZDcyj/QSGS-v2-Lua`（无 LICENSE）；B 站动态/公众号仅作依赖名线索，夜雨 30G 整合包仅作覆盖标尺不作来源。

- 离线库 `public_packs/offline/`：**{len(inc)} 个 zip ＝ {fmt(offline)} B（{gi(offline)}）**。
- 跨库 blob SHA256 去重：**{fmt(dd_blob)} blob / {fmt(dd_bytes)} B（{gi(dd_bytes)}）**。
- 仅当全部来源仓/条目都在排除名单才排除：**{fmt(ex['blobs'])} blob / {fmt(ex['bytes'])} B（{gi(ex['bytes'])}）**；共享授权保留 **{fmt(kept['blobs'])} blob / {fmt(kept['bytes'])} B（{gi(kept['bytes'])}）**。
- 避让改名 **{fmt(st['renamed'])}** 条；文本残留丢弃 {st.get('excluded_text_residue', 0)} 条；官方 3,544 索引命中剔除 {st.get('excluded_official_hash', 0)} 条；成品两包复扫 0 命中。
- **不整包落 Git、不整包放官网**；三处同源署名扩展到全部 {len(inc)} 个纳入仓。

## 2. 分发口径（第八批重打包实测）

静态皮肤归入完整扩展包即可，本体包与本/扩切分不作为补采原因、不单独立项调整；官网下载区按实测回填，不写死 8.194 GiB。

| 包 | 第八批重打包实测（zip） | 条目 / 内容字节 | SHA256 | 内容 |
|---|---|---|---|---|
| **本体包** `public_packs/dist/body_pack.zip` | **{fmt(b['zip_bytes'])} B（{gi(b['zip_bytes'])}）** | {fmt(b['entries'])} / {fmt(b['content_bytes'])} B | `{b['sha256']}` | 核心程序 JAR 2 个 28,508,064 B ＋ 默认掌中群英大厅四主题 ＋ 静态立绘/皮肤 ＋ 字体 ＋ 基础音效 ＋ 闭环逻辑 |
| **完整扩展包** `public_packs/dist/full_extension_pack.zip` | **{fmt(e['zip_bytes'])} B（{gi(e['zip_bytes'])}）** | {fmt(e['entries'])} / {fmt(e['content_bytes'])} B | `{e['sha256']}` | 骨骼 {fmt(e['by_category']['骨骼']['files'])} 件、音频 {fmt(e['by_category']['音频']['files'])} 条、静态图 {fmt(e['by_category']['静态图']['files'])} 件、代码/规格 {fmt(e['by_category']['代码/规格/其他']['files'])} 件、字体 {fmt(e['by_category']['字体']['files'])} 件；设置内可切换 |
| **细粒度按需通道（可选）** | 按角色/按包 | — | — | 仅供网络或存储有限用户自选，不作为默认主推 |

> 两包合计 zip **{fmt(m['totalZipBytes'])} B（{gi(m['totalZipBytes'])}）**；随授权源并入按实测回填，不写死、不隐藏差额；禁止 30+ GB 单包，禁止整包入 Git。四重零残留扫描 0 命中 PASS 方可开 M15，M15 上线方可开 M16。

### 2.1 按类型明细（互斥分类，来自分发 manifest 实测）
| 类型 | 本体包 文件/字节 | 完整扩展包 文件/字节 |
|---|---:|---:|
{crow('静态图', b['by_category'])}
{crow('字体', b['by_category'])}
{crow('音频', b['by_category'])}
{crow('骨骼', b['by_category'])}
{crow('代码/规格/其他', b['by_category'])}
{crow('程序JAR', b['by_category'])}
| **合计** | **{fmt(b['entries'])} / {fmt(b['content_bytes'])}** | **{fmt(e['entries'])} / {fmt(e['content_bytes'])}** |

### 2.2 offline 与去重池差额
| 差额构成 | 字节 | 说明 |
|---|---:|---|
| {len(inc)} 纳入仓 zip 离线库 | {fmt(offline)} | 八批落盘 |
| 跨库 blob SHA256 去重池 | {fmt(dd_bytes)} | 同 SHA 只留一份，{fmt(dd_blob)} blob |
| **zip − 去重池** | **{fmt(offline - dd_bytes)}（{gi(offline - dd_bytes)}）** | 跨仓重复副本＋ZIP 压缩差异 |
| 仅全部来源排除 | {fmt(ex['bytes'])}（{fmt(ex['blobs'])} blob） | Ykinya L99、dotnet L88、Mogara/02berry 声明排除媒体 |
| **{len(exc)} 排除仓在 offline 中的文件** | **0 B / 0 文件** | 排除仓一律未落盘 |

### 2.3 口径与离线整合包
静态皮肤归完整扩展包，本体/扩展切分不调整；夜雨 30G 与倘若懒人包作为本地离线源登记于 `docs/authorized_pack_catalog.tsv`（`offline_bundle`）与 `docs/offline_bundle_registry.tsv`，仅目录清单与声明分层，不进 Git/官网；无 LICENSE/侵权即删/AI 生成源一律排除，不为凑体积混入。

### 2.4 打包与验证工具
`tools/public_naming_util.py`（等长避让＋文本映射＋`.skel` 二进制残留检查）、`tools/build_public_packs.py`（流式打包＋哈希缓存）、`tools/build_site_download_page.py`、`tools/verify_public_dist_packs.py`（逐条目路径/SHA-CRC/文本复核）、`tools/build_skeleton_character_map.py`（四类结构＋多来源最优归属）、`tools/build_character_coverage.py`、`tools/build_character_gap.py`。

### 2.5 逐将六维覆盖台账（`docs/public_character_coverage.tsv`）
规则层分母 **2,282** 三国＋**{cov['crossover']['count']}** 跨 IP＝**{cov['total']}** 行，逐行含六维来源（仓库＋作者＋许可证）。

| 类别 | 角色数 | 规则 | 立绘 | 静态皮肤 | 语音 | 骨骼 | 动态皮肤 | 六维全满 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| sanguosha | {cov['sanguosha']['count']} | {cov['sanguosha']['规则']} | {cov['sanguosha']['立绘']} | {cov['sanguosha']['静态皮肤']} | {cov['sanguosha']['语音']} | {cov['sanguosha']['骨骼']} | {cov['sanguosha']['动态皮肤']} | {cov['sanguosha']['full6']} |
| crossover | {cov['crossover']['count']} | {cov['crossover']['规则']} | {cov['crossover']['立绘']} | {cov['crossover']['静态皮肤']} | {cov['crossover']['语音']} | {cov['crossover']['骨骼']} | {cov['crossover']['动态皮肤']} | {cov['crossover']['full6']} |
| **合计** | **{cov['total']}** | | | | | | | |

### 2.6 防重核对：扩展命名映射与 1,748→3,229 行骨骼
对上一轮 `docs/public_skeleton_spec.tsv` 1,748 行中 1,376 条无归属项逐条按扩展命名重算：`dynamic/<武将>/<皮肤>/…`（不限 `assets/` 前缀）、数字 ID/拼音缩写、`dynamicSkin/illust/char_*`、`image/servant/*.skel` 与 `image/servant/dynamic/*`、多来源最优结构归属。结果补回 5 套 `extension/天庭/dynamic/` 神话/跨 IP 角色皮肤（太上老君、女娲、神徐盛、神诸葛果、财神），其余 1,358 行确认均为大厅/技能特效/动态背景（仅 4 行 `动态背景` 保留在 `dynamic` 路径但无角色归属）。**确认已采骨骼无漏算**。

第八批 18 仓并入后跨库去重 **{fmt(sk['unique_skel'])} `.skel`＋{fmt(sk['unique_atlas'])} `.atlas`＝{fmt(sk['unique_blobs'])} 件**，其中 `UI/特效` {fmt(bs.get('UI/特效',0))} 件；按「武将＋皮肤」去重为 **{sk['character_sets']} 套武将动态皮肤＋{sk['servant_sets']} 套将灵＝{sk['character_sets']+sk['servant_sets']} 套**；`docs/public_skeleton_spec.tsv` {fmt(sk['unique_blobs'])} 行，其中 **{fmt(sk['spec_filled_rows'])} 行**逐条填出角色/皮肤。四类结构分布：`fullskin_*` {bs.get('assets/dynamic/fullskin_*',0)}、`dynamic/<武将>/<皮肤>/多部件` {multi}、`dynamicSkin/illust/char_*` {bs.get('dynamicSkin/illust/char_*',0)}、将灵 {servant}、附 `skin_<武将>_<皮肤>` {bs.get('assets/dynamic/skin_*',0)}。上一轮 106 件 vs 94 套的 12 套差额已对平（4 组 `fullskin_*`/`skin_*` 多版本＋4 组多部件拆件 8 件，逐条证据见 `docs/public_skeleton_character_map.tsv`）。

### 2.7 数量判定与缺项（第八批）
按 2,661 角色分母，**仍未收齐，禁止以静态皮肤位置或统计方式降级/缩减套数**：{sk['character_sets']} 套武将动皮（约 {sk['character_sets']/2661*100:.1f}%）、{cov['sanguosha']['full6']} 名三国武将六维全满（约 {cov['sanguosha']['full6']/2282*100:.1f}%）、扩展包 {gi(e['zip_bytes'])}。`docs/public_character_gap.tsv` 按「缺骨骼→缺语音→缺动皮」排序，剩余缺骨骼 {gap['missing']['缺骨骼']}、缺动皮 {gap['missing']['缺动皮']}、缺语音 {gap['missing']['缺语音']}、缺静态皮肤 {gap['missing']['缺静态皮肤']}、缺立绘 {gap['missing']['缺立绘']}、缺规则 {gap['missing']['缺规则']}，全部作为第八批后续检索清单。官网下载区标注「当前实测值，随授权源并入按实测回填」。

'''
p=ROOT/'docs/public_asset_size_report.md'
s=p.read_text(encoding='utf-8')
i,j=s.index('## 1. '),s.index('## 3. 原生载体定稿')
s=s[:i]+sec+s[j:]
k=s.index('## 6. 采集/实装状态与闸门')
s=s[:k]+f'''## 6. 采集/实装状态与闸门（第八批）
- 骨骼 spec：`docs/public_skeleton_spec.tsv` **{fmt(sk['unique_blobs'])} 行**（跨库去重），`docs/public_skeleton_character_map.tsv` 逐条列出结构/角色/皮肤/来源；zziyoo（子右）同 SHA 重复源署名保留。
- 逐将六维覆盖：`docs/public_character_coverage.tsv` **{cov['total']} 行**（三国 2,282＋跨 IP 379），缺项驱动清单 `docs/public_character_gap.tsv`。
- 三处同源署名已覆盖 {len(inc)} 纳入仓；`SettingsPage.java`、`HallGame.java` SHA 未变，core 1066 class 纯净 PASS。
- **四重零残留扫描 PASS（0 命中）**：`docs/public_zero_residue_report.md` 与 `docs/public_dist_pack_scan.json`（本体 {fmt(b['entries'])} 条＋扩展 {fmt(e['entries'])} 条 0 命中）。**M15 闸门解锁，M15 官网未上线前 M16 锁死**。
- 磁盘使用：见最终汇报（根分区 125G）。

'''
p.write_text(s,encoding='utf-8')

# 合规报告与解析文档
pc=ROOT/'docs/m14_2_compliance_report.md'; t=pc.read_text(encoding='utf-8')
t=re.sub(r'> \*\*六批补采后更正.*?\n> 历史口径.*?\n',
 '> **第八批·四条维度交叉补采后更正（2026-12-31，最新）**：授权池 **%d 纳入仓 / %d 排除仓**；实测本体 **%s B（%s，%s 条目，SHA256 `%s…%s`）**、完整扩展包 **%s B（%s，%s 条目，SHA256 `%s…%s`）**，合计 %s B。骨骼按四类结构与防重核对重算为 %d 套武将动皮＋%d 套将灵、%d 名三国武将六维全满，仍未收齐。四重零残留扫描 **PASS（0）**。\n' % (
   len(inc),len(exc),fmt(b['zip_bytes']),gi(b['zip_bytes']),fmt(b['entries']),b['sha256'][:8],b['sha256'][-6:],
   fmt(e['zip_bytes']),gi(e['zip_bytes']),fmt(e['entries']),e['sha256'][:8],e['sha256'][-6:],fmt(m['totalZipBytes']),
   sk['character_sets'],sk['servant_sets'],cov['sanguosha']['full6']), t, flags=re.S)
pc.write_text(t,encoding='utf-8')
pr=ROOT/'docs/authorized_pack_resolution.md'; u=pr.read_text(encoding='utf-8')
u=re.sub(r'六批补采（[^*]*）重打包实测本体 \*\*[^*]+\*\*、完整扩展包 \*\*[^*]+\*\*',
 '第八批交叉补采（%d 纳入仓 / %d 排除仓）重打包实测本体 **%s B（%s）**、完整扩展包 **%s B（%s）**' % (
   len(inc),len(exc),fmt(b['zip_bytes']),gi(b['zip_bytes']),fmt(e['zip_bytes']),gi(e['zip_bytes'])),u)
pr.write_text(u,encoding='utf-8')
for tool in ['tools/m14_2_apply_naming.py','tools/build_site_download_page.py']:
    subprocess.run(['python3',tool],cwd=str(ROOT),check=True,stdout=subprocess.DEVNULL)
print('BATCH8B_REPORTS_OK',len(inc),len(exc),b['zip_bytes'],e['zip_bytes'],sk['character_sets'],cov['sanguosha']['full6'])
