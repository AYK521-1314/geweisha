#!/usr/bin/env python3
"""逐将六维覆盖台账：2,271+ 规则层去重分母（sanguosha）＋跨 IP 扩展角色（crossover）。"""
import collections, csv, json, os, re, zipfile
from pathlib import Path

ROOT = Path('/workspace')
import pool_view
BASE = ROOT / 'public_packs/offline'
IMG = {'.png', '.jpg', '.jpeg', '.webp', '.gif'}
AUD = {'.mp3', '.ogg', '.wav', '.m4a'}
SKEL = {'.skel', '.atlas'}
PREFIX = re.compile(r'^(std|old|new|sp|diy|yi|tw|ol|mobile|jsrg|key|sp2|refresh|shousha|decade|online)_')
KEY_CLEAN = re.compile(r'[^a-z0-9_-]+')


def _object_entries(text, start):
    """返回 {块起点..}: [(key, 该键完整定义文本)]，用于同时取 img 等字段。"""
    depth, end = 0, None
    for j in range(start, len(text)):
        if text[j] == '{':
            depth += 1
        elif text[j] == '}':
            depth -= 1
            if depth == 0:
                end = j
                break
    if end is None:
        return []
    entries, d, cur = [], 0, None
    off = start + 1
    for ln in text[start + 1:end].splitlines(keepends=True):
        st = ln.strip()
        if d == 0:
            m = re.match(r'([A-Za-z_][A-Za-z0-9_]*)\s*:\s*[\[\{]', st)
            if m:
                cur = (m.group(1), off)
        d += ln.count('{') + ln.count('[') - ln.count('}') - ln.count(']')
        if cur and d == 0:
            entries.append((cur[0], text[cur[1]:off + len(ln)]))
            cur = None
        off += len(ln)
    return entries


def _object_keys(text, start):
    """从 { 起按大括号/方括号深度提取顶层键（支持 key: [...] 与 key: {...} 两种写法）。"""
    depth, end = 0, None
    for j in range(start, len(text)):
        if text[j] == '{':
            depth += 1
        elif text[j] == '}':
            depth -= 1
            if depth == 0:
                end = j
                break
    if end is None:
        return []
    keys, d = [], 0
    for ln in text[start + 1:end].splitlines():
        s = ln.strip()
        if d == 0:
            m = re.match(r'([A-Za-z_][A-Za-z0-9_]*)\s*:\s*[\[\{]', s)
            if m:
                keys.append(m.group(1))
        d += ln.count('{') + ln.count('[') - ln.count('}') - ln.count(']')
    return keys


def char_block_entries(text):
    """规则层角色定义块：兼容 game.import 的 character: {...} 与 const characters = {...}。"""
    out = {}
    for pat in (r'character\s*:\s*\{', r'(?:const|let|var)\s+characters?\s*=\s*\{',
                r'lib\.character\s*=\s*\{'):
        for m in re.finditer(pat, text):
            for k, blk in _object_entries(text, m.end() - 1):
                out.setdefault(k, blk)
    return out


def char_block_keys(text):
    return list(char_block_entries(text).keys())


def aliases(k):
    out = {k.lower()}
    b = PREFIX.sub('', k.lower())
    if len(b) >= 3:
        out.add(b)
    return out


MEDIA_EXT = {'.png', '.jpg', '.jpeg', '.webp', '.gif', '.mp3', '.wav', '.ogg', '.m4a',
             '.skel', '.atlas', '.sk', '.ttf', '.otf', '.woff', '.woff2'}
CODE_ONLY = {'.py', '.js', '.ts', '.tsx', '.json', '.md', '.txt', '.cpp', '.cc', '.c',
             '.h', '.hpp', '.lua', '.cs', '.java', '.kt', '.sh', '.bat', '.cmd', '.yml',
             '.yaml', '.toml', '.xml', '.ini', '.cfg', '.html', '.css', '.qml', '.pro',
             '.pri', '.ui', '.qrc', '.cmake', '.gradle', '.gitignore', '.gitattributes', ''}
CODE_ONLY_REPOS = {'xincheng213618/sanguosha-dotnet', 'Mogara/QSanguosha',
                   '02berry/sanguosha-assistant-legacy'}


def source_excluded(repo, name, ext):
    """与分发打包同口径：作者声明排除的媒体层不计入可分发覆盖。"""
    if repo == 'Ykinya/noname' and (ext in MEDIA_EXT or '/assets/' in name):
        return True
    if repo in CODE_ONLY_REPOS and ext not in CODE_ONLY:
        return True
    return False


def main():
    cat = [r for r in csv.DictReader((ROOT / 'docs/authorized_pack_catalog.tsv').open(encoding='utf-8'), delimiter='\t')
           if r['纳入/排除'].startswith('纳入')]
    meta = {r['仓库']: (r['作者'], r['许可证'], r['类别']) for r in cat}
    view = pool_view.PoolView()
    # 使用全量历史路径索引（含跨仓同 SHA 的不同命名），避免按 SHA 单路径归属低估覆盖
    cache = json.loads((ROOT / 'docs/public_blob_hash_cache.json').read_text(encoding='utf-8'))
    extra_paths = collections.defaultdict(list)
    for k, h in cache.items():
        fn, name, size = k.split('|')
        repo = fn[:-4].replace('__', '/', 1)
        if repo in meta:
            extra_paths[repo].append(name)
    for r in csv.DictReader((ROOT / 'docs/offline_blob_source_index.tsv').open(encoding='utf-8'), delimiter='\t'):
        if r['repo'] in meta and r['entry'] not in extra_paths[r['repo']]:
            extra_paths[r['repo']].append(r['entry'])

    # 1) 规则层分母
    chars = {}
    for rn, inner, _ in view.entries('lieren2023/noname-for-dummies'):
        if ('/character/' in inner or inner.startswith('character/')) and inner.endswith('.js'):
            for cid in char_block_keys(view.read('lieren2023/noname-for-dummies', rn).decode('utf-8', 'replace')):
                chars[cid] = {'category': 'sanguosha', 'rule': ('lieren2023/noname-for-dummies', 'lieren2023', 'GPL-3.0')}

    # 2) 跨 IP 规则层角色（并登记角色定义里的 img 字段作为立绘线索）
    cross_repos = [r for r in meta if meta[r][2] == 'crossover']
    cross_imgs = {}
    for repo in cross_repos:
        author, lic, _ = meta[repo]
        ent = list(view.entries(repo))
        for rn, inner, _ in ent:
            if not inner.endswith(('.js', '.ts')): continue
            t = view.read(repo, rn).decode('utf-8', 'replace')
            if 'character' not in t: continue
            for cid, blk in char_block_entries(t).items():
                key = cid if cid not in chars else repo.split('/')[0].lower() + '_' + cid
                if key in chars: continue
                m = re.search(r'img\s*:\s*["\']([^"\']+)["\']', blk)
                chars[key] = {'category': 'crossover', 'rule': (repo, author, lic),
                              'img': m.group(1) if m else ''}
                if m: cross_imgs.setdefault(repo, set()).add(os.path.basename(m.group(1)).lower())

    # 3) 资产索引（按维度、按角色键）
    dims = ['portrait', 'skin', 'audio', 'skeleton', 'dynamic']
    idx = {d: collections.defaultdict(list) for d in dims}
    skel_spec = {r['骨骼路径']: r for r in csv.DictReader((ROOT / 'docs/public_skeleton_spec.tsv').open(encoding='utf-8'), delimiter='\t')}
    for repo in sorted(view.repos()):
        if repo not in meta: continue
        author, lic, _ = meta[repo]
        src = '%s(%s/%s)' % (repo, author, lic)
        for rn in extra_paths.get(repo, []):
            n = '/'.join(rn.split('/')[1:]) if rn.startswith(repo.replace('/', '__') + '/') else '/'.join(rn.split('/')[1:])
            low = n.lower()
            ext = os.path.splitext(low)[1]
            if ext not in IMG | AUD | SKEL or source_excluded(repo, n, ext):
                continue
            parts = n.split('/')
            base = os.path.splitext(parts[-1])[0]
            parent = parts[-2] if len(parts) > 1 else ''
            keys = set()
            for cand in (base, parent):
                c = KEY_CLEAN.sub('_', cand.lower()).strip('_')
                c = re.sub(r'[_\-]\d{1,2}$', '', c)
                if c and len(c) >= 3:
                    keys.add(c)
                    keys |= aliases(c)
            if not keys:
                continue
            dlist = []
            if ext in SKEL:
                dlist.append('skeleton')
                dyn_path = any(k in low for k in ('dynamic', 'animation', 'effect', 'skin', '动皮'))
                dyn_skin = skel_spec.get(n.split('/', 1)[-1], {}).get('对应皮肤', '-') != '-'
                if dyn_path or dyn_skin:
                    dlist.append('dynamic')
            else:
                if ext in AUD:
                    dlist.append('audio')
                if ext in IMG:
                    if any(k in low for k in ('image/skin/', 'card-skins/', 'fullskin/', '/skin/image/', '/skins/', 'skin/')):
                        dlist.append('skin')
                    elif any(k in low for k in ('image/character/', 'ui/assets/character/', 'image/generals/',
                                                'image/figure/', 'image/portrait/', '/characters/', 'src/character/', 'image/card/')):
                        dlist.append('portrait')
            for d in dlist:
                for k in keys:
                    arr = idx[d][k]
                    if len(arr) < 3 and src not in arr:
                            arr.append(src)

    # 3b) 跨 IP 角色按定义内 img 字段回填立绘命中（文件须实际存在于该仓）
    for cid, info in chars.items():
        if info.get('category') != 'crossover' or not info.get('img'):
            continue
        repo, author, lic = info['rule']
        bn = os.path.basename(info['img']).lower()
        if bn not in cross_imgs.get(repo, set()):
            continue
        src = '%s(%s/%s)' % (repo, author, lic)
        for k in aliases(cid):
            arr = idx['portrait'][k]
            if src not in arr and len(arr) < 3:
                arr.append(src)

    def lookup(dim, cid):
        cands = aliases(cid)
        for k in cands:
            if idx[dim].get(k):
                return idx[dim][k]
        return []

    # 4) 骨骼台账按武将名补映射
    spec_by_char = collections.defaultdict(set)
    for r in skel_spec.values():
        for col in ('对应武将', '对应皮肤'):
            v = r.get(col, '-')
            if v and v != '-':
                for tok in re.split(r'[;,，/]+', v):
                    tok = tok.strip().lower()
                    if tok:
                        spec_by_char[tok].add(r['来源仓库'].split(';')[0] + '(skeleton)')

    # 3c) 第六批骨骼口径：按四类结构解析出的「角色/将灵＋皮肤」覆盖索引
    skel_index = json.loads((ROOT / 'docs/public_skeleton_coverage_index.json').read_text(encoding='utf-8'))
    skel_src = collections.defaultdict(list)
    for r in csv.DictReader((ROOT / 'docs/public_skeleton_character_map.tsv').open(encoding='utf-8'), delimiter='\t'):
        if r['对应角色'] == '-':
            continue
        repo = r['来源仓库']
        author, lic, _ = meta.get(repo, (repo.split('/')[0], r['许可证'], 'sanguosha'))
        tag = '%s(%s/%s)' % (repo, author, lic)
        if tag not in skel_src[r['对应角色']]:
            skel_src[r['对应角色']].append(tag)

    # 将灵骨骼单独台账（不混入三国/跨IP武将分母）
    servant_rows = []
    for sname, v in skel_index.items():
        if not v.get('servant'):
            continue
        srcs = skel_src.get(sname, [])[:2]
        servant_rows.append({'servant_id': sname, '骨骼': 1, '动态皮肤': 1,
                             '皮肤套数': len(v['servant']), '来源': '; '.join(srcs) or '-'})
    with (ROOT / 'docs/public_servant_coverage.tsv').open('w', encoding='utf-8', newline='') as f:
        w = csv.DictWriter(f, fieldnames=['servant_id', '骨骼', '动态皮肤', '皮肤套数', '来源'],
                           delimiter='\t', lineterminator='\n')
        w.writeheader()
        w.writerows(servant_rows)

    fields = ['category', 'character_id', '规则', '立绘', '静态皮肤', '语音', '骨骼', '动态皮肤',
              '六维覆盖数', '规则来源', '立绘来源', '静态皮肤来源', '语音来源', '骨骼来源', '动态皮肤来源']
    out_rows = []
    summary = collections.defaultdict(lambda: collections.Counter())
    for cid, info in chars.items():
        catg = info['category']
        found = {'规则': [info['rule']]}
        for dim, col in [('portrait', '立绘'), ('skin', '静态皮肤'), ('audio', '语音')]:
            found[col] = lookup(dim, cid)
        sk = cid.lower()
        SKEL_ALIAS = {'daqiao': 'daqiaoxiaoqiao', 'xiaoqiao': 'daqiaoxiaoqiao',
                      'luxun': 'luxunlvmeng', 'lvmeng': 'luxunlvmeng',
                      'sunshangxiang': 'shuxiangxiang', 'zhugeliang': 'wolongzhuge'}
        sk_hits = skel_src.get(sk, [])[:2] or skel_src.get(SKEL_ALIAS.get(sk, ''), [])[:2]
        if not sk_hits:
            sk_hits = lookup('skeleton', cid) or (sorted(spec_by_char[sk])[:2] if sk in spec_by_char else [])
        found['骨骼'] = sk_hits
        found['动态皮肤'] = sk_hits
        vals = [1 if found[col] else 0 for col in ['规则', '立绘', '静态皮肤', '语音', '骨骼', '动态皮肤']]
        src = {}
        for col in found:
            items = found[col]
            src[col + '来源'] = '; '.join(
                ('%s(%s/%s)' % x if col == '规则' and len(x) == 3 else x) for x in items[:2]
            ) if items else '-'
        row = dict(zip(fields, [catg, cid] + vals + [sum(vals)] + [src[f + '来源'] for f in ['规则', '立绘', '静态皮肤', '语音', '骨骼', '动态皮肤']]))
        out_rows.append(row)
        summary[catg]['count'] += 1
        for col, v in zip(['规则', '立绘', '静态皮肤', '语音', '骨骼', '动态皮肤'], vals):
            summary[catg][col] += v
        summary[catg]['full6'] += (sum(vals) == 6)

    with (ROOT / 'docs/public_character_coverage.tsv').open('w', encoding='utf-8', newline='') as f:
        w = csv.DictWriter(f, fieldnames=fields, delimiter='\t', lineterminator='\n')
        w.writeheader()
        w.writerows(out_rows)
    summ = {k: dict(v) for k, v in summary.items()}
    summ['total'] = sum(summ[k]['count'] for k in summ)
    (ROOT / 'docs/public_character_coverage_summary.json').write_text(json.dumps(summ, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print(json.dumps(summ, ensure_ascii=False, indent=2))


main()
