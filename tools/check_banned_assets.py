#!/usr/bin/env python3
"""M24 CI 合规门禁：公开仓库/分发包中 B 类官方原生素材 0 命中。

双重校验：
  1) 路径黑名单：docs/shousha_audit/audit_table.tsv 中全部 B 类路径（4,979 条）
  2) 字节指纹黑名单：产区完整真实大厅对应文件的 SHA256（防止改名绕过）
重绘替换后的 A' 类新图（AI 重绘）不在路径清单内、字节指纹亦不同 → 正常放行。
"""
import csv
import hashlib
import json
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
AUDIT = ROOT / 'docs/shousha_audit/audit_table.tsv'
REDRAW = ROOT / 'docs/shousha_audit/redraw_manifest.json'
PUBLIC = ROOT / 'src/android-build/hall_assets/shousha_lobby'
INTERNAL = ROOT / 'work/产区/shousha_lobby_内测完整版'
BANNED_EXT = {'.webp', '.jpg', '.jpeg', '.png', '.mp3', '.ogg', '.wav',
              '.ttf', '.otf', '.woff', '.woff2', '.spine', '.skel', '.atlas'}


def sha(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def main() -> int:
    # 1) B 类路径清单
    banned_paths = set()
    with AUDIT.open(encoding='utf-8') as f:
        for row in csv.reader(f, delimiter='\t'):
            if len(row) >= 3 and row[2].strip() == 'B':
                banned_paths.add(row[0].strip())

    # 2) 官方原生文件 SHA 指纹（来自产区内测完整版，仅本地/CI 若存在时启用）
    official_hashes = {}
    if INTERNAL.is_dir():
        for p in INTERNAL.rglob('*'):
            if p.is_file() and p.suffix.lower() in BANNED_EXT:
                official_hashes[sha(p.read_bytes())] = str(p.relative_to(INTERNAL))

    # 3) A' 类替换图白名单（占位/AI 重绘，已登记 SHA）
    approved = set()
    if REDRAW.is_file():
        man = json.loads(REDRAW.read_text(encoding='utf-8'))
        approved = {v['sha256'] for v in man.get('items', {}).values()
                    if str(v.get('category', '')).startswith("A'")}

    # 扫描公开目录 + git 索引
    public_files = sorted(p for p in PUBLIC.rglob('*') if p.is_file()) if PUBLIC.is_dir() else []
    tracked = subprocess.run(['git', 'ls-files'], cwd=ROOT, capture_output=True, text=True).stdout.splitlines()
    repo_binaries = [ROOT / t for t in tracked
                     if Path(t).suffix.lower() in BANNED_EXT and (ROOT / t).is_file()]

    path_hits, hash_hits = [], []
    approved_cnt = 0
    for p in sorted(set(public_files + repo_binaries)):
        rel_repo = p.relative_to(ROOT).as_posix()
        rel_shousha = rel_repo.replace('src/android-build/hall_assets/shousha_lobby/', '')
        h = sha(p.read_bytes())
        if h in official_hashes:
            hash_hits.append(f'{rel_repo} == 官方原生 {official_hashes[h]}')
            continue
        if rel_shousha in banned_paths:
            if h in approved:
                approved_cnt += 1
                continue
            path_hits.append(rel_repo)

    # 特殊红线：公开位严禁出现 skins-index.json / assets/skins/ / fonts/ 目录
    extra_hits = []
    for rel in ['assets/skins-index.json', 'fonts']:
        if (PUBLIC / rel).exists():
            extra_hits.append(rel)
    if (PUBLIC / 'assets/skins').exists():
        extra_hits.append('assets/skins/')

    print(f'[M24 门禁] B 类路径清单 {len(banned_paths)} 条 | '
          f'官方原生指纹 {len(official_hashes)} 条 | A\' 白名单 {len(approved)} 条（放行 {approved_cnt} 件）| '
          f'公开位素材 {len([p for p in public_files if p.suffix.lower() in BANNED_EXT])} 件 | '
          f'仓库二进制 {len(repo_binaries)} 件')
    for label, hits in [('B 类路径命中', path_hits), ('官方原生指纹命中', hash_hits), ('红线文件命中', extra_hits)]:
        if hits:
            print(f'FAIL {label}: {len(hits)}')
            for h in hits[:20]:
                print('  ', h)
            return 1
    print('PASS：0 命中（B 类官方原生素材未进公开仓库/大厅资产）')
    return 0


if __name__ == '__main__':
    sys.exit(main())
