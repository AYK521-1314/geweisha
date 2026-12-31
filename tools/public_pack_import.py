#!/usr/bin/env python3
# 公开线一键导入 zip：生成 M6 兼容 manifest 与来源台账，拒收未授权素材
import argparse, hashlib, json, os, re, sys, zipfile
from pathlib import Path

ROOT = Path('/workspace')
DEST = ROOT / 'public_packs' / 'imported'
import sys as _sys
_sys.path.insert(0, str(ROOT / 'tools'))
from public_naming_util import public_path, public_content, is_clean_path, is_clean_text

# M15 修正：按「包自身许可证与作者声明」准入，补齐 LGPL-2.1 / AGPL-3.0 / GPL-3.0-or-later；
# 媒体层不再一刀切要求 CC/MIT，而是按包许可证与作者声明（Ykinya README L99 明确排除媒体）
ALLOW_LICENSE = {'GPL-3.0', 'GPL-3.0-or-later', 'LGPL-2.1', 'AGPL-3.0',
                 'MIT', 'CC0-1.0', 'CC-BY-4.0', 'CC-BY-SA-4.0', 'Apache-2.0'}
CODE_EXT = {'.js', '.ts', '.json', '.md', '.txt', '.css', '.html'}
MEDIA_EXT = {'.png', '.jpg', '.jpeg', '.gif', '.webp', '.mp3', '.wav', '.ogg',
             '.m4a', '.skel', '.atlas', '.ttf', '.otf', '.woff', '.woff2'}
# 明确作者声明媒体不在开源许可内的源：仅取代码层，媒体一律排除
MEDIA_EXCLUDED_SOURCES = {'Ykinya/noname': 'README L99 明确图片/语音/音乐不在 GPL 内'}

def sha256(p):
    h = hashlib.sha256()
    with open(p, 'rb') as f:
        for chunk in iter(lambda: f.read(1 << 20), b''):
            h.update(chunk)
    return h.hexdigest()

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('zip_path')
    ap.add_argument('--id', required=True)
    ap.add_argument('--layer', required=True, choices=['RulePack', 'PortraitPack', 'AnimPack', 'UiThemePack'])
    ap.add_argument('--license', required=True)
    ap.add_argument('--author', required=True)
    ap.add_argument('--source', required=True)
    ap.add_argument('--version', default='0.1.0')
    ap.add_argument('--max-mb', type=int, default=2048)
    a = ap.parse_args()

    if a.license not in ALLOW_LICENSE:
        sys.exit('license not in allowlist: ' + a.license)
    zp = Path(a.zip_path)
    if not zp.is_file() or zp.stat().st_size > a.max_mb * 1024 * 1024:
        sys.exit('zip missing or too large')

    out = DEST / a.id
    if out.exists():
        sys.exit('pack already imported: ' + a.id)
    out.mkdir(parents=True)

    files, banned, renamed = [], [], 0
    media_excluded = a.source in MEDIA_EXCLUDED_SOURCES
    with zipfile.ZipFile(zp) as z:
        for info in z.infolist():
            if info.is_dir():
                continue
            rel = info.filename
            if rel.startswith('/') or '..' in Path(rel).parts:
                banned.append(rel)
                continue
            ext = Path(rel).suffix.lower()
            if a.layer == 'RulePack' and ext not in CODE_EXT:
                banned.append(rel + '(non-code in RulePack)')
                continue
            if media_excluded and ext in MEDIA_EXT:
                banned.append(rel + '(author excluded media: ' + MEDIA_EXCLUDED_SOURCES[a.source] + ')')
                continue
            pub_rel = public_path(rel)
            if not is_clean_path(pub_rel):
                banned.append(rel + '(unmappable official path)')
                continue
            data = public_content(z.read(info), pub_rel)
            if not is_clean_text(data, pub_rel):
                banned.append(rel + '(official text residue)')
                continue
            if pub_rel != rel:
                renamed += 1
            target = out / pub_rel
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(data)
            files.append({'path': pub_rel, 'size': target.stat().st_size, 'sha256': sha256(target)})

    ledger = [{
        'assetId': a.id, 'source': a.source, 'author': a.author,
        'license': a.license, 'licenseUrl': a.source,
        'attribution': a.author + ' / ' + a.license + ' / ' + a.source
    }]
    manifest = {
        'id': a.id, 'layer': a.layer, 'version': a.version,
        'minClientVersion': '0.1.0', 'enabledByDefault': True,
        'dependencies': [], 'files': files, 'assetsLedger': ledger,
        'animFormat': 'spine_skel_atlas' if a.layer == 'AnimPack' else None,
        'spineVersion': None, 'skeletonRoot': None, 'attachPoints': {},
        'cidList': [], 'portraitPath': None, 'themeId': a.id if a.layer == 'UiThemePack' else None,
        'genericFallback': False, 'rulepackConfig': {},
        'publicLine': {'sourceZip': str(zp), 'sourceZipSha256': sha256(zp),
                       'licenseLayer': 'code=' + a.license + '; assets=' + a.license,
                       'banned': banned[:200], 'bannedCount': len(banned),
                       'renamedCount': renamed,
                       'mediaExclusion': MEDIA_EXCLUDED_SOURCES.get(a.source)}
    }
    (out / 'manifest.json').write_text(json.dumps(manifest, ensure_ascii=False, indent=2), encoding='utf-8')

    state_path = DEST / 'state.json'
    state = json.loads(state_path.read_text(encoding='utf-8')) if state_path.exists() else {'enabled': {}, 'priority': []}
    state['enabled'][a.id] = True
    if a.id not in state['priority']:
        state['priority'].append(a.id)
    state_path.write_text(json.dumps(state, ensure_ascii=False, indent=2), encoding='utf-8')
    print(json.dumps({'ok': True, 'id': a.id, 'layer': a.layer, 'license': a.license,
                      'files': len(files), 'banned': len(banned),
                      'zipSha256': manifest['publicLine']['sourceZipSha256']}, ensure_ascii=False))

main()
