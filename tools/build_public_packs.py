#!/usr/bin/env python3
"""M15 启动前重打包：本体包 + 完整扩展包（按 M14-2 避让改名、Ykinya L99 精确排除、实测体积与 SHA256）。"""
import collections, csv, hashlib, json, os, sys, zipfile, zlib
from pathlib import Path

ROOT = Path('/workspace')
sys.path.insert(0, str(ROOT / 'tools'))
from public_naming_util import public_path, public_content, is_clean_path, is_clean_text, BAD_PATH, BAD_TEXT, MAP

BASE = ROOT / 'public_packs/offline'
DIST = ROOT / 'public_packs/dist'
DIST.mkdir(parents=True, exist_ok=True)
STATIC_EXT = {'.jpg', '.jpeg', '.png', '.webp', '.gif'}
FONT_EXT = {'.ttf', '.otf', '.woff', '.woff2'}
MEDIA_EXT = STATIC_EXT | FONT_EXT | {'.mp3', '.wav', '.ogg', '.m4a', '.skel', '.atlas', '.sk'}
UI_REPOS = {'tangyeyu/shousha-ui-wumingsha', 'zziyoo/decadeUI', 'Viridian8520/decadeUI--mx',
            'Tipx-L/decade-ui', 'ankhspirit/10thjl'}
DYNAMIC_PATH = __import__('re').compile(r'(dynamic|动皮|assets/animation|特效|effect)', __import__('re').I)
UI_PATH = __import__('re').compile(r'(assets/lobby|assets/mvp|assets/choose|assets/dynamic|assets/animation|ui/|image/styles/|image/card-skins/|src/shousha|docs/)', __import__('re').I)
DEFAULT_STYLE_PATH = __import__('re').compile(r'(image/card-skins/shousha/|assets/lobby/)', __import__('re').I)


def sha256_file(p):
    h = hashlib.sha256()
    with open(p, 'rb') as f:
        for c in iter(lambda: f.read(1 << 20), b''):
            h.update(c)
    return h.hexdigest()


def official_index():
    s = set()
    for root, _, files in os.walk(ROOT / 'assets_m2/res'):
        for f in files:
            try:
                b = (Path(root) / f).read_bytes()
                if len(b) >= 40:
                    s.add(hashlib.sha256(b).hexdigest())
                    s.add('%08x' % (zlib.crc32(b) & 0xffffffff))
            except OSError:
                pass
    return s


def main():
    catalog = list(csv.DictReader((ROOT / 'docs/authorized_pack_catalog.tsv').open(encoding='utf-8'), delimiter='\t'))
    inc = {r['仓库'] for r in catalog if r['纳入/排除'].startswith('纳入')}
    sha = {}
    zcache = {}
    cache_path = ROOT / 'docs/public_blob_hash_cache.json'
    try:
        cache = json.loads(cache_path.read_text(encoding='utf-8'))
    except Exception:
        cache = {}
    try:
        pool_path = ROOT / 'public_packs/offline_unique_pool.zip'
        offline_zips = [f for f in sorted(os.listdir(BASE)) if f.endswith('.zip')]
        if not offline_zips and pool_path.is_file():
            # 去重池模式：单 zip 内以 owner__repo/<inner> 存放唯一权威 blob
            pool = zipfile.ZipFile(pool_path)
            for i in pool.infolist():
                if i.is_dir():
                    continue
                slug, inner = i.filename.split('/', 1)
                repo = slug.replace('__', '/', 1)
                if repo not in inc:
                    continue
                key = i.filename + '|' + str(i.file_size)
                h = cache.get(key)
                if not h:
                    hh = hashlib.sha256()
                    with pool.open(i) as f:
                        for c in iter(lambda: f.read(1 << 20), b''):
                            hh.update(c)
                    h = hh.hexdigest()
                    cache[key] = h
                sha.setdefault(h, []).append((repo, i.filename, i.file_size, os.path.splitext(i.filename)[1].lower()))
            pool_repos = set()
            for i in pool.infolist():
                if not i.is_dir():
                    pool_repos.add(i.filename.split('/', 1)[0].replace('__', '/', 1))
            for r in pool_repos:
                if r in inc:
                    zcache[r] = pool
            cache_path.write_text(json.dumps(cache, separators=(',', ':')), encoding='utf-8')
            print('hash POOL', len(sha), 'blobs', cache_path.stat().st_size, flush=True)
        for fn in offline_zips:
            repo = fn[:-4].replace('__', '/', 1)
            if repo not in inc or repo in zcache:
                continue
            print('hash', repo, flush=True)
            z = zipfile.ZipFile(BASE / fn)
            zcache[repo] = z
            for i in z.infolist():
                if i.is_dir():
                    continue
                key = fn + '|' + i.filename + '|' + str(i.file_size)
                h = cache.get(key)
                if not h:
                    hh = hashlib.sha256()
                    with z.open(i) as f:
                        for c in iter(lambda: f.read(1 << 20), b''):
                            hh.update(c)
                    h = hh.hexdigest()
                    cache[key] = h
                sha.setdefault(h, []).append((repo, i.filename, i.file_size, os.path.splitext(i.filename)[1].lower()))
            cache_path.write_text(json.dumps(cache, separators=(',', ':')), encoding='utf-8')

        CODE_ONLY = {'.py', '.js', '.ts', '.tsx', '.json', '.md', '.txt', '.cpp', '.cc', '.c',
                     '.h', '.hpp', '.lua', '.cs', '.java', '.kt', '.sh', '.bat', '.cmd', '.yml',
                     '.yaml', '.toml', '.xml', '.ini', '.cfg', '.html', '.css', '.qml', '.pro',
                     '.pri', '.ui', '.qrc', '.cmake', '.gradle', '.gitignore', '.gitattributes', ''}
        CODE_ONLY_REPOS = {
            'xincheng213618/sanguosha-dotnet': 'sanguosha-dotnet README L88 / THIRD_PARTY_NOTICES（仅代码层）',
            'Mogara/QSanguosha': 'Mogara/QSanguosha README Material CC BY-NC-ND 4.0（仅 GPL-3.0 代码层）',
            '02berry/sanguosha-assistant-legacy': '02berry README 第三方素材归权利人（仅 MIT 代码层）',
        }

        def source_excluded(repo, name, ext):
            if repo == 'Ykinya/noname' and (ext in MEDIA_EXT or '/assets/' in name):
                return 'Ykinya/noname README L99'
            if repo in CODE_ONLY_REPOS and ext not in CODE_ONLY:
                return CODE_ONLY_REPOS[repo]
            return None

        all_excluded = {h for h, ls in sha.items() if all(source_excluded(r, n, e) for r, n, s, e in ls)}
        first_auth = {}
        for h, ls in sha.items():
            for r, n, s, e in ls:
                if source_excluded(r, n, e) is None:
                    first_auth[h] = (r, n, s, e)
                    break
        off = official_index()
        planned = {}
        stats = collections.Counter()
        for h, ls in sha.items():
            if h in all_excluded:
                stats['excluded_all_sources'] += 1
                continue
            repo, orig, size, ext = first_auth[h]
            parts = orig.split('/')
            inner = '/'.join(parts[1:]) if len(parts) > 1 else orig
            rel = public_path(repo.replace('/', '__') + '/' + inner)
            if not is_clean_path(rel):
                stats['excluded_unmappable_path'] += 1
                continue
            raw = zcache[repo].read(orig)
            data = public_content(raw, rel)
            if not is_clean_text(data, rel):
                stats['excluded_text_residue'] += 1
                continue
            if h in off or ('%08x' % (zlib.crc32(data) & 0xffffffff)) in off:
                stats['excluded_official_hash'] += 1
                continue
            if rel != repo.replace('/', '__') + '/' + inner:
                stats['renamed'] += 1
            default_style = repo == 'tangyeyu/shousha-ui-wumingsha' and DEFAULT_STYLE_PATH.search(inner)
            extra_style = DYNAMIC_PATH.search(inner) or (repo in UI_REPOS and UI_PATH.search(inner) and not default_style)
            base_audio = ext in {'.mp3', '.ogg', '.wav'} and repo in {'libnoname/noname', 'lieren2023/noname-for-dummies'}
            layer = 'body' if ((ext in STATIC_EXT | FONT_EXT and not extra_style) or default_style or base_audio) else 'ext'
            planned[rel] = (layer, h, ext)
            stats[layer + '_files'] += 1
            stats[layer + '_bytes'] += len(data)

        for p in ['src/game/build/libs/game-0.1.0.jar', 'src/core/build/libs/core-0.1.0.jar']:
            data = (ROOT / p).read_bytes()
            planned['program/' + os.path.basename(p)] = ('body', data, '.jar')
            stats['body_files'] += 1
            stats['body_bytes'] += len(data)
            stats['program_jar_bytes'] += len(data)

        print('write packs', flush=True)
        out = {}
        handles = {}
        cats = {'body': collections.Counter(), 'ext': collections.Counter()}
        catbytes = {'body': collections.Counter(), 'ext': collections.Counter()}
        try:
            for layer, name in [('body', 'body_pack.zip'), ('ext', 'full_extension_pack.zip')]:
                handles[layer] = zipfile.ZipFile(DIST / name, 'w')
            for rel in sorted(planned):
                layer, ref, ext = planned[rel]
                if isinstance(ref, str):
                    sr, sn, _, _ = first_auth[ref]
                    data = public_content(zcache[sr].read(sn), rel)
                else:
                    data = ref
                ct = zipfile.ZIP_STORED if ext in MEDIA_EXT else zipfile.ZIP_DEFLATED
                handles[layer].writestr(zipfile.ZipInfo(rel), data, compress_type=ct, compresslevel=1)
                c = ('静态图' if ext in STATIC_EXT else '字体' if ext in FONT_EXT else
                     '音频' if ext in {'.mp3', '.ogg', '.wav', '.m4a', '.aac', '.flac'} else
                     '骨骼' if ext in {'.skel', '.atlas', '.sk'} else
                     '程序JAR' if ext == '.jar' else '代码/规格/其他')
                cats[layer][c] += 1
                catbytes[layer][c] += len(data)
        finally:
            for z in handles.values():
                z.close()

        for layer, name in [('body', 'body_pack.zip'), ('ext', 'full_extension_pack.zip')]:
            zp = DIST / name
            out[layer] = {'file': str(zp), 'zip_bytes': zp.stat().st_size,
                          'sha256': sha256_file(zp), 'entries': sum(cats[layer].values()),
                          'content_bytes': stats[layer + '_bytes'],
                          'by_category': {c: {'files': cats[layer][c], 'bytes': catbytes[layer][c]} for c in cats[layer]}}
    finally:
        for z in zcache.values():
            z.close()

    manifest = {
        'schema': 'M15-public-download-manifest',
        'date': '2026-12-31',
        'policy': '按 M14-1 导入后跨库 blob SHA256 去重实测回填；随授权源并入按实测回填，不写死 20G、不隐藏差额',
        'sourceCatalog': 'docs/authorized_pack_catalog.tsv (%d 纳入仓 / %d 排除仓)' % (
            sum(1 for r in catalog if r['纳入/排除'].startswith('纳入')),
            sum(1 for r in catalog if r['纳入/排除'].startswith('排除'))),
        'reconciliation': {'note': ('去重池 %s B；' % format(POOL.stat().st_size, ',') if not os.listdir(BASE) and POOL.is_file()
                                    else '%d 纳入仓 zip 离线库 %s B；' % (
                                        sum(1 for f in os.listdir(BASE) if f.endswith('.zip') and f[:-4].replace('__', '/', 1) in inc),
                                        format(sum(os.path.getsize(BASE / f) for f in os.listdir(BASE) if f.endswith('.zip')), ',')))
                                   + '跨库 blob SHA256 去重 %d blob / %s B；八批后按「仅当全部来源仓都在排除名单才排除」重建' % (
                                       len(sha), format(sum(ls[0][2] for ls in sha.values()), ','))},
        'excludedAllSources': {'blobs': len(all_excluded),
                               'bytes': sum(sha[h][0][2] for h in all_excluded),
                               'basis': '仅当全部来源仓/来源条目都在排除名单才排除（Ykinya README L99、dotnet README L88 第三方媒体）'},
        'sharedAuthorizedKept': {'blobs': len(sha) - len(all_excluded) - stats.get('excluded_unmappable_path', 0)
                                 - stats.get('excluded_text_residue', 0) - stats.get('excluded_official_hash', 0),
                                 'bytes': stats['body_bytes'] + stats['ext_bytes'] - stats['program_jar_bytes']},
        'stats': dict(stats),
        'packs': out,
        'totalZipBytes': out['body']['zip_bytes'] + out['ext']['zip_bytes'],
        'system': {'coreJars': 2, 'java': 'Java + libGDX 1.14.2 (Apache-2.0)',
                   'mobile': 'Android/iOS 横屏 16:9~21:9, 120Hz', 'defaultUiStyle': 'palm_hall/经典主题'},
    }
    (ROOT / 'docs/site/download_manifest.json').write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print(json.dumps(manifest, ensure_ascii=False, indent=2))

main()
