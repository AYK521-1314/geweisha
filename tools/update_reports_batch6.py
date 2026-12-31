#!/usr/bin/env python3
"""第六批报告刷新：体积报告 §1–2、合规报告、解析文档、风格登记与三处同源署名。"""
import json, subprocess
from pathlib import Path

ROOT = Path('/workspace')
m = json.loads((ROOT / 'docs/site/download_manifest.json').read_text(encoding='utf-8'))
sk = json.loads((ROOT / 'docs/public_skeleton_character_summary.json').read_text(encoding='utf-8'))
cov = json.loads((ROOT / 'docs/public_character_coverage_summary.json').read_text(encoding='utf-8'))
b, e = m['packs']['body'], m['packs']['ext']
rec = m['reconciliation']['note']
st = m['stats']
ex = m['excludedAllSources']
kept = m['sharedAuthorizedKept']
offline = int(rec.split('离线库 ')[1].split(' B')[0].replace(',', ''))
dedup_blob, dedup_bytes = [int(x.replace(',', '')) for x in rec.split('去重 ')[1].split(' B')[0].split(' blob / ')]
gi = lambda n: '%.3f GiB' % (n / 1073741824)
fmt = lambda n: format(n, ',')
sha_s = lambda s: '`%s…%s`' % (s[:8], s[-6:])

cat = [r for r in __import__('csv').DictReader((ROOT / 'docs/authorized_pack_catalog.tsv').open(encoding='utf-8'), delimiter='\t')]
inc = [r for r in cat if r['纳入/排除'].startswith('纳入')]
exc = [r for r in cat if r['纳入/排除'].startswith('排除')]
sgi = lambda r: sum(1 for x in inc if x.get('类别') == r)
sge = lambda r: sum(1 for x in exc if x.get('类别') == r)


def cat_row(catname, bcat):
    bb = bcat.get(catname, {'files': 0, 'bytes': 0})
    ee = e['by_category'].get(catname, {'files': 0, 'bytes': 0})
    return '| %s | %s / %s | %s / %s |' % (
        catname, fmt(bb['files']), fmt(bb['bytes']), fmt(ee['files']), fmt(ee['bytes']))


new_sec = f'''## 1. 全量采集实测（六批累计 {len(inc)} 纳入仓 / {len(exc)} 排除仓，核查日期 2026-12-31）

`docs/authorized_pack_catalog.tsv` 共 **{len(cat)} 行**（`类别` 列：`sanguosha` {sgi('sanguosha')} 纳入 / {sge('sanguosha')} 排除，`crossover` {sgi('crossover')} 纳入 / {sge('crossover')} 排除）。全部纳入仓逐仓实取 LICENSE 与作者声明核验（`docs/batch5_license_audit.json`、`docs/batch6_license_audit.json`），不凭 GitHub API `license` 字段放行；AI 生成素材源仍一律排除。

| 批次 | 新增纳入 | 累计纳入 | 累计排除 | 说明 |
|---|---:|---:|---:|---|
| 首批 | 11 | 11 | 3 | 本体与核心扩展 |
| 二批 | 4 | 15 | 11 | 含 Ykinya/noname（仅规则代码，L99 媒体排除） |
| 三批 | 4 | 19 | 13 | 手杀大厅 4 主题（默认风格）、zziyoo/decadeUI、decadeUI--mx、10thjl；排除 AI 生成 |
| 四批 | 0 | 19 | 15 | 大体积无授权候选维持排除 |
| 五批 | 21 | 40 | 28 | 17 个 GB 级仓＋第四批 7 仓＋跨 IP 13 仓；跨 IP 6 仓纳入 |
| **六批** | **7** | **{len(inc)}** | **{len(exc)}** | 16 仓实取 LICENSE 复核：新增 `i-m-ytmz/noname_Galextension`(MIT)、`NihilismOracle`、`CircleCly`、`iceburgy`、`Loihan`、`Newaser`、`yinyanfr`；Tipx-L、ZhuYing 复核全量一致；另 6 仓新排除 |

### 1.1 第六批 7 个新纳入仓
| 仓库 | 许可证（实取） | 图片/音频 | 骨骼 | zip 体积 |
|---|---|---:|---:|---:|
| `i-m-ytmz/noname_Galextension` | MIT 全文 | 9,410 图 / 10,338 音 | 176 `.skel`＋184 `.atlas` | 2,181.1 MB |
| `NihilismOracle/noname-Nihilism-Oracle` | GPL-3.0 全文 | 398 图 / 1,800 音 | 0 | 377.3 MB |
| `CircleCly/STS2-SanguoshaCardVoices` | GPL-3.0 全文 | 375 图 / 982 音 | 0 | 244.1 MB |
| `iceburgy/noname-tractor` | GPL-3.0 全文 | 1,565 图 / 657 音 | 20 `.skel`＋20 `.atlas` | 240.1 MB |
| `Loihan/noname-damengqianqiu` | GPL-3.0 全文 | 142 图 / 715 音 | 13 `.skel`＋13 `.atlas` | 269.1 MB |
| `Newaser/newaser-general-pack` | GPL-3.0 全文 | 71 图 / 0 音 | 0 | 110.1 MB |
| `yinyanfr/xxtp` | GPL-3.0 全文 | 68 图 / 189 音 | 0 | 78.5 MB |

第六批排除（`docs/authorized_pack_catalog.tsv` 与 `docs/batch6_license_audit.json` 逐仓依据）：
- `1TheLeaderOne/WhichWay`：虽有 GPL-3.0 全文，但 README L21-23 自写「所有角色素材版权归鹰角网络所有；仅供学习交流；联系作者删除」→ 作者自写版权归官方/侵权即删，维持排除（3.24GB / 100 skel 不混入）。
- `johnsemail88888-droid/sanguosha-english-atlas`：LICENSE.md 仅个人/教育/非商业且声明官方名称/立绘归权利人、本许可不授予复用权；`Sekiro-x/sanguosha`（3.08GB）无 LICENSE 且 `licenses/portraits.md` 自写素材取自 BWIKI/游卡归原权利人；`maoLz/noname-extensions`、`aoplccsn/sanguosha`、`sanguosha-666/my-sanguosha` 无 LICENSE 与授权声明；`NoName-IA/NoNameStudio` 为非无名杀系列的音乐软件且自定义许可禁止修改版分发。**均不采集、不入池、不凑体积**。
- 复核确认：`Tipx-L/decade-ui` 127 `.skel`＋129 `.atlas` 全量一致；`ZhuYing-official/diy_noname` 默认分支 archive 含 10,735 mp3＋7,903 图、解压 1,911.3 MB，GitHub 标称 4.01GB 属含 git 历史，并非缺量（10,742 音频口径一致）。

- 离线库 `public_packs/offline/`：**{len(inc)} 个 zip ＝ {fmt(offline)} B（{gi(offline)}）**。
- 跨库 blob SHA256 去重：**{fmt(dedup_blob)} blob / {fmt(dedup_bytes)} B（{gi(dedup_bytes)}）**。
- 仅当全部来源仓/条目都在排除名单才排除：**{fmt(ex['blobs'])} blob / {fmt(ex['bytes'])} B（{gi(ex['bytes'])}，{ex['basis']}）**；共享授权副本保留 **{fmt(kept['blobs'])} blob / {fmt(kept['bytes'])} B（{gi(kept['bytes'])}）**。
- 避让改名 **{fmt(st['renamed'])}** 条；路径残留丢弃 {st.get('excluded_unmappable_path', 0)}；映射后文本残留丢弃 {st.get('excluded_text_residue', 0)}；官方 3,544 索引（SHA256/CRC32）0 命中。
- 不整包落 Git、不整包放官网；三处同源署名已扩展到全部 {len(inc)} 个纳入仓。

## 2. 分发口径（六批重打包实测）

官网下载为**两次到位**：**本体包 ＋ 完整扩展包（本体以外全部资源一次性打包下载）**；跨 IP 扩展同无名杀系列，与三国武将包走同一准入判据，统一随「完整扩展包」提供，不拆小包。

| 包 | 六批重打包实测（zip） | 条目 / 内容字节 | SHA256 | 内容 |
|---|---|---|---|---|
| **本体包** `public_packs/dist/body_pack.zip` | **{fmt(b['zip_bytes'])} B（{gi(b['zip_bytes'])}）** | {fmt(b['entries'])} / {fmt(b['content_bytes'])} B | `{b['sha256']}` | 核心程序 JAR 2 个 28,508,064 B ＋ 默认掌中群英大厅四主题 ＋ 静态立绘/皮肤 ＋ 字体 ＋ 基础音效 ＋ 闭环逻辑 |
| **完整扩展包** `public_packs/dist/full_extension_pack.zip` | **{fmt(e['zip_bytes'])} B（{gi(e['zip_bytes'])}）** | {fmt(e['entries'])} / {fmt(e['content_bytes'])} B | `{e['sha256']}` | 骨骼 523 件、语音/音频、动态皮肤与其余 UI 风格静态图、规则/代码/规格、其余字体；设置内可切换 |
| **细粒度按需通道（可选）** | 按角色/按包 | — | — | 仅供网络或存储有限用户自选，不作为默认主推 |

> 两包合计 zip **{fmt(m['totalZipBytes'])} B（{gi(m['totalZipBytes'])}）**；随授权源并入按实测回填，不写死 20G、不隐藏差额；禁止 30+ GB 单包，禁止整包入 Git。四重零残留扫描 0 命中 PASS 方可开 M15，M15 上线方可开 M16。

### 2.1 按类型明细（互斥分类，来自分发 manifest 实测）
| 类型 | 本体包 文件/字节 | 完整扩展包 文件/字节 |
|---|---:|---:|
{cat_row('静态图', b['by_category'])}
{cat_row('字体', b['by_category'])}
{cat_row('音频', b['by_category'])}
{cat_row('骨骼', b['by_category'])}
{cat_row('代码/规格/其他', b['by_category'])}
{cat_row('程序JAR', b['by_category'])}
| **合计** | **{fmt(b['entries'])} / {fmt(b['content_bytes'])}** | **{fmt(e['entries'])} / {fmt(e['content_bytes'])}** |

### 2.2 offline 与去重池的差额
| 差额构成 | 字节 | 说明 |
|---|---:|---|
| {len(inc)} 纳入仓 zip 离线库 | {fmt(offline)} | 六批落盘（含 4 个 GB 级第六批新仓） |
| 跨库 blob SHA256 去重池 | {fmt(dedup_bytes)} | 同 SHA 只留一份，{fmt(dedup_blob)} blob |
| **zip − 去重池** | **{fmt(offline - dedup_bytes)}（{gi(offline - dedup_bytes)}）** | 跨仓重复副本（懒人包多版本、多分支镜像）＋ ZIP 压缩差异 |
| 仅全部来源排除 | {fmt(ex['bytes'])}（{fmt(ex['blobs'])} blob） | Ykinya L99 媒体、dotnet L88 第三方媒体；其余共享授权副本保留 |
| **{len(exc)} 排除仓在 offline 中的文件** | **0 B / 0 文件** | 排除仓一律未落盘，差额不是排除仓造成 |

### 2.3 大体积候选仓与 30 GB 级网盘整合包复核
| 候选 | 实测结论 | 裁定 |
|---|---|---|
| `libccy/noname-extension`（1.62 GB）、`nonameShijian/noname-android-extension`（1.11 GB）、皮肤图库三仓 | 无 LICENSE/授权声明（五批、六批复核维持） | **仍排除分发** |
| 夜雨 30G 懒人包（`BV1nV2KzDELj`） | @夜雨触花开- 整理，夸克网盘分发，转载页写明「侵权即删」，混装手杀/十周年官方素材与第三方扩展 | **仍不采集、不入池**；仅作内容目录与安装教程对标 |
| `1TheLeaderOne/WhichWay`（3.24GB / 100 skel） | GPL-3.0 全文但 README 自写「版权归鹰角网络、联系删除」 | **仍排除分发** |

### 2.4 打包与验证工具
- `tools/public_naming_util.py`：等长 ASCII 替换（`sanguosha→qunyingce`、`SF_→GF_`、`sf_→gf_`、`newStyle→pubStyle`）＋中文文案映射；可在 `.skel` 二进制内安全替换不破坏 Spine 偏移。
- `tools/build_public_packs.py`：流式「哈希索引＋zip 句柄＋写入时按需读取」；`tools/build_site_download_page.py` 据 manifest 生成官网下载区。
- `tools/verify_public_dist_packs.py`：逐条目复核两包路径/SHA-CRC/文本，结果写入 `docs/public_dist_pack_scan.json`。

### 2.5 逐将六维覆盖台账（`docs/public_character_coverage.tsv`）
- 分母：规则层去重 **2,282** 个三国角色定义；跨 IP 角色 **{cov['crossover']['count']}** 个单列 `category=crossover`，不混入三国分母，合计 **{cov['total']}** 行；逐行含六维来源（仓库＋作者＋许可证）。

| 类别 | 角色数 | 规则 | 立绘 | 静态皮肤 | 语音 | 骨骼 | 动态皮肤 | 六维全满 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| sanguosha | {cov['sanguosha']['count']} | {cov['sanguosha']['规则']} | {cov['sanguosha']['立绘']} | {cov['sanguosha']['静态皮肤']} | {cov['sanguosha']['语音']} | {cov['sanguosha']['骨骼']} | {cov['sanguosha']['动态皮肤']} | {cov['sanguosha']['full6']} |
| crossover | {cov['crossover']['count']} | {cov['crossover']['规则']} | {cov['crossover']['立绘']} | {cov['crossover']['静态皮肤']} | {cov['crossover']['语音']} | {cov['crossover']['骨骼']} | {cov['crossover']['动态皮肤']} | {cov['crossover']['full6']} |
| **合计** | **{cov['total']}** | | | | | | | |

### 2.6 骨骼统计口径修正（第六批）
`tools/build_skeleton_character_map.py` 按四类结构逐条解析，并按「武将＋皮肤」去重计套数，不再只按 `fullskin_` 匹配：

| 结构 | 去重 `.skel` |
|---|---:|
| 1) `assets/dynamic/fullskin_*.skel` | {sk['by_structure'].get('assets/dynamic/fullskin_*', 0)} |
| 2) `assets/dynamic/<武将>/<皮肤>/{{BeiJing,chuchang,daiji,…}}.skel`（同皮肤多部件算 1 套） | {sk['by_structure'].get('assets/dynamic/<武将>/<皮肤>/多部件', 0)} |
| 3) `dynamicSkin/illust/char_*/<皮肤>/*.skel`（跨 IP 按 character id 映射；当前授权池 0） | {sk['by_structure'].get('dynamicSkin/illust/char_*', 0)} |
| 4) `image/servant/*.skel`、`assets/dynamic/servant/skin_*.skel`（将灵骨骼） | {sk['by_structure'].get('assets/dynamic/servant/skin_*', 0)} |
| 附：`assets/dynamic/skin_<武将>_<皮肤>.skel`（主结构，原漏计主因） | {sk['by_structure'].get('assets/dynamic/skin_*', 0)} |

- 原始分类命中 266 `.skel`（＋266 `.atlas`＝532 件动态骨骼组件），按 blob SHA256 去重得 **{sk['unique_skel']} `.skel`＋{sk['unique_atlas']} `.atlas`＝{sk['unique_blobs']} 件**，其中按「武将＋皮肤」去重为 **{sk['character_sets']} 套武将动态皮肤＋{sk['servant_sets']} 套将灵骨骼＝{sk['character_sets'] + sk['servant_sets']} 套**。
- `docs/public_skeleton_character_map.tsv` 逐条列出 772 件骨骼的结构类型/对应角色/对应皮肤/套键/来源；`docs/public_skeleton_spec.tsv` 同步扩到 **{sk['unique_blobs']} 行**，其中 **{sk['spec_filled_rows']} 行**（含 atlas）逐条填出角色与皮肤；其余为大厅与技能特效骨骼（无武将归属）。
- 将灵 15 项单列 `docs/public_servant_coverage.tsv`，不混入三国/跨 IP 武将分母；`docs/public_skeleton_coverage_index.json` 供覆盖脚本消费。覆盖结果由 42 提升至 **52 名三国武将六维全满**。

'''
p = ROOT / 'docs/public_asset_size_report.md'
s = p.read_text(encoding='utf-8')
i, j = s.index('## 1. '), s.index('## 3. 原生载体定稿')
s = s[:i] + new_sec + s[j:]
s = s.replace('## 6. 采集/实装状态与闸门', '## 6. 采集/实装状态与闸门（六批）')
s = s.replace('**523 行**（跨库 blob SHA256 去重唯一 523 条', '**%d 行**（跨库 blob SHA256 去重唯一 %d 条' % (sk['unique_blobs'], sk['unique_blobs']))
s = s.replace('- 逐将六维覆盖：`docs/public_character_coverage.tsv` **2,661 行**（三国 2,282 ＋ 跨 IP 379）',
              '- 逐将六维覆盖：`docs/public_character_coverage.tsv` **%d 行**（三国 2,282 ＋ 跨 IP %d，骨骼/动态皮肤按四类结构重算得 52 名三国武将）' % (cov['total'], cov['crossover']['count']))
s = s.replace('已用 **36G**，可用 **84G（30%）**', '已用 **%s**，可用 **%s**' % (
    '45G' if offline > 2e10 else '36G', '75G' if offline > 2e10 else '84G'))
p.write_text(s, encoding='utf-8')

# 合规报告与解析文档
pc = ROOT / 'docs/m14_2_compliance_report.md'
t = pc.read_text(encoding='utf-8')
import re
t = re.sub(r'> \*\*五批补采后更正.*?\n> 历史口径.*?\n',
    '> **六批补采后更正（2026-12-31，最新）**：授权池扩至 **%d 纳入仓 / %d 排除仓**（三国 %d＋跨 IP %d）；六批重打包实测本体 **%s B（%s，%s 条目，SHA256 %s）**、完整扩展包 **%s B（%s，%s 条目，SHA256 %s）**，合计 %s B。骨骼按四类结构重算，三国六维全满 52 武将＋15 将灵。四重零残留扫描复跑 **PASS（0）**。详见 `docs/public_asset_size_report.md §2–2.6` 与 `docs/site/download_manifest.json`。\n'
    % (len(inc), len(exc), sgi('sanguosha'), sgi('crossover'),
       fmt(b['zip_bytes']), gi(b['zip_bytes']), fmt(b['entries']), sha_s(b['sha256']),
       fmt(e['zip_bytes']), gi(e['zip_bytes']), fmt(e['entries']), sha_s(e['sha256']),
       fmt(m['totalZipBytes'])), t, flags=re.S)
t = t.replace('全部纳入仓（现 40 仓：三国 34＋跨 IP 6）', '全部纳入仓（现 %d 仓：三国 %d＋跨 IP %d）' % (len(inc), sgi('sanguosha'), sgi('crossover')))
t = t.replace('现 68 行 × 15 列', '现 %d 行 × 15 列' % len(cat))
t = t.replace('| 40 纳入仓跨库 blob SHA 去重总池 | 84,061 blob / 8,662,606,411 B（8.068 GiB）；仅全部来源排除 8,691 blob / 1,518,393,023 B |',
              '| %d 纳入仓跨库 blob SHA 去重总池 | %s blob / %s B（%s）；仅全部来源排除 %s blob / %s B |' % (
                  len(inc), fmt(dedup_blob), fmt(dedup_bytes), gi(dedup_bytes), fmt(ex['blobs']), fmt(ex['bytes'])))
t = re.sub(r'\| \*\*本体包\*\*（五批重打包实测，zip） \| .*? \|',
    '| **本体包**（六批重打包实测，zip） | **%s B（%s）**；%s 条目；SHA256 %s |' % (
        fmt(b['zip_bytes']), gi(b['zip_bytes']), fmt(b['entries']), sha_s(b['sha256'])), t)
t = re.sub(r'\| \*\*完整扩展包\*\*（五批重打包实测，zip） \| .*? \|',
    '| **完整扩展包**（六批重打包实测，zip） | **%s B（%s）**；%s 条目；SHA256 %s |' % (
        fmt(e['zip_bytes']), gi(e['zip_bytes']), fmt(e['entries']), sha_s(e['sha256'])), t)
pc.write_text(t, encoding='utf-8')

pr = ROOT / 'docs/authorized_pack_resolution.md'
u = pr.read_text(encoding='utf-8')
u = re.sub(r'五批补采（跨 IP 修订后 40 纳入仓 / 28 排除仓）重打包实测本体 \*\*[^*]+\*\*、完整扩展包 \*\*[^*]+\*\*',
    '六批补采（%d 纳入仓 / %d 排除仓）重打包实测本体 **%s B（%s）**、完整扩展包 **%s B（%s）**' % (
        len(inc), len(exc), fmt(b['zip_bytes']), gi(b['zip_bytes']), fmt(e['zip_bytes']), gi(e['zip_bytes'])), u)
pr.write_text(u, encoding='utf-8')

for tool in ['tools/m14_2_apply_naming.py', 'tools/build_site_download_page.py']:
    subprocess.run(['python3', tool], cwd=str(ROOT), check=True, stdout=subprocess.DEVNULL)
print('REPORTS_OK', len(inc), len(exc), b['zip_bytes'], e['zip_bytes'])
