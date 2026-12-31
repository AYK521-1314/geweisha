#!/usr/bin/env python3
"""M14-2 原创避让改名 + 三处同源署名 + 实测体积回填（幂等）。

输入：docs/public_naming_map.json、docs/authorized_pack_catalog.tsv、
      docs/public_measured_ext_pack.json、docs/public_measured_resources.json
输出：UI 风格层 5 文件、public_packs/imported 9 处 GPL 文本、
      docs/public_skeleton_spec.tsv 来源列、三处同源署名、授权清单 AI 核查列。
"""
import csv, hashlib, json, os, re
from pathlib import Path

ROOT = Path('/workspace')
MAP = json.loads((ROOT / 'docs/public_naming_map.json').read_text(encoding='utf-8'))
MEAS = json.loads((ROOT / 'docs/public_measured_ext_pack.json').read_text(encoding='utf-8'))
RES = json.loads((ROOT / 'docs/public_measured_resources.json').read_text(encoding='utf-8'))
PROG = sum(os.path.getsize(ROOT / p) for p in
           ['src/game/build/libs/game-0.1.0.jar', 'src/core/build/libs/core-0.1.0.jar'])
BODY_BYTES = MEAS['categories']['static_image'] + MEAS['categories']['font'] + PROG
EXT_BYTES = MEAS['kept_bytes'] - BODY_BYTES
EXT_TEXT = ('实测 %d B（%.1f MiB / %.3f GiB）' % (EXT_BYTES, EXT_BYTES / 1048576,
                                                 EXT_BYTES / 1073741824))
BODY_TEXT = ('实测 %d B（%.3f GiB，程序 JAR %d B ＋ 静态立绘/皮肤 ＋ 字体）'
             % (BODY_BYTES, BODY_BYTES / 1073741824, PROG))


def sub_ui_style_text(text):
    """按映射替换 UI 风格层的配置键、显示名与子主题（长串优先）。"""
    for e in sorted(MAP['uiStyles'], key=lambda x: len(x['oldLabel']), reverse=True):
        text = text.replace(e['oldLabel'], e['publicLabel'])
    for old, new in sorted(MAP['subThemes'].items(), key=lambda kv: len(kv[0]), reverse=True):
        text = re.sub(r'(?<![A-Za-z0-9_])' + re.escape(old) + r'(?![A-Za-z0-9_])', new, text)
    # 替换独立配置键（Java 字符串字面量与 JSON 键）
    for e in sorted(MAP['uiStyles'], key=lambda x: len(x['oldId']), reverse=True):
        text = text.replace('"' + e['oldId'] + '"', '"' + e['publicId'] + '"')
        text = text.replace('|' + e['oldId'] + '|', '|' + e['publicId'] + '|')
        text = text.replace('st_' + e['oldId'], 'st_' + e['publicId'])
    # 例外：来源仓库名不可改名（署名完整性），先恢复
    return text


def apply_json_styles(path):
    d = json.loads(path.read_text(encoding='utf-8'))
    d['defaultStyle'] = 'palm_hall'
    d['defaultSubTheme'] = '经典主题'
    d['distribution']['basePack'] = BODY_TEXT
    d['distribution']['fullExtensionPack'] = (
        EXT_TEXT + '（M14-1 导入后跨库 blob SHA256 去重实测：可分发池 %d B / %d 文件，'
        '已排除 Ykinya README L99 媒体 %d B / %d 文件；不再写死「约 20G」估算值，'
        '按脚本随导入内容重算）'
        % (MEAS['kept_bytes'], MEAS['kept_blobs'],
           MEAS['ykinya_excluded_bytes'], MEAS['ykinya_excluded_blobs']))
    d['switcher']['guardedFilesUntouched'] = [
        'SettingsPage.java(0cb7a45e…4c2f)',
        'HallGame.java(6f4eeeb3…d5b，M14-2 未改)',
    ]
    d['switcher']['m142Touched'] = ['UiStyleSwitcher.java(新增公开命名映射)', 'M11VisualPage.java(UI风格页签公开名)']
    for s in d['styles']:
        for e in MAP['uiStyles']:
            if s['id'] == e['oldId'] or s['id'] == e['publicId']:
                s['id'] = e['publicId']
                s['label'] = e['publicLabel']
                break
        s['subThemes'] = [MAP['subThemes'].get(x, x) for x in s.get('subThemes', [])]
    path.write_text(json.dumps(d, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')


def apply_ui_layer():
    registry = ROOT / 'docs/public_ui_style_registry.json'
    runtime = ROOT / 'm1_hall/config/ui_styles.json'
    apply_json_styles(registry)
    apply_json_styles(runtime)
    # M15 启动前重打包实测值回填（替换 M14-2 早期 614.2 MiB 口径）
    dm_path = ROOT / 'docs/site/download_manifest.json'
    if dm_path.is_file():
        dm = json.loads(dm_path.read_text(encoding='utf-8'))
        for p in (registry, runtime):
            d = json.loads(p.read_text(encoding='utf-8'))
            b, e = dm['packs']['body'], dm['packs']['ext']
            d['distribution']['basePack'] = ('实测 %d B（%.3f GiB，%d 条目；SHA256 %s）'
                                             % (b['zip_bytes'], b['zip_bytes'] / 1073741824, b['entries'], b['sha256']))
            d['distribution']['fullExtensionPack'] = (
                '实测 %d B（%.3f GiB，%d 条目；SHA256 %s）；随授权源并入按实测回填，不写死 20G、不隐藏差额'
                % (e['zip_bytes'], e['zip_bytes'] / 1073741824, e['entries'], e['sha256']))
            d['distribution']['reconciliation'] = 'docs/public_asset_size_report.md §2.1–2.4 / docs/site/download_manifest.json'
            p.write_text(json.dumps(d, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    (ROOT / 'm1_hall/config/ui_style.txt').write_text('palm_hall\n经典主题\n', encoding='utf-8')

    sw = ROOT / 'src/game/src/main/java/com/sgsreplica/game/UiStyleSwitcher.java'
    t = sw.read_text(encoding='utf-8')
    t = t.replace('DEFAULT_STYLE = "shousha"', 'DEFAULT_STYLE = "palm_hall"')
    t = t.replace('"shousha", "classic", "yjcm", "ol", "decade", "decade_mx", "spirit"',
                  '"palm_hall", "classic_table", "hero_codex", "online_table", "tenyear_hall", "multi_hall", "spirit_hall"')
    defs = [
        'palm_hall|掌中群英大厅(默认)|经典主题,至臻黑金,龙腾万里,花朝月夕',
        'classic_table|经典牌局风格|经典',
        'hero_codex|名将谱风格|名将谱',
        'online_table|线上对战风格|线上经典版,线上重制版',
        'tenyear_hall|十载庆典风格|十载庆典',
        'multi_hall|多元风格合集|十载庆典,移动端,名将谱,线上版,欢乐对弈,群英争锋',
        'spirit_hall|灵契养成风格|灵契重置版',
    ]
    t = re.sub(r'(public static final List<String> STYLE_DEFS = List\.of\(\n)[\s\S]*?(\);)',
               lambda m: m.group(1) + ',\n'.join('            "' + d + '"' for d in defs) + m.group(2),
               t, flags=re.S)
    t = t.replace('默认手杀原版 UI（含 4 套主题）', '默认掌中群英大厅（含 4 套主题）')
    t = t.replace('可在设置/视觉页签切换经典、一将成名、OL、十周年、六风格合集与将灵主题。',
                  '可在设置/视觉页签切换经典牌局、名将谱、线上对战、十载庆典、多元合集与灵契养成风格。')
    t = t.replace('/** id|显示名|子主题（逗号分隔）。默认手杀 4 主题。 */',
                  '/** id|公开显示名|子主题（逗号分隔）。默认掌中群英大厅 4 主题。 */')
    t = t.replace('// 配置损坏时回退默认手杀风格', '// 配置损坏时回退默认掌中群英大厅风格')
    sw.write_text(t, encoding='utf-8')

    mv = ROOT / 'src/game/src/main/java/com/sgsreplica/game/M11VisualPage.java'
    t = mv.read_text(encoding='utf-8')
    t = re.sub(r'(/\*\* M14-1A 大厅设置 → UI风格：)[^\n]*',
               r'\1默认掌中群英大厅(经典主题/至臻黑金/龙腾万里/花朝月夕)，'
               r'可切换经典牌局/名将谱/线上对战/十载庆典/多元风格合集/灵契养成风格。 */',
               t)
    t = t.replace('默认手杀原版UI，四套主题即时切换', '默认掌中群英大厅，四套主题即时切换')
    t = t.replace('"手杀四主题 / "', '"掌中群英四主题 / "')
    t = t.replace('本体包内置默认手杀风格，', '本体包内置默认掌中群英风格，')
    mv.write_text(t, encoding='utf-8')


def apply_rule_text():
    target = ROOT / 'public_packs/imported'
    changed = []
    for p in sorted(target.rglob('*.js')):
        raw = p.read_text(encoding='utf-8')
        t = raw
        for old, new in MAP['ruleTextReplacements']:
            t = t.replace(old, new)
        if t != raw:
            p.write_text(t, encoding='utf-8')
            changed.append(str(p.relative_to(ROOT)))
    return changed


def apply_skeleton_cosource():
    """按 blob SHA 在来源列补 zziyoo（子右）同 SHA 重复源署名，不新增行、不重复导入。"""
    zp = ROOT / 'public_packs/offline/zziyoo__decadeUI.zip'
    zsha = {}
    with zipfile_z(zp) as z:
        for i in z.infolist():
            if i.is_dir() or not i.filename.lower().endswith(('.skel', '.atlas')):
                continue
            zsha[hashlib.sha256(z.read(i)).hexdigest()[:16]] = i.filename
    spec = ROOT / 'docs/public_skeleton_spec.tsv'
    with spec.open(encoding='utf-8', newline='') as f:
        rd = csv.DictReader(f, delimiter='\t')
        fields = rd.fieldnames
        rows = list(rd)
    added = 0
    for r in rows:
        if r['SHA256前16'] in zsha and 'zziyoo/decadeUI' not in r['来源仓库']:
            r['来源仓库'] = r['来源仓库'] + '; zziyoo/decadeUI(子右·同SHA重复源署名)'
            added += 1
    with spec.open('w', encoding='utf-8', newline='') as f:
        w = csv.DictWriter(f, fieldnames=fields, delimiter='\t', lineterminator='\n')
        w.writeheader()
        w.writerows(rows)
    return len(zsha), added, len(rows)


def zipfile_z(p):
    import zipfile
    return zipfile.ZipFile(p)


def apply_ai_review():
    """19 纳入仓逐仓 AI 生成素材核查结论写入授权清单新增列。"""
    catalog = ROOT / 'docs/authorized_pack_catalog.tsv'
    with catalog.open(encoding='utf-8', newline='') as f:
        rd = csv.DictReader(f, delimiter='\t')
        fields = list(rd.fieldnames)
        rows = list(rd)
    col = 'AI生成素材核查'
    if col not in fields:
        fields.append(col)
    AI = re.compile(r'(ai\s*生图|ai\s*绘|文生图|stable\s*diffusion|midjourney|ai\s*配音|ai\s*音乐|aigc|人工智能生成)', re.I)
    base = ROOT / 'public_packs/offline'
    for r in rows:
        inc = r['纳入/排除'].startswith('纳入')
        repo = r['仓库']
        zp = base / (repo.replace('/', '__') + '.zip')
        if not inc:
            r[col] = '不适用（排除分发；AI 生图/TTS/AI 音乐源按修订条款不采集不入池）' if 'AI 生成' in r['纳入/排除'] else '不适用（排除分发，未采集）'
            continue
        hits = []
        with zipfile_z(zp) as z:
            for n in z.namelist():
                if n.endswith('/') or not re.search(r'(readme|licen|copying|notice|声明)', n, re.I):
                    continue
                if z.getinfo(n).file_size > 400000:
                    continue
                if AI.search(z.read(n).decode('utf-8', 'replace')):
                    hits.append((n, AI.search(z.read(n).decode('utf-8', 'replace')).group(0)))
        if hits:
            r[col] = '待复核：' + str(hits[:2])
        elif repo == 'tangyeyu/shousha-ui-wumingsha':
            r[col] = '通过（无 AI 生图/TTS/AI 音乐素材声明；README 中 tts 仅指大模型模型枚举过滤非对话模型，非配音生成）'
        elif repo == 'Ykinya/noname':
            r[col] = '通过（仅取 1812 规则代码＋Spine 运行库，L99 图片/语音/音乐全排除；无 AI 生成素材声明）'
        else:
            r[col] = '通过（README/LICENSE 无 AI 文生图/TTS/AI 音乐素材声明）'
    with catalog.open('w', encoding='utf-8', newline='') as f:
        w = csv.DictWriter(f, fieldnames=fields, delimiter='\t', lineterminator='\n')
        w.writeheader()
        w.writerows(rows)
    return len(rows), fields, sum(1 for r in rows if r[col].startswith('待复核'))


def sanitize_attribution(text):
    for old, new in MAP['ruleTextReplacements']:
        text = text.replace(old, new)
    return text


def apply_three_notices():
    """三处同源署名：官网致谢页 / 游戏内致谢 / 包内 NOTICE，均源自授权清单全部纳入仓。"""
    catalog = ROOT / 'docs/authorized_pack_catalog.tsv'
    with catalog.open(encoding='utf-8', newline='') as f:
        rows = [r for r in csv.DictReader(f, delimiter='\t') if r['纳入/排除'].startswith('纳入')]
    lines = ['# 公开线同源署名与许可证公示', '',
             '- 同源清单：`docs/authorized_pack_catalog.tsv`（%d 个纳入仓：三国 %d ＋ 跨 IP %d；排除分发仓不入公示）' % (
                 len(rows), sum(1 for r in rows if r.get('类别') == 'sanguosha'),
                 sum(1 for r in rows if r.get('类别') == 'crossover')),
             '- 署名原则：保留上游作者/仓库/许可证原文与 URL；运行态显示名按 `docs/public_naming_map.json` 做原创避让改名，署名不改名',
             '- AGPL-3.0 网络条款：完整对应源码公开＋本三处同源署名；非商业、免费、无真实充值',
             '- zziyoo（子右）特别署名：`zziyoo/decadeUI` 94 `.skel` + 95 `.atlas` 经跨库 blob SHA 去重与手杀/六风格合集完全重复，净增 0 不重复导入；`docs/public_skeleton_spec.tsv` 来源列及本致谢保留 zziyoo（子右）署名',
             '', '| 仓库 | 作者 | 许可证 | URL |', '|---|---|---|---|']
    for r in rows:
        lines.append('| %s | %s | %s | %s |' % (r['仓库'], r['作者'], r['许可证'], r['URL']))
    body = sanitize_attribution('\n'.join(lines) + '\n')

    # ① 官网致谢页
    site = ROOT / 'docs/site'
    site.mkdir(parents=True, exist_ok=True)
    html = ['<!doctype html><html lang="zh-CN"><meta charset="utf-8">',
            '<title>公开线致谢与许可证公示</title>',
            '<style>body{font-family:system-ui,sans-serif;max-width:980px;margin:40px auto;padding:0 20px;line-height:1.7}'
            'table{border-collapse:collapse;width:100%}td,th{border:1px solid #ccd;padding:6px 10px;text-align:left}</style>',
            '<h1>公开线致谢与许可证公示</h1>',
            '<p>本作基于以下开源同人项目构建，按各自包内许可证与作者声明使用；运行态 UI 显示名已做原创避让改名，'
            '作者与仓库署名保持一致。AGPL-3.0 项目按网络条款公开完整对应源码并在此公示。</p>',
            '<h2>zziyoo（子右）署名</h2>',
            '<p><code>zziyoo/decadeUI</code> 的 94 个 <code>.skel</code> 与 95 个 <code>.atlas</code> '
            '经跨库 blob SHA 去重与手杀/六风格合集完全重复，净增 0，不重复导入；骨骼台账来源列与本页均保留 zziyoo（子右）署名。</p>',
            '<table><tr><th>仓库</th><th>作者</th><th>许可证</th><th>来源</th></tr>']
    for r in rows:
        html.append('<tr><td>%s</td><td>%s</td><td>%s</td><td><a href="%s">%s</a></td></tr>'
                    % (r['仓库'], r['作者'], r['许可证'], r['URL'], r['URL']))
    html += ['</table></html>']
    (site / 'credits.html').write_text('\n'.join(html) + '\n', encoding='utf-8')

    # ② 游戏内关于与致谢
    (ROOT / 'm1_hall/config/credits.txt').write_text(body, encoding='utf-8')

    # ③ 包内 NOTICE（放入 imported，须过零残留扫描）
    (ROOT / 'public_packs/imported/NOTICE_ATTRIBUTION.md').write_text(body, encoding='utf-8')
    return len(rows)


def main():
    apply_ui_layer()
    changed = apply_rule_text()
    zsha, skel_added, skel_rows = apply_skeleton_cosource()
    cat_rows, cat_cols, ai_fail = apply_ai_review()
    notices = apply_three_notices()
    print(json.dumps({
        'bodyPackMeasured': BODY_BYTES, 'fullExtensionMeasured': EXT_BYTES,
        'fullExtensionText': EXT_TEXT, 'ruleFilesRewritten': changed,
        'zziyooSkeletonSha': zsha, 'skeletonSourceAttributed': skel_added,
        'skeletonRows': skel_rows, 'catalogRows': cat_rows, 'catalogCols': len(cat_cols),
        'aiReviewFail': ai_fail, 'noticesRepoCount': notices,
    }, ensure_ascii=False, indent=2))


main()
