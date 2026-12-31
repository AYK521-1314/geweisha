#!/usr/bin/env python3
# M14-1 骨骼台账增量补录：跨库按 blob SHA256 去重，仅纳入授权仓，排除 Ykinya README 第 99 行声明不在 GPL 内的全部素材
import csv, hashlib, json, os, re, sys, zipfile
from pathlib import Path

ROOT = Path('/workspace')
OFFLINE = ROOT / 'public_packs' / 'offline'
SPEC = ROOT / 'docs' / 'public_skeleton_spec.tsv'
COV = ROOT / 'docs' / 'public_animation_coverage.tsv'
OUT = ROOT / 'docs' / 'public_skeleton_ledger_update.json'

# 授权仓（docs/authorized_pack_catalog.tsv 标「纳入」）
AUTHORIZED = {
    'libnoname/noname', 'lieren2023/noname-for-dummies', 'wumouren114/reconstruct-sgs-noname',
    'Tipx-L/decade-ui', 'nonameMaodie/PS-character', '1429825668/qianhuan',
    'yx-lingmeng/Dream-of-Stars', 'shibaiderman096/noname-extension-hufenghuanyu',
    'buwansgs/noname-extension', 'PZ157/noname_daluandou', 'juanowen/cc3-spine-clothes',
    'Helasisy1984/Noname-Liuli-Modified', 'noname-jilue/jilue', 'pryusnut/jiangling',
    'tangyeyu/shousha-ui-wumingsha', 'zziyoo/decadeUI', 'Viridian8520/decadeUI--mx',
    'ankhspirit/10thjl',
}
# AI 生成素材一律不采集、不入池（AYK521-1314/xiaoyuansha-v3 README L41）
AI_GENERATED_EXCLUDED = {'AYK521-1314/xiaoyuansha-v3'}
# Ykinya/noname 只取 1812 武将规则代码与 Spine 运行库；README 第 99 行明确图片/语音/音乐不在 GPL 内，素材一律排除
EXCLUDED_MEDIA_REPOS = {'Ykinya/noname'}

ANIM_NAMES = {'play', 'play2', 'effect', 'Effect', 'Hit', 'win', 'idle', 'appear', 'show', 'loop'}
LIC = {
    'libnoname/noname': 'GPL-3.0', 'lieren2023/noname-for-dummies': 'GPL-3.0',
    'wumouren114/reconstruct-sgs-noname': 'GPL-3.0', 'Tipx-L/decade-ui': 'GPL-3.0',
    'nonameMaodie/PS-character': 'GPL-3.0', '1429825668/qianhuan': 'GPL-3.0',
    'yx-lingmeng/Dream-of-Stars': 'GPL-3.0', 'shibaiderman096/noname-extension-hufenghuanyu': 'GPL-3.0',
    'buwansgs/noname-extension': 'MIT', 'PZ157/noname_daluandou': 'GPL-3.0',
    'juanowen/cc3-spine-clothes': 'CC0-1.0',
    'Helasisy1984/Noname-Liuli-Modified': 'GPL-3.0',
    'noname-jilue/jilue': 'LGPL-2.1', 'pryusnut/jiangling': 'AGPL-3.0',
    'tangyeyu/shousha-ui-wumingsha': 'GPL-3.0', 'zziyoo/decadeUI': 'GPL-3.0',
    'Viridian8520/decadeUI--mx': 'GPL-3.0', 'ankhspirit/10thjl': 'AGPL-3.0',
}


def atlas_stats(b):
    t = b.decode('utf-8', 'replace')
    pages = len(re.findall(r'^\s*size:\s*\d+\s*,\s*\d+\s*$', t, re.M))
    regions = len(re.findall(r'^\s*xy:\s*\d+\s*,\s*\d+\s*$', t, re.M))
    return regions, pages


def skel_anims(b):
    strs = set(s.decode('ascii') for s in re.findall(rb'[A-Za-z_][A-Za-z0-9_]{1,30}', b))
    names = sorted(strs & ANIM_NAMES)
    return ','.join(names) if names else '未核查'


def slug(repo, path):
    parts = path.split('/')
    body = parts[1:] if len(parts) > 1 else parts
    return '__'.join([repo.replace('/', '__')] + body)


def subject(path):
    n = Path(path).stem
    m = re.search(r'(?:fullskin|skin)_([a-z0-9_]+)_([A-Za-z0-9_]+)$', n, re.I)
    if m:
        return m.group(1), m.group(2)
    m = re.search(r'(?:effect|eff)_(.+)$', n, re.I)
    if m:
        return '技能特效/' + m.group(1), '-'
    return '-', '-'


def main():
    with SPEC.open(encoding='utf-8') as f:
        spec_rows = list(csv.DictReader(f, delimiter='\t'))
    spec_fields = list(spec_rows[0].keys())
    known_sha = {r['SHA256前16'] for r in spec_rows}
    known_paths = {r['骨骼路径'] for r in spec_rows}

    with COV.open(encoding='utf-8') as f:
        cov_rows = list(csv.DictReader(f, delimiter='\t'))
    cov_fields = list(cov_rows[0].keys())
    known_cov = {r['骨骼路径'] for r in cov_rows}

    seen = set(known_sha)
    additions, cov_additions, excluded_ykinya = [], [], 0
    for zp in sorted(OFFLINE.glob('*.zip')):
        repo = zp.stem.replace('__', '/', 1)
        if repo in EXCLUDED_MEDIA_REPOS:
            with zipfile.ZipFile(zp) as z:
                excluded_ykinya += sum(1 for i in z.infolist()
                                       if not i.is_dir() and i.filename.lower().endswith(('.skel', '.atlas')))
            continue
        if repo not in AUTHORIZED:
            continue
        with zipfile.ZipFile(zp) as z:
            for i in z.infolist():
                if i.is_dir() or not i.filename.lower().endswith(('.skel', '.atlas')):
                    continue
                b = z.read(i)
                h = hashlib.sha256(b).hexdigest()
                if h[:16] in seen:
                    continue
                seen.add(h[:16])
                ext = i.filename.rsplit('.', 1)[-1].lower()
                is_skel = ext == 'skel'
                regions, pages = atlas_stats(b) if not is_skel else ('-', '-')
                anims = skel_anims(b) if is_skel else '-'
                general, skin = subject(i.filename)
                rel = slug(repo, i.filename)
                row = dict(zip(spec_fields, [
                    rel, str(i.file_size), h[:16], '未核查' if is_skel else '-', anims,
                    '未核查', 'root', general, skin, str(regions), str(pages), LIC[repo], repo
                ]))
                additions.append(row)
                if is_skel and rel not in known_cov:
                    cov_path = rel
                    label = Path(i.filename).name
                    cov_rows_new = dict(zip(cov_fields, [
                        label, f'{general}/{skin}' if general != '-' else '未标注', repo,
                        repo.split('/')[0], LIC[repo], cov_path, anims,
                        '对局/动态皮肤' if 'skin' in i.filename.lower() else '对局/技能特效',
                        '已采集(实装待M14-1)', 'sha=' + h[:16]
                    ]))
                    cov_additions.append(cov_rows_new)
                    known_cov.add(cov_path)

    if additions:
        with SPEC.open('a', encoding='utf-8', newline='') as f:
            w = csv.DictWriter(f, fieldnames=spec_fields, delimiter='\t', lineterminator='\n')
            w.writerows(additions)
    if cov_additions:
        with COV.open('a', encoding='utf-8', newline='') as f:
            w = csv.DictWriter(f, fieldnames=cov_fields, delimiter='\t', lineterminator='\n')
            w.writerows(cov_additions)

    summary = {
        'date': '2026-12-30',
        'authorized_repos': len(AUTHORIZED),
        'excluded_media_repos': sorted(EXCLUDED_MEDIA_REPOS),
        'excluded_ykinya_skel_atlas': excluded_ykinya,
        'spec_rows_before': len(spec_rows), 'spec_rows_added': len(additions),
        'spec_rows_after': len(spec_rows) + len(additions),
        'coverage_rows_before': len(cov_rows),
        'coverage_rows_added': len(cov_additions),
        'coverage_rows_after': len(cov_rows) + len(cov_additions),
        'added': [{'path': r['骨骼路径'], 'sha': r['SHA256前16'], 'repo': r['来源仓库']} for r in additions],
    }
    OUT.write_text(json.dumps(summary, ensure_ascii=False, indent=2), encoding='utf-8')
    print(json.dumps({k: v for k, v in summary.items() if k != 'added'}, ensure_ascii=False))


main()
