#!/usr/bin/env python3
"""第五批重打包后：逐条目复核 body_pack.zip / full_extension_pack.zip 四重零残留。"""
import hashlib, json, os, re, sys, zipfile, zlib
from pathlib import Path

ROOT = Path('/workspace')
BAD = re.compile(r'(sanguosha|yijiangchengming|zhujiemian|newStyle|fqyz|mingzhaoyun|SF_|三国杀|一将成名|冥赵云)', re.I)
BAD_TEXT = re.compile(r'(sanguosha\.com|yjcm-feihuo|三国杀|一将成名|冥赵云|zhujiemian_mingzhaoyun|Powered by LayaAir)', re.I)
TEXT_EXT = {'.js', '.html', '.css', '.md', '.json', '.tsv', '.txt', '.atlas', '.skel'}


def official_set():
    s = set()
    for root, _, files in os.walk(ROOT / 'assets_m2/res'):
        for f in files:
            try:
                b = (Path(root) / f).read_bytes()
            except OSError:
                continue
            if len(b) < 40:
                continue
            s.add(hashlib.sha256(b).hexdigest())
            s.add('%08x' % (zlib.crc32(b) & 0xffffffff))
    return s


def scan(zp, off):
    res = {'file': str(zp), 'zip_bytes': zp.stat().st_size, 'entries': 0,
           'path_hits': 0, 'sha_crc_hits': 0, 'text_hits': 0, 'examples': []}
    with zipfile.ZipFile(zp) as z:
        for i in z.infolist():
            if i.is_dir():
                continue
            res['entries'] += 1
            n = i.filename
            m = BAD.search(n)
            if m:
                res['path_hits'] += 1
                if len(res['examples']) < 20:
                    res['examples'].append({'kind': 'path', 'entry': n, 'hit': m.group(0)})
            b = z.read(i)
            h = hashlib.sha256(b).hexdigest()
            c = '%08x' % (zlib.crc32(b) & 0xffffffff)
            if h in off or c in off:
                res['sha_crc_hits'] += 1
                if len(res['examples']) < 20:
                    res['examples'].append({'kind': 'sha_crc', 'entry': n, 'hit': h[:16]})
                continue
            if os.path.splitext(n)[1].lower() in TEXT_EXT:
                m2 = BAD_TEXT.search(b.decode('utf-8', 'replace'))
                if m2:
                    res['text_hits'] += 1
                    if len(res['examples']) < 20:
                        res['examples'].append({'kind': 'text', 'entry': n, 'hit': m2.group(0)})
    return res


def main():
    off = official_set()
    out = {'official_index': len(off), 'packs': []}
    total = 0
    for name in ('body_pack.zip', 'full_extension_pack.zip'):
        r = scan(ROOT / 'public_packs/dist' / name, off)
        out['packs'].append(r)
        total += r['path_hits'] + r['sha_crc_hits'] + r['text_hits']
        print(json.dumps(r, ensure_ascii=False))
    out['hits'] = total
    out['ok'] = total == 0
    (ROOT / 'docs/public_dist_pack_scan.json').write_text(json.dumps(out, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print('DIST_SCAN_OK' if total == 0 else 'DIST_SCAN_FAIL', total)


main()
