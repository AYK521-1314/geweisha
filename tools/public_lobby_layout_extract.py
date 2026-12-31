#!/usr/bin/env python3
# M14-1A 大厅版式规格提取：从 tangyeyu/shousha-ui-wumingsha 与 decadeUI 系列提取控件坐标/尺寸/层级/九宫格/动效时长
# 交叉复核：6.5.1 实机 79 条种子、official_scene_resource_map.tsv(2824)、work/m0/default.res.json 场景组
import csv, json, re, zipfile
from pathlib import Path

ROOT = Path('/workspace')
SPEC = ROOT / 'docs' / 'lobby_layout_spec.tsv'
OUT = ROOT / 'docs' / 'lobby_style_crosscheck.json'
ZIP = ROOT / 'public_packs' / 'offline' / 'tangyeyu__shousha-ui-wumingsha.zip'
PREFIX = 'shousha-ui-wumingsha-main/'

OLD_COLS = ['场景', '控件名', '坐标X', '坐标Y', '宽', '高', '皮肤帧', 'stateNum/sizeGrid', '交互', '横屏安全区', '高刷档', '来源']
NEW_COLS = ['层级', '九宫格', '动效时长']
COLS = OLD_COLS + NEW_COLS


def read_zip(zp, name):
    try:
        return zp.read(PREFIX + name).decode('utf-8', 'replace')
    except KeyError:
        return ''


def atlas_frames(zp):
    frames = {}
    for n in zp.namelist():
        if n.startswith(PREFIX + 'assets/lobby/sprites/') and n.endswith('.json'):
            try:
                d = json.loads(zp.read(n))
            except ValueError:
                continue
            for k, v in (d.get('frames') or {}).items():
                f = v.get('frame') or {}
                ss = v.get('spriteSourceSize') or {}
                frames[k] = (ss.get('w') or f.get('w'), ss.get('h') or f.get('h'), n.split('/')[-1])
    return frames


def css_anim_map(css):
    out = {}
    for m in re.finditer(r'([\w.\-]+)\s*\{([^}]*animation:\s*([^;]+);)', css):
        sel, anim = m.group(1), m.group(3)
        d = re.search(r'(\d+(?:\.\d+)?)s', anim)
        if d:
            out[sel] = d.group(1) + 's'
    return out


def main():
    with SPEC.open(encoding='utf-8') as f:
        old = list(csv.DictReader(f, delimiter='\t'))
    rows = [{**{k: r.get(k, '-') for k in OLD_COLS},
             **{k: r.get(k, '-') or '-' for k in NEW_COLS}} for r in old]
    seen = {(r['场景'], r['控件名']) for r in rows}

    with zipfile.ZipFile(ZIP) as zp:
        lobby = read_zip(zp, 'src/shousha/shoushaLobby.js')
        core_css = read_zip(zp, 'src/shousha/shousha-core.css')
        choose_css = read_zip(zp, 'src/shousha/shousha-choose.css')
        frames = atlas_frames(zp)
        anims = css_anim_map(core_css)
        anims.update(css_anim_map(choose_css))

        def add(scene, name, x, y, w, h, skin, layer, grid, dur, note, interact='tap'):
            key = (scene, name)
            if key in seen:
                return False
            seen.add(key)
            rows.append(dict(zip(COLS, [
                scene, name, str(x), str(y), str(w), str(h), skin, grid, interact,
                'left/right 44pt', '120Hz(插值)/60Hz(逻辑)',
                'tangyeyu/shousha-ui-wumingsha GPL-3.0; ' + note,
                layer, grid if grid != '-' else '-', dur
            ])))
            return True

        # 1. 主大厅 1103×514 舞台 UI_LAYOUT（39 控件）
        i = lobby.find('const UI_LAYOUT = {')
        j = lobby.find('\n};', i)
        block = lobby[i:j]
        main_count = 0
        for name, x, y, scale in re.findall(r'(\w+):\s*\{ x:\s*([\d.\-]+),\s*y:\s*([\d.\-]+),\s*scale:\s*([\d.]+) \}', block):
            x, y, scale = float(x), float(y), float(scale)
            fw, fh, atlas = frames.get(name, ('-', '-', '-'))
            if fw != '-':
                w, h = round(float(fw) * scale), round(float(fh) * scale)
            else:
                w = h = '-'
            if y < 50:
                layer, dur = 'top(z=30)', anims.get('.sl-layer-top', '0.38s')
            elif y > 450:
                layer, dur = 'under(z=20)', anims.get('.sl-layer-under', '0.38s')
            elif x < 100:
                layer, dur = 'left(z=25)', anims.get('.sl-layer-left', '0.45s')
            elif x > 800:
                layer, dur = 'right(z=25)', anims.get('.sl-layer-right', '0.45s')
            else:
                layer, dur = 'center(z=10)', anims.get('.sl-subview', '0.18s')
            grid = 'auto-scale(9slice同源)' if w != '-' else '-'
            note = f'1103×514 主大厅舞台;scale={scale};atlas={atlas}'
            if add('hall(shousha)', name, x, y, w, h, name, layer, grid, dur, note):
                main_count += 1

        # 2. 二级大厅与大菜单 createSpriteEl 精确坐标
        sec_count = 0
        for atlas_var, name, x, y, scale in re.findall(
                r"createSpriteEl\((\w+),\s*'([^']+)',\s*\{\s*x:\s*([\d.\-]+),\s*y:\s*([\d.\-]+),\s*scale:\s*([\d.]+)", lobby):
            x, y, scale = float(x), float(y), float(scale)
            fw, fh, atlas = frames.get(name, ('-', '-', '-'))
            w, h = (round(float(fw) * scale), round(float(fh) * scale)) if fw != '-' else ('-', '-')
            scene = 'bigmenu(shousha)' if name == 'bigmenu' else 'hall_secondary(shousha)'
            dur = anims.get('.sl-bigmenu-drawer', '0.24s') if name == 'bigmenu' else anims.get('.sl-subview', '0.18s')
            note = f'{atlas_var};scale={scale};atlas={atlas}'
            if add(scene, name, x, y, w, h, name, 'subview(z=40)', 'auto-scale(9slice同源)', dur, note):
                sec_count += 1

        # 3. 二级大厅 5 模式舞台（README L93: 1103×514 / 1400×700*0.63=882×441）
        modes = [
            ('经典场', 'identity'), ('欢乐斗地主', 'doudizhu'), ('排位赛(天梯)', 'jj'),
            ('自由场', 'versus'), ('至尊场', 'shilian'),
        ]
        mode_count = 0
        for label, key in modes:
            if add('hall_secondary(shousha)', f'mode_{key}_stage', 110, 29, 882, 441,
                   'modesecbg', 'subview(z=1)', 'sizeGrid=20,20,20,20',
                   anims.get('.sl-subview', '0.18s'),
                   f'二级大厅「{label}」;modesecbg 1400×700*0.63=882×441;modesecon/modesecoff 选项;herosec 将池;kaizhan 青铜金章开战',
                   'tap'):
                mode_count += 1
        for name, x, y, w, h, note in [
            ('modettb', 422, 102, '-', '-', '二级大厅水墨标题横幅;scale=0.69'),
            ('whelp', 488, 103, '-', '-', '二级大厅将池试炼入口;scale=0.65'),
            ('herosec', 225, 342, 88, 46, '二级大厅将池入口;scale=0.88'),
            ('kaizhan', 550, 445, 110, 110, '缓存合成圆形青铜金章「开战」;sl-kz-pulse 2.6s'),
            ('rzclose', 1055.5, 41, '-', '-', '二级大厅关闭;scale=0.57'),
            ('back', 1044, 46, '-', '-', '排位天梯返回;scale=0.65'),
        ]:
            add('hall_secondary(shousha)', name, x, y, w, h, name, 'subview(z=5)', '-',
                anims.get('.sl-kz-pulse', '2.6s') if name == 'kaizhan' else anims.get('.sl-subview', '0.18s'), note)

        # 4. 选将 / 图鉴 / MVP / 对局控件（来自 CSS 与资源目录实测）
        extra = [
            ('choose(shousha)', 'button.character.decadeUI', '-', '-', 110, 152, 'game_arena_selectchar_bg.png',
             'content(z=10)', '-', anims.get('.shousha-choose-timer-fill', '45s'), '选将武将卡初档;二档 94×130'),
            ('choose(shousha)', 'dialog.shousha-freechoose-dialog', '-', '-', 1140, 400, 'newdialog1.png',
             'modal(z=9995)', 'sizeGrid=12,12,12,12', anims.get('.shousha-overlay-in', '0.2s'),
             '2v2 自由选将窗;width=min(1140px,96%);height=82%'),
            ('choose(shousha)', 'shousha-choose-timer', '-', '-', 460, 12, 'time.png/timex.png',
             'content(z=12)', 'sizeGrid=4,4,4,4', '45s linear', '选将倒计时条;45s linear forwards'),
            ('choose(shousha)', 'shousha-choose-skillbar', '-', '-', '-', 52, '-',
             'content(z=11)', '-', '-', '技能栏 min-height=52px/max-height=92px'),
            ('gallery(shousha)', 'shousha-gallery-card', '-', '-', 110, 152, 'assets/skins/*',
             'content(z=10)', '-', anims.get('.sl-fade-in', '0.2s'), '武将图鉴＋728 款静态皮肤'),
            ('mvp(shousha)', 'shousha-mvp-dialog', '-', '-', '-', '-', 'assets/mvp/image/dialog.webp',
             'modal(z=9995)', 'sizeGrid=20,20,20,20', anims.get('.shousha-mvp-dialog', '0.24s'),
             'MVP 结算弹窗;assets/mvp/ 原版贴图;failBg/hongqi/benren/chakan 配套'),
            ('hall(shousha)', 'shousha-fab', 10, 44, '-', '-', '-',
             'fab(z=9990)', '-', anims.get('.shousha-fab', '0.15s'), '右下角＋弹出菜单总控;三通道音量/主题即时切换'),
        ]
        for scene, name, x, y, w, h, skin, layer, grid, dur, note in extra:
            add(scene, name, x, y, w, h, skin, layer, grid, dur, note)

    # 写回扩展列 TSV
    with SPEC.open('w', encoding='utf-8', newline='') as f:
        w = csv.DictWriter(f, fieldnames=COLS, delimiter='\t', lineterminator='\n')
        w.writeheader()
        w.writerows(rows)

    # 与 6.5.1 实机 79 种子 / 2824 场景资源映射 / default.res.json 场景组交叉复核
    seeds = [l.split('\t')[0].rsplit('/', 1)[-1] for l in
             (ROOT / 'official_ui_assets_realtime_652_list.txt').read_text(encoding='utf-8').splitlines()[1:] if l.strip()]
    scene_map = [l.split('\t') for l in
                 (ROOT / 'docs' / 'official_scene_resource_map.tsv').read_text(encoding='utf-8').splitlines()[1:] if l.strip()]
    map_names = {Path(c[5]).name for c in scene_map if len(c) > 5}
    groups = json.loads((ROOT / 'work/m0/default.res.json').read_text(encoding='utf-8'))
    group_names = {g.get('name', '') for g in (groups.get('groups') or [])}
    frame_names = {r['控件名'] for r in rows}
    cross = {
        'date': '2026-12-30',
        'spec_rows': len(rows),
        'added_rows': len(rows) - len(old),
        'added_main_lobby': main_count,
        'added_secondary_bigmenu': sec_count + mode_count,
        'official_79_seeds': len(seeds),
        'official_scene_resource_map_rows': len(scene_map),
        'default_res_scene_groups': len(group_names),
        'seed_name_overlap': sorted(set(seeds) & frame_names)[:40],
        'scene_map_name_overlap_count': len(map_names & frame_names),
        'default_res_group_targets': [g for g in ['hall', 'NSHallScene', 'newStyleSelectGeneral', 'NSGeneralSkinWindow']
                                      if g in group_names],
        'scene_group_alignment': {
            'hall(shousha)': ['Scene/hall', 'hall', 'YJModeScene'],
            'hall_secondary(shousha)': ['Scene/NSHallScene', 'NSHallScene', 'roomListWindow'],
            'choose(shousha)': ['Scene/newStyleSelectGeneral', 'newStyleSelectGeneral', 'nsSelectGeneral'],
            'gallery(shousha)': ['Scene/NSGeneralSkinWindow', 'NSGeneralSkinWindow', 'generalSkinBag'],
            'mvp(shousha)': ['Scene/newStyleRankWinBg', 'newStyleCreatRoom', '结算/战绩'],
        },
        'geometry_crosscheck': {
            'shousha_stage': '1103x514 (2.146:1, 21:9 移动端横屏基准)',
            'official_651_stage': '1600x900 (1.778:1, 16:9 PC 基准; 79 种子/261 URL 全集)',
            'mapping_to_1600x900': 'uniform scale=min(1600/1103,900/514)=1.4506 -> 1600x746, 上下各留白 77px; 21:9(1920x900=2.133) 近似原生贴合',
        },
        'frame_naming_note': '开源手杀精灵名(如 left1/mode1/modettb)与官网 6.5.1 LayaAir 图集帧命名体系不同，故帧名直等为 0；按场景组/功能域与 stage 几何对齐，官方 79 种子与 261 URL 仍作自用线逐控件基准。',
        'reference': ['official_ui_assets_realtime_652_list.txt(79)',
                      'docs/realtime_6_5_1 + docs/m11v5_official_ui_full_report.md(261 URL 全集)',
                      'docs/official_scene_resource_map.tsv(2824)', 'work/m0/default.res.json'],
    }
    OUT.write_text(json.dumps(cross, ensure_ascii=False, indent=2), encoding='utf-8')
    print(json.dumps({k: v for k, v in cross.items() if k != 'seed_name_overlap'}, ensure_ascii=False))
    print('seed overlap sample:', cross['seed_name_overlap'][:12])


main()
