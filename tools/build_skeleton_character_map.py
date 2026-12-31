#!/usr/bin/env python3
"""第六批骨骼口径修正：按四类结构解析角色/皮肤，按「武将＋皮肤」去重计套数，回填骨骼台账。"""
import collections, csv, hashlib, json, os, re, zipfile
from pathlib import Path

ROOT = Path('/workspace')
import pool_view
BASE = ROOT / 'public_packs/offline'
SKEL = {'.skel', '.atlas'}
KNOWN_CIDS = set()
CN_MAP = {}

FULLSKIN = re.compile(r'assets/dynamic/fullskin_(.+)\.skel$', re.I)
SKIN_PRE = re.compile(r'(?:^|/)assets/dynamic/skin_(.+)\.skel$', re.I)
SKIN_CNDIR = re.compile(r'皮肤切换/assets/[^/]+/(skin_[A-Za-z0-9_]+)\.skel$', re.I)
PARTS = re.compile(r'(?:^|/)dynamic/([^/]+)/([^/]+)/([^/]+)\.skel$', re.I)
CROSS = re.compile(r'dynamicSkin/illust/char_([^/]+)/([^/]+)/[^/]+\.skel$', re.I)
SERVANT_DYN = re.compile(r'assets/dynamic/servant/skin_([^/]+)\.skel$', re.I)
SERVANT_IMG = re.compile(r'(?:^|/)image/servant/([^/]+)\.skel$', re.I)
SERVANT_DYN_DIR = re.compile(r'(?:^|/)image/servant/dynamic/([^/]+)/([^/]+)\.skel$', re.I)
PRIORITY = {'dynamicSkin/illust/char_*': 10, 'assets/dynamic/fullskin_*': 9,
            'assets/dynamic/skin_*': 9,
            '皮肤切换/assets/<武将>/skin_*': 9, 'dynamic/<武将>/<皮肤>/多部件': 9,
            'assets/dynamic/servant/skin_*': 8, 'image/servant/*.skel': 7,
            'image/servant/dynamic/*': 7}


def load_cids():
    with (ROOT / 'docs/public_character_coverage.tsv').open(encoding='utf-8') as f:
        for r in csv.DictReader(f, delimiter='\t'):
            KNOWN_CIDS.add(r['character_id'].lower())
    view = pool_view.PoolView()
    for rn, inner, _ in view.entries('lieren2023/noname-for-dummies'):
        if ('/character/' not in inner and not inner.startswith('character/')) or not inner.endswith('.js'):
            continue
        t = view.read('lieren2023/noname-for-dummies', rn).decode('utf-8', 'replace')
        for m in re.finditer(r'^\s*([a-z][a-z0-9_]{1,30})\s*:\s*"([^"\n]{2,10})"', t, re.M):
            cid, name = m.group(1).lower(), m.group(2)
            if re.search(r'[\u4e00-\u9fff]', name) and cid in KNOWN_CIDS:
                CN_MAP.setdefault(name, cid)
                bare = re.sub(r'^(?:界|神|手杀|移动版|OL|SP|新杀|十周年|一将成名|SCL|DC|RE)[A-Za-z_\-]*', '', name)
                if bare and bare != name:
                    CN_MAP.setdefault(bare, cid)
    view.close()
    CN_MAP.update({'大小乔': 'daqiaoxiaoqiao', '孙寒华': 'sunhanhua', '马钧': 'majun', '公孙渊': 'gongsunyuan'})


def split_char_skin(rest):
    """rest 形如 caoying_JinGuoHuaWu；用已知 cid 前缀切分，命中优先级最高。"""
    parts = rest.split('_')
    best = None
    for i in range(1, len(parts)):
        prefix = '_'.join(parts[:i]).lower()
        if prefix in KNOWN_CIDS:
            if best is None or len(prefix) > len(best[0]):
                best = (prefix, '_'.join(parts[i:]))
    if best:
        return best
    if len(parts) >= 2:
        return parts[0].lower(), '_'.join(parts[1:])
    return rest.lower(), 'default'


def classify(inner, stem):
    """返回 (结构类型, 角色/将灵, 皮肤, 是否将灵)。"""
    m = CROSS.search(inner)
    if m:
        return 'dynamicSkin_illust/char_*', m.group(1).lower(), m.group(2), False
    m = SERVANT_DYN.search(inner)
    if m:
        return 'assets/dynamic/servant/skin_*', re.sub(r'_default$', '', m.group(1).lower()), 'default', True
    m = SERVANT_DYN_DIR.search(inner)
    if m:
        skin_dir, stem = m.group(1), os.path.splitext(m.group(2))[0]
        if stem.lower() in {'beijing', 'xingxiang', 'chuchang', 'daiji', 'daiji2'}:
            return 'image/servant/dynamic/*', 'servant_' + skin_dir, stem, True
        return 'image/servant/dynamic/*', stem.lower(), skin_dir, True
    m = SERVANT_IMG.search(inner)
    if m:
        return 'image/servant/*.skel', m.group(1).lower(), 'default', True
    m = FULLSKIN.search(inner)
    if m:
        c, s = split_char_skin(m.group(1))
        return 'assets/dynamic/fullskin_*', c, s, False
    m = SKIN_CNDIR.search(inner)
    if m:
        c, s = split_char_skin(m.group(1))
        return '皮肤切换/assets/<武将>/skin_*', c, s, False
    m = SKIN_PRE.search(inner)
    if m:
        c, s = split_char_skin(m.group(1))
        return 'assets/dynamic/skin_*', c, s, False
    m = PARTS.search(inner)
    if m:
        char_dir, skin_dir, part = m.group(1), m.group(2), m.group(3)
        if char_dir in ('动态背景', 'servant', '特效'):
            return None
        c = CN_MAP.get(char_dir, char_dir.lower())
        return 'dynamic/<武将>/<皮肤>/多部件', c, skin_dir, False
    return None


ANCHORS = ['extension', 'assets', 'dynamicSkin', 'image', 'animation', 'resources', 'src']


def norm_path(name):
    parts = name.split('/')
    for a in ANCHORS:
        for i, p in enumerate(parts):
            if p.lower() == a.lower():
                return '__'.join(parts[i:])
    return '__'.join(parts[1:]) if len(parts) > 1 else name


def main():
    load_cids()
    cat = list(csv.DictReader((ROOT / 'docs/authorized_pack_catalog.tsv').open(encoding='utf-8'), delimiter='\t'))
    inc = {r['仓库']: (r['作者'], r['许可证']) for r in cat if r['纳入/排除'].startswith('纳入')}
    sha = {}
    cache = json.loads((ROOT / 'docs/public_blob_hash_cache.json').read_text(encoding='utf-8'))
    for k, h in cache.items():
        fn, name, size = k.split('|')
        repo = fn[:-4].replace('__', '/', 1)
        if repo not in inc: continue
        ext = os.path.splitext(name)[1].lower()
        if ext not in SKEL: continue
        sha.setdefault(h, []).append((repo, name, int(size), ext, norm_path(name)))
    for r in csv.DictReader((ROOT / 'docs/offline_blob_source_index.tsv').open(encoding='utf-8'), delimiter='\t'):
        if r['repo'] not in inc or r['ext'] not in SKEL or r['sha256'] in sha: continue
        sha[r['sha256']] = [(r['repo'], r['entry'], int(r['bytes']), r['ext'], norm_path('/'.join(r['entry'].split('/')[1:])))]

    rows = []
    sets = collections.OrderedDict()
    by_struct = collections.Counter()
    servant_sets = set()
    for h, ls in sha.items():
        repo, orig, size, ext, norm = ls[0]
        author, lic = inc[repo]
        # 同一 SHA 可能在多仓以不同路径出现：选信息量最高的结构分类，避免 first_auth 路径差异丢归属
        cands = []
        for sr, sn, ss, se, snorm in ls:
            c = classify('/'.join(sn.split('/')[1:]), os.path.splitext(sn)[0])
            if c:
                cands.append((PRIORITY.get(c[0], 0), c))
        cls = max(cands, key=lambda x: x[0])[1] if cands else ('UI/特效', '-', '-', False)
        if ext == '.atlas':
            # atlas 同路径对应 skel，仅用于台账回填，不重复计套数
            ac = []
            for sr, sn, ss, se, snorm in ls:
                c = classify(re.sub(r'\.atlas$', '.skel', '/'.join(sn.split('/')[1:])), '')
                if c:
                    ac.append((PRIORITY.get(c[0], 0), c))
            cls = max(ac, key=lambda x: x[0])[1] if ac else ('UI/特效', '-', '-', False)
            rows.append({'骨骼路径': norm, '结构类型': cls[0] if cls else 'UI/特效', '对应角色': cls[1] if cls else '-',
                         '对应皮肤': cls[2] if cls else '-', '套键': (cls[1] + '/' + cls[2]) if cls else '-',
                         'SHA256前16': h[:16], '字节': size, '许可证': lic, '来源仓库': repo})
            continue
        struct, char, skin, is_servant = cls if cls else ('UI/特效', '-', '-', False)
        set_key = char + '/' + skin if cls else '-'
        if cls and char != '-':
            by_struct[struct] += 1
            sets[set_key] = {'char': char, 'skin': skin, 'struct': struct, 'servant': is_servant}
            if is_servant:
                servant_sets.add(set_key)
        rows.append({'骨骼路径': norm, '结构类型': struct, '对应角色': char, '对应皮肤': skin,
                     '套键': set_key, 'SHA256前16': h[:16], '字节': size, '许可证': lic, '来源仓库': repo})

    fields = ['骨骼路径', '结构类型', '对应角色', '对应皮肤', '套键', 'SHA256前16', '字节', '许可证', '来源仓库']
    with (ROOT / 'docs/public_skeleton_character_map.tsv').open('w', encoding='utf-8', newline='') as f:
        w = csv.DictWriter(f, fieldnames=fields, delimiter='\t', lineterminator='\n')
        w.writeheader()
        w.writerows(rows)

    # 按 SHA256 前16 复用旧台账元数据（atlas regions/pages、状态机动画、时长、挂点、节点数），
    # 并从 47 纳入仓重建全量去重台账（原 523 条 → 772 条）
    sp = ROOT / 'docs/public_skeleton_spec.tsv'
    with sp.open(encoding='utf-8', newline='') as f:
        rd = csv.DictReader(f, delimiter='\t')
        sfields = list(rd.fieldnames)
        old_by_sha = {r['SHA256前16']: r for r in rd}
    srows = []
    filled = 0
    for r in rows:
        old = old_by_sha.get(r['SHA256前16'], {})
        srcs = []
        for h2, ls2 in sha.items():
            if h2[:16] == r['SHA256前16']:
                srcs = sorted(set(x[0] for x in ls2))
                break
        src_str = '; '.join(srcs)
        if 'zziyoo/decadeUI' in srcs and 'zziyoo/decadeUI' not in src_str.split(';')[0]:
            src_str = srcs[0] + '; zziyoo/decadeUI(子右·同SHA重复源署名)'
        entry = {
            '骨骼路径': r['骨骼路径'], '大小B': r['字节'], 'SHA256前16': r['SHA256前16'],
            '骨骼节点数': old.get('骨骼节点数', '-'), '状态机动画': old.get('状态机动画', '-'),
            '时长': old.get('时长', '未核查'), '挂点': old.get('挂点', 'root'),
            '对应武将': r['对应角色'] if r['对应角色'] != '-' else old.get('对应武将', '-'),
            '对应皮肤': r['对应皮肤'] if r['对应皮肤'] != '-' else old.get('对应皮肤', '-'),
            'atlas regions': old.get('atlas regions', '-'), 'atlas pages': old.get('atlas pages', '-'),
            '许可证': r['许可证'], '来源仓库': src_str,
        }
        if entry['对应武将'] != '-':
            filled += 1
        srows.append(entry)
    with sp.open('w', encoding='utf-8', newline='') as f:
        w = csv.DictWriter(f, fieldnames=sfields, delimiter='\t', lineterminator='\n')
        w.writeheader()
        w.writerows(srows)

    # 角色覆盖索引
    cov = collections.defaultdict(lambda: {'dynamic': set(), 'servant': set()})
    for k, v in sets.items():
        cov[v['char']]['servant' if v['servant'] else 'dynamic'].add(k)
    (ROOT / 'docs/public_skeleton_coverage_index.json').write_text(
        json.dumps({k: {d: sorted(s) for d, s in v.items()} for k, v in cov.items()}, ensure_ascii=False, indent=2) + '\n',
        encoding='utf-8')
    summ = {
        'unique_blobs': len(sha), 'unique_skel': sum(1 for r in rows if r['骨骼路径'].endswith('.skel')),
        'unique_atlas': sum(1 for r in rows if r['骨骼路径'].endswith('.atlas')),
        'character_sets': len(sets) - len(servant_sets), 'servant_sets': len(servant_sets),
        'by_structure': dict(by_struct), 'spec_filled_rows': filled,
        'characters_with_dynamic': len([k for k, v in cov.items() if v['dynamic']]),
        'servants': len(servant_sets),
    }
    (ROOT / 'docs/public_skeleton_character_summary.json').write_text(json.dumps(summ, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print(json.dumps(summ, ensure_ascii=False, indent=2))


main()
