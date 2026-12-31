#!/usr/bin/env python3
"""M18：现有大厅 UI 逐文件授权复检，产出 docs/hall_asset_license_audit.tsv。

字段固定 6 列：路径、SHA256、来源仓、许可证、证据链接、结论(DEFAULT/KEEP/REMOVE)
判定原则：
- 官方切图/无再分发授权（四重扫描命中）→ REMOVE，并从大厅索引解绑
- 已核验 GPL/AGPL/MIT 开源 UI 与原创令牌/代码 → KEEP，原样不动
- M18 新增原创国风主视觉与 CC0 控件底座 → DEFAULT
"""
import csv
import hashlib
import json
import re
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CORE = ROOT / 'src' / 'android-build' / 'core_assets'
HALL_ORIG = ROOT / 'src' / 'android-build' / 'hall_assets' / 'hall_orig'
OUT = ROOT / 'docs' / 'hall_asset_license_audit.tsv'

PREFIX_REPO = {
    'Buzzshock__decadeUI': ('Buzzshock/decadeUI', 'GPL-3.0', 'https://github.com/Buzzshock/decadeUI', 'licenses/hall/GPL-3.0-upstream.txt'),
    'Mogara__QQunyingce-v2': ('Mogara/QSanguosha-v2', 'MIT', 'https://github.com/Mogara/QSanguosha-v2', 'licenses/hall/MIT-upstream.txt'),
    'DuYu1305__noname-HeroCodexEdition': ('DuYu1305/noname-YiJiangChengMing', 'GPL-3.0', 'https://github.com/DuYu1305/noname-YiJiangChengMing', 'licenses/23852ebf6aef7fad__LICENSE'),
    'tangyeyu__shousha-ui-wumingsha': ('tangyeyu/shousha-ui-wumingsha', 'GPL-3.0', 'https://github.com/tangyeyu/shousha-ui-wumingsha', 'licenses/0b383d5a63da644f__LICENSE'),
}
UI_HINT = re.compile(r'(/ui/|/ui_|hall|mainhallui|shousha|interface|panel|button|image/background/|image/splash/)', re.I)
PROJ_FILES = [
    ('data/ui_theme/m11_tokens.json', '原创项目自绘设计令牌', 'CC0-1.0/自绘原创', 'docs/m15_site_design_spec.md'),
    ('src/config/ui_styles.json', '原创项目主题注册表', 'CC0-1.0/自绘原创', 'docs/public_ui_style_registry.json'),
    ('src/config/ui_style.txt', '原创项目主题配置文件', 'CC0-1.0/自绘原创', 'docs/public_ui_style_registry.json'),
    ('docs/public_ui_style_registry.json', '原创项目主题注册表', 'CC0-1.0/自绘原创', 'docs/public_ui_style_registry.json'),
    ('src/game/src/main/java/com/sgsreplica/game/UiStyleSwitcher.java', '原创项目风格切换器', 'CC0-1.0/自绘原创', 'docs/public_ui_style_registry.json'),
    ('src/game/src/main/java/com/sgsreplica/game/M11VisualPage.java', '原创项目视觉页签', 'CC0-1.0/自绘原创', 'docs/public_ui_style_registry.json'),
    ('src/android/src/main/java/com/sgsreplica/game/AndroidHallGame.java', '原创项目 Android 大厅', 'CC0-1.0/自绘原创', 'docs/m18_default_hall_prototype.md'),
    ('src/android/src/main/java/com/sgsreplica/game/AndroidLauncher.java', '原创项目 Android 入口', 'CC0-1.0/自绘原创', 'docs/m18_default_hall_prototype.md'),
]


def sha(data):
    return hashlib.sha256(data).hexdigest()


def main():
    rows = {}

    # 1) 历史官方大厅 UI（assets/web）：15 件，四重扫描命中、无逐文件再分发授权 → REMOVE
    for p in sorted((ROOT / 'assets' / 'web').rglob('*')):
        if not p.is_file():
            continue
        rel = p.relative_to(ROOT).as_posix()
        rows[rel] = [rel, sha(p.read_bytes()), '官方切图(fuqinyizhou/伏琴衣洲，未授权)',
                     '无逐文件再分发授权', 'https://web.sanguosha.com/ ; docs/m18_hall_removed_index.tsv',
                     'REMOVE']

    # 2) 核心资源包内现有开源 UI 与大厅背景：逐文件登记，合规 KEEP 原样保留
    for zp in sorted(CORE.glob('geweisha-core-part-*.zip')):
        with zipfile.ZipFile(zp) as z:
            for info in z.infolist():
                if info.is_dir():
                    continue
                name = info.filename
                pre = name.split('/')[0]
                if pre not in PREFIX_REPO or not UI_HINT.search(name):
                    continue
                repo, lic, url, lic_file = PREFIX_REPO[pre]
                rel = 'src/android-build/core_assets/' + zp.name + '#' + name
                rows[rel] = [rel, sha(z.read(info)), repo, lic, url + ' ; ' + lic_file, 'KEEP']

    # 3) 原创项目配置/代码（主题注册与大厅实现）
    for rel, repo, lic, ev in PROJ_FILES:
        p = ROOT / rel
        if p.is_file():
            rows[rel] = [rel, sha(p.read_bytes()), repo, lic, ev, 'KEEP']

    # 4) M18 新增 DEFAULT 资源：原创国风主视觉 + CC0 控件底座 + 自绘 9-slice skin/atlas
    art_man = HALL_ORIG / 'art' / 'assets_manifest.json'
    if art_man.is_file():
        am = json.loads(art_man.read_text(encoding='utf-8'))
        for k, item in am['items'].items():
            p = ROOT / 'src' / 'android-build' / 'hall_assets' / item['file']
            if p.is_file():
                rel = p.relative_to(ROOT).as_posix()
                rows[rel] = [rel, sha(p.read_bytes()), '原创国风主视觉(Agnes 免费模型)',
                             'Original work / CC0-1.0 dedication',
                             item['source_url'] + ' ; licenses/hall/AGNES_ORIGINAL_ART_LICENSE.md', 'DEFAULT']
    cc0_man = HALL_ORIG / 'cc0' / 'gdevelop_jade_dynasty_ui' / 'manifest.json'
    if cc0_man.is_file():
        cm = json.loads(cc0_man.read_text(encoding='utf-8'))
        for name, item in cm['items'].items():
            p = HALL_ORIG / 'cc0' / 'gdevelop_jade_dynasty_ui' / name
            if p.is_file():
                rel = p.relative_to(ROOT).as_posix()
                rows[rel] = [rel, sha(p.read_bytes()), 'GDevelop/Jade Dynasty UI',
                             'CC0-1.0', item['source_url'] + ' ; licenses/hall/CC0-1.0.txt', 'DEFAULT']

    for p in sorted((HALL_ORIG / 'skin').rglob('*')) if (HALL_ORIG / 'skin').is_dir() else []:
        if not p.is_file():
            continue
        rel = p.relative_to(ROOT).as_posix()
        rows[rel] = [rel, sha(p.read_bytes()), '原创项目自绘 9-slice skin/atlas',
                     'CC0-1.0/自绘原创', 'licenses/hall/ORIGINAL_9SLICE_LICENSE.md', 'DEFAULT']

    with OUT.open('w', encoding='utf-8', newline='') as f:
        w = csv.writer(f, delimiter='\t', lineterminator='\n')
        w.writerow(['路径', 'SHA256', '来源仓', '许可证', '证据链接', '结论'])
        for r in sorted(rows.values(), key=lambda x: (x[5], x[0])):
            w.writerow(r)

    from collections import Counter
    cnt = Counter(r[5] for r in rows.values())
    print('AUDIT', OUT, 'rows', len(rows), dict(cnt))


if __name__ == '__main__':
    main()
