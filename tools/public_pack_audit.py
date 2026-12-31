#!/usr/bin/env python3
"""M15 启动前扩展包体积查平：按类型/仓库精确归属，区分「仅 Ykinya 排除」与「跨仓共享授权 blob」。"""
import collections, hashlib, json, os, re, zipfile
from pathlib import Path

ROOT = Path('/workspace')
BASE = ROOT / 'public_packs/offline'
MAP = json.loads((ROOT / 'docs/public_naming_map.json').read_text(encoding='utf-8'))
BAD_PATH = re.compile(r'(sanguosha|yijiangchengming|zhujiemian|newStyle|fqyz|mingzhaoyun|SF_|三国杀|一将成名|冥赵云)', re.I)
BAD_TEXT = re.compile(r'(sanguosha\.com|yjcm-feihuo|三国杀|一将成名|冥赵云|zhujiemian_mingzhaoyun|Powered by LayaAir)', re.I)
MEDIA_EXT = {'.png', '.jpg', '.jpeg', '.gif', '.webp', '.mp3', '.wav', '.ogg', '.m4a', '.skel', '.atlas', '.sk'}
TEXT_EXT = {'.js', '.ts', '.tsx', '.json', '.md', '.txt', '.css', '.html', '.yaml', '.yml'}
STATIC_EXT = {'.jpg', '.jpeg', '.png', '.webp', '.gif'}
FONT_EXT = {'.ttf', '.otf', '.woff', '.woff2'}
AUDIO_EXT = {'.mp3', '.ogg', '.wav', '.m4a', '.aac', '.flac'}
SKEL_EXT = {'.skel', '.atlas', '.sk'}
CODE_EXT = {'.js', '.ts', '.tsx', '.json', '.md', '.txt', '.css', '.html', '.yaml', '.yml'}
UI_REPOS = {'tangyeyu/shousha-ui-wumingsha', 'zziyoo/decadeUI', 'Viridian8520/decadeUI--mx', 'Tipx-L/decade-ui', 'ankhspirit/10thjl'}
DYNAMIC_PATH = re.compile(r'(dynamic|动皮|assets/animation|特效|effect)', re.I)
UI_PATH = re.compile(r'(assets/lobby|assets/mvp|assets/choose|assets/dynamic|assets/animation|ui/|image/styles/|image/card-skins/|src/shousha|docs/)', re.I)


def sanitize(text):
    for old, new in MAP['ruleTextReplacements']:
        text = text.replace(old, new)
    return text


def audit():
    catalog = [r for r in __import__('csv').DictReader((ROOT / 'docs/authorized_pack_catalog.tsv').open(encoding='utf-8'), delimiter='\t')
               if r['纳入/排除'].startswith('纳入')]
    inc = {r['仓库'] for r in catalog}
    sha = {}
    raw_cnt = collections.Counter()
    raw_bytes = collections.Counter()
    zip_bytes = 0
    for fn in sorted(os.listdir(BASE)):
        if not fn.endswith('.zip'):
            continue
        repo = fn[:-4].replace('__', '/', 1)
        zp = BASE / fn
        zip_bytes += zp.stat().st_size
        if repo not in inc:
            continue
        with zipfile.ZipFile(zp) as z:
            for i in z.infolist():
                if i.is_dir():
                    continue
                name = i.filename
                e = os.path.splitext(name)[1].lower() or '(none)'
                raw_cnt[e] += 1
                raw_bytes[e] += i.file_size
                h = hashlib.sha256(z.read(i)).hexdigest()
                sha.setdefault(h, []).append((repo, name, i.file_size, e))
    # 归属规则：仅当全部来源条目都在排除名单才排除
    def source_excluded(repo, name, ext):
        if repo == 'Ykinya/noname' and (ext in MEDIA_EXT or '/assets/' in name):
            return True
        if repo == 'xincheng213618/sanguosha-dotnet' and ext in MEDIA_EXT:
            return True
        return False

    yk_ex_sha = {h for h, ls in sha.items() if any(source_excluded(r, n, e) for r, n, s, e in ls)}
    yk_only = {h for h, ls in sha.items() if all(source_excluded(r, n, e) for r, n, s, e in ls)}
    yk_shared = yk_ex_sha - yk_only
    first_auth = {}
    for h, ls in sha.items():
        for r, n, s, e in ls:
            if not source_excluded(r, n, e):
                first_auth[h] = (r, n, s, e)
                break
    bad_path_sha = {h for h, ls in sha.items() if any(BAD_PATH.search(n) for r, n, s, e in ls)}
    bad_text_sha = set()
    zcache = {}
    try:
        for h, ls in sha.items():
            if h in bad_path_sha or h in yk_only:
                continue
            for r, n, s, e in ls:
                if e in TEXT_EXT and s < 2000000:
                    z = zcache.get(r)
                    if z is None:
                        z = zipfile.ZipFile(BASE / (r.replace('/', '__') + '.zip'))
                        zcache[r] = z
                    if BAD_TEXT.search(z.read(n).decode('utf-8', 'replace')):
                        bad_text_sha.add(h)
                        break
    finally:
        for z in zcache.values():
            z.close()
    # 先按路径排 + Ykinya-only 媒体排；文本通过命名映射改写，不丢文件
    excluded = yk_only | bad_path_sha
    kept = {h: first_auth[h] for h, ls in sha.items() if h not in excluded}
    prog = sum(os.path.getsize(ROOT / p) for p in
               ['src/game/build/libs/game-0.1.0.jar', 'src/core/build/libs/core-0.1.0.jar'])
    total_kept = sum(v[2] for v in kept.values())
    body_kept = sum(v[2] for v in kept.values() if v[3] in STATIC_EXT | FONT_EXT)
    body = body_kept + prog
    ext = total_kept - body

    def cat(e):
        if e in STATIC_EXT: return '静态图'
        if e in FONT_EXT: return '字体'
        if e in AUDIO_EXT: return '音频'
        if e in SKEL_EXT: return '骨骼'
        if e in CODE_EXT: return '代码/规格'
        return '其他'

    by_cat = collections.defaultdict(lambda: {'files': 0, 'bytes': 0, 'repos': collections.Counter()})
    for h, (repo, n, s, e) in kept.items():
        c = cat(e)
        by_cat[c]['files'] += 1
        by_cat[c]['bytes'] += s
        by_cat[c]['repos'][repo] += 1
    # 标签视角（与上方分类有交集，不相加）
    dynamic = [v for v in kept.values() if DYNAMIC_PATH.search(v[1])]
    ui_pack = [v for v in kept.values() if v[0] in UI_REPOS and UI_PATH.search(v[1])]
    skin_728 = [v for v in kept.values() if v[0] == 'tangyeyu/shousha-ui-wumingsha'
                and 'image/card-skins/shousha/' in v[1]]
    out = {
        'zip_bytes': zip_bytes, 'raw_files': sum(raw_cnt.values()),
        'raw_bytes': sum(raw_bytes.values()), 'all_unique_blobs': len(sha),
        'all_unique_bytes': sum(ls[0][2] for ls in sha.values()),
        'ykinya_excluded_all_sha': len(yk_ex_sha),
        'ykinya_excluded_all_bytes': sum(sha[h][0][2] for h in yk_ex_sha),
        'ykinya_shared_with_authorized': len(yk_shared),
        'ykinya_shared_bytes': sum(sha[h][0][2] for h in yk_shared),
        'ykinya_only_excluded': len(yk_only),
        'ykinya_only_bytes': sum(sha[h][0][2] for h in yk_only),
        'bad_path_excluded': len(bad_path_sha),
        'bad_path_bytes': sum(sha[h][0][2] for h in bad_path_sha),
        'bad_text_rewritable': len(bad_text_sha),
        'kept_blobs': len(kept), 'kept_bytes': total_kept,
        'program_jar_bytes': prog,
        'body_pack_bytes': body, 'full_extension_bytes': ext,
        'by_category': {c: {'files': v['files'], 'bytes': v['bytes'],
                            'repos': dict(v['repos'].most_common())} for c, v in by_cat.items()},
        'tag_dynamic_skin': {'files': len(dynamic), 'bytes': sum(v[2] for v in dynamic)},
        'tag_ui_style_pack': {'files': len(ui_pack), 'bytes': sum(v[2] for v in ui_pack)},
        'tag_shousha_728_skins': {'files': len(skin_728), 'bytes': sum(v[2] for v in skin_728)},
        'raw_audio': {'files': sum(raw_cnt[e] for e in AUDIO_EXT), 'bytes': sum(raw_bytes[e] for e in AUDIO_EXT),
                      'by_ext': {e: [raw_cnt[e], raw_bytes[e]] for e in AUDIO_EXT if raw_cnt[e]}},
        'raw_skeleton': {'skel': raw_cnt['.skel'], 'atlas': raw_cnt['.atlas'], 'sk': raw_cnt['.sk']},
        'kept_skeleton': {'skel': sum(1 for v in kept.values() if v[3] == '.skel'),
                          'atlas': sum(1 for v in kept.values() if v[3] == '.atlas'),
                          'sk': sum(1 for v in kept.values() if v[3] == '.sk')},
    }
    (ROOT / 'docs/public_pack_type_audit.json').write_text(json.dumps(out, ensure_ascii=False, indent=2), encoding='utf-8')
    print(json.dumps({k: v for k, v in out.items() if k not in ('by_category',)}, ensure_ascii=False, indent=2))
    print('BY CATEGORY:')
    for c, v in out['by_category'].items():
        print(' ', c, v['files'], v['bytes'], round(v['bytes'] / 1048576, 1), 'MiB', 'repos', len(v['repos']))


audit()
