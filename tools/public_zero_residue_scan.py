#!/usr/bin/env python3
# 四重官方素材零残留扫描：路径/SHA-CRC/清单来源/产物二进制
import argparse, hashlib, json, os, re, sys, zlib, zipfile
from pathlib import Path

ROOT = Path('/workspace')
BAD = re.compile(r'(sanguosha|yijiangchengming|zhujiemian|newStyle|fqyz|mingzhaoyun|SF_|三国杀|一将成名|冥赵云)', re.I)
BAD_TEXT = re.compile(r'(sanguosha\.com|yjcm-feihuo|三国杀|一将成名|冥赵云|zhujiemian_mingzhaoyun|Powered by LayaAir)', re.I)
ALLOW = {'GPL-3.0', 'MIT', 'CC0-1.0', 'CC-BY-4.0', 'CC-BY-SA-4.0', 'Apache-2.0', 'LGPL-2.1', 'GPL-3.0-or-later'}

# M14-2 新增：UI 风格层与三处同源公示一并纳入四重扫描（路径/文本），防止改名回归
UI_LAYER = [
    'docs/public_ui_style_registry.json',
    'm1_hall/config/ui_styles.json',
    'm1_hall/config/ui_style.txt',
    'src/game/src/main/java/com/sgsreplica/game/UiStyleSwitcher.java',
    'src/game/src/main/java/com/sgsreplica/game/M11VisualPage.java',
    'docs/site/credits.html',
    'm1_hall/config/credits.txt',
    'public_packs/imported/NOTICE_ATTRIBUTION.md',
]

def dig(b):
    return hashlib.sha256(b).hexdigest(), f'{zlib.crc32(b) & 0xffffffff:08x}'

def official_set():
    # 官方已交换资源全集：以 assets_m2/res 下已落盘文件 SHA/CRC 建索引
    s = set()
    base = ROOT / 'assets_m2' / 'res'
    for root, _, files in os.walk(base):
        for f in files:
            p = Path(root) / f
            try:
                b = p.read_bytes()
                if len(b) < 40:
                    continue
                h, c = dig(b)
                s.add(h)
                s.add(c)
            except OSError:
                pass
    return s

def scan_files(base, off):
    hits = []
    for root, _, files in os.walk(base):
        for f in files:
            p = Path(root) / f
            rel = str(p)
            if BAD.search(rel):
                hits.append({'check': 'path', 'file': rel, 'hit': BAD.search(rel).group(0)})
                continue
            try:
                b = p.read_bytes()
            except OSError:
                continue
            h, c = dig(b)
            if h in off or c in off:
                hits.append({'check': 'sha_crc', 'file': rel, 'hit': h[:16]})
            elif p.suffix.lower() in {'.js', '.html', '.css', '.md', '.json', '.tsv'} and BAD_TEXT.search(b.decode('utf-8', 'replace')):
                hits.append({'check': 'binary_text', 'file': rel, 'hit': BAD_TEXT.search(b.decode('utf-8', 'replace')).group(0)})
    return hits

def scan_ui_layer(target):
    hits = []
    for rel in UI_LAYER:
        p = ROOT / rel
        if str(p).startswith(str(target)):
            continue  # 已由 scan_files 覆盖，避免重复计数
        if not p.is_file():
            continue
        m = BAD.search(rel)
        if m:
            hits.append({'check': 'ui_style_path', 'file': rel, 'hit': m.group(0)})
        t = p.read_text(encoding='utf-8', errors='replace')
        m = BAD_TEXT.search(t)
        if m:
            hits.append({'check': 'ui_style_text', 'file': rel, 'hit': m.group(0)})
    return hits


def scan_manifests(base):
    bad = []
    for mp in sorted(Path(base).glob('*/manifest.json')):
        try:
            m = json.loads(mp.read_text(encoding='utf-8'))
        except Exception as e:
            bad.append({'file': str(mp), 'reason': 'invalid json: ' + str(e)})
            continue
        led = m.get('assetsLedger') or []
        if not led:
            bad.append({'file': str(mp), 'reason': 'empty assetsLedger'})
        for e in led:
            if e.get('license') not in ALLOW or not e.get('author') or not e.get('source'):
                bad.append({'file': str(mp), 'reason': 'ledger incomplete: ' + json.dumps(e, ensure_ascii=False)[:120]})
        for f in m.get('files') or []:
            if BAD.search(f.get('path', '')):
                bad.append({'file': str(mp), 'reason': 'banned path in manifest: ' + f['path']})
    return bad

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--target', default=str(ROOT / 'public_packs' / 'imported'))
    ap.add_argument('--report', default=str(ROOT / 'docs' / 'public_zero_residue_report.md'))
    a = ap.parse_args()
    off = official_set()
    files_hit = scan_files(a.target, off)
    ui_hit = scan_ui_layer(Path(a.target))
    ledger_hit = scan_manifests(a.target)
    product_hit = []
    for zp in sorted(Path(a.target).glob('*.zip')):
        with zipfile.ZipFile(zp) as z:
            for n in z.namelist():
                if BAD.search(n):
                    product_hit.append({'zip': str(zp), 'entry': n})
    total = len(files_hit) + len(ui_hit) + len(ledger_hit) + len(product_hit)
    ok = total == 0
    lines = [
        '# M14-2 四重官方素材零残留扫描（含 UI 风格层）', '',
        '- 核查日期：2026-12-30',
        '- 官方索引：`assets_m2/res` 已交换资源 SHA256/CRC32 全集（%d 条）' % len(off),
        '- 扫描目标：`%s` ＋ UI 风格层 %d 文件' % (a.target, len(UI_LAYER)), '',
        '| 重 | 检查项 | 命中 |', '|---|---|---|',
        '| ① | 文件名与路径关键字 | %d |' % (len([h for h in files_hit if h['check'] == 'path']) + len([h for h in ui_hit if h['check'] == 'ui_style_path'])),
        '| ② | SHA256 / CRC32 与官方全集比对 | %d |' % len([h for h in files_hit if h['check'] == 'sha_crc']),
        '| ③ | 清单来源字段与许可证白名单 | %d |' % len(ledger_hit),
        '| ④ | 打包产物二进制/条目 ＋ UI 风格层文本 | %d |' % (len(product_hit) + len([h for h in files_hit if h['check'] == 'binary_text']) + len([h for h in ui_hit if h['check'] == 'ui_style_text'])),
        '', '判定：**%s**' % ('PASS（0 残留）' if ok else 'FAIL（%d 命中）' % total), '',
        '命中明细：', '']
    all_hits = files_hit + ui_hit + ledger_hit + product_hit
    for h in all_hits[:40]:
        lines.append('- `%s` %s → %s' % (h.get('check', 'ledger/product'), h.get('file', h.get('zip', '')), h.get('hit', h.get('reason', h.get('entry', '')))))
    lines += ['',
        '说明：M14-2 原创避让改名（GPL 角色代码 9 处专有文本 ＋ UI 风格层显示名/配置键/子主题）已完成，',
        '三处同源署名（官网致谢页 / 游戏内致谢 / 包内 NOTICE）已同源生成；',
        ('四重扫描 0 命中 PASS，M15 闸门解锁；M15 官网未上线前 M16 保持锁死。' if ok else
         '四重扫描未通过，顺序闸门锁死，不开 M15、更不开 M16。'), ''
    ]
    Path(a.report).write_text('\n'.join(lines), encoding='utf-8')
    print(json.dumps({'ok': ok, 'official_index': len(off), 'hits': total,
                      'ui_layer_files': len(UI_LAYER),
                      'by_check': {'path': len([h for h in files_hit if h['check'] == 'path']) + len([h for h in ui_hit if h['check'] == 'ui_style_path']),
                                   'sha_crc': len([h for h in files_hit if h['check'] == 'sha_crc']),
                                   'ledger': len(ledger_hit),
                                   'product': len(product_hit) + len([h for h in files_hit if h['check'] == 'binary_text']) + len([h for h in ui_hit if h['check'] == 'ui_style_text'])}}))
    sys.exit(0 if ok else 1)

main()
