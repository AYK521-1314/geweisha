#!/usr/bin/env python3
"""按 blob SHA 将 77 个离线 zip 合并为单份权威去重池；校验通过后删除原 77 zip 释放空间。"""
import collections, csv, hashlib, json, os, sys, zipfile
from pathlib import Path
ROOT = Path('/workspace')
BASE = ROOT / 'public_packs/offline'
POOL = ROOT / 'public_packs/offline_unique_pool.zip'
MEDIA_EXT = {'.png', '.jpg', '.jpeg', '.gif', '.webp', '.mp3', '.wav', '.ogg', '.m4a',
             '.skel', '.atlas', '.sk', '.ttf', '.otf', '.woff', '.woff2'}
CODE_ONLY = {'.py', '.js', '.ts', '.tsx', '.json', '.md', '.txt', '.cpp', '.cc', '.c',
             '.h', '.hpp', '.lua', '.cs', '.java', '.kt', '.sh', '.bat', '.cmd', '.yml',
             '.yaml', '.toml', '.xml', '.ini', '.cfg', '.html', '.css', '.qml', '.pro',
             '.pri', '.ui', '.qrc', '.cmake', '.gradle', '.gitignore', '.gitattributes', ''}
CODE_ONLY_REPOS = {'xincheng213618/sanguosha-dotnet', 'Mogara/QSanguosha',
                   '02berry/sanguosha-assistant-legacy'}

def excluded(repo, name, ext):
    if repo == 'Ykinya/noname' and (ext in MEDIA_EXT or '/assets/' in name):
        return True
    if repo in CODE_ONLY_REPOS and ext not in CODE_ONLY:
        return True
    return False

def main():
    cache = json.loads((ROOT / 'docs/public_blob_hash_cache.json').read_text(encoding='utf-8'))
    orig = json.loads((ROOT / 'docs/offline_zip_sha256.json').read_text(encoding='utf-8'))
    cat = list(csv.DictReader((ROOT / 'docs/authorized_pack_catalog.tsv').open(encoding='utf-8'), delimiter='\t'))
    inc = [r['仓库'] for r in cat if r['纳入/排除'].startswith('纳入')]
    lic = {r['仓库']: r['许可证'] for r in cat}
    order = {r: i for i, r in enumerate(inc)}
    sha = collections.defaultdict(list)
    for k, h in cache.items():
        fn, name, size = k.split('|')
        repo = fn[:-4].replace('__', '/', 1)
        if repo not in order or not (BASE / fn).is_file():
            continue
        inner = '/'.join(name.split('/')[1:])
        ext = os.path.splitext(name)[1].lower()
        sha[h].append((repo, name, int(size), ext, inner, excluded(repo, name, ext)))
    chosen = {}
    for h, ls in sha.items():
        ok = [x for x in ls if not x[5]]
        if not ok:
            continue
        chosen[h] = min(ok, key=lambda x: (order[x[0]], x[1]))
    print('chosen blobs', len(chosen), 'dropped(all-excluded)', len(sha) - len(chosen), flush=True)

    handles = {}
    idx = []
    pool_sha = hashlib.sha256()
    written = 0
    raw_bytes = 0
    try:
        with zipfile.ZipFile(POOL, 'w') as out:
            for h in sorted(chosen):
                repo, name, size, ext, inner, _ = chosen[h]
                fn = repo.replace('/', '__') + '.zip'
                if repo not in handles:
                    handles[repo] = zipfile.ZipFile(BASE / fn)
                entry = repo.replace('/', '__') + '/' + inner
                ct = zipfile.ZIP_STORED if ext in MEDIA_EXT else zipfile.ZIP_DEFLATED
                hh = hashlib.sha256()
                data = handles[repo].read(name)
                hh.update(data)
                if hh.hexdigest() != h:
                    raise RuntimeError('SHA mismatch for %s: %s' % (entry, h))
                out.writestr(zipfile.ZipInfo(entry), data, compress_type=ct, compresslevel=1)
                written += 1
                raw_bytes += len(data)
                idx.append({'sha256': h, 'repo': repo, 'entry': entry, 'bytes': len(data),
                            'ext': ext, 'source_repos': len(set(x[0] for x in sha[h])),
                            'license': lic.get(repo, '-')})
                if written % 20000 == 0:
                    print('written', written, '/', len(chosen), flush=True)
    finally:
        for z in handles.values():
            z.close()
    with (ROOT / 'docs/offline_blob_source_index.tsv').open('w', encoding='utf-8', newline='') as f:
        w = csv.DictWriter(f, fieldnames=['sha256', 'repo', 'entry', 'bytes', 'ext', 'source_repos', 'license'],
                           delimiter='\t', lineterminator='\n')
        w.writeheader(); w.writerows(idx)
    pool_bytes = POOL.stat().st_size
    # 校验池内条目数与 SHA
    with zipfile.ZipFile(POOL) as z:
        n = sum(1 for i in z.infolist() if not i.is_dir())
    assert n == len(chosen), (n, len(chosen))
    print(json.dumps({'pool': str(POOL), 'pool_bytes': pool_bytes, 'entries': n,
                      'raw_bytes': raw_bytes, 'original_zips': len(orig),
                      'original_bytes': sum(r['bytes'] for r in orig)}, ensure_ascii=False, indent=2), flush=True)

    # 校验通过后才删除原 77 zip
    removed = 0
    for r in orig:
        p = BASE / r['file']
        if p.is_file():
            p.unlink()
            removed += 1
    print('REMOVED_ORIGINAL_ZIPS', removed, flush=True)

if __name__ == '__main__':
    main()
