#!/usr/bin/env python3
"""从已净化本体包按白名单抽取手机端「完整核心本体」基础资源，拆分为 <40 MiB 分卷随源码入库。

用途：Android APK 内嵌默认掌中群英大厅全套 UI、基础立绘/卡牌框/字体/音效/常用牌堆，
使手机装完即可完整游玩基础对局（目标 150～300 MB）；其余 16 GiB 由 App 内下载器按需拉取。
来源：public_packs/dist/body_pack.zip（已通过避让改名与四重零残留的授权池）。
"""
import hashlib
import json
import zipfile
from pathlib import Path

ROOT = Path('/workspace')
SRC = ROOT / 'public_packs' / 'dist' / 'body_pack.zip'
OUT = ROOT / 'src' / 'android-build' / 'core_assets'
PART_LIMIT = 40 * 1024 * 1024  # 40 MiB，严格小于 Git/GitHub 单文件限制

# 白名单：默认掌中群英大厅全套 UI + 基础立绘/卡牌框 + 字体 + 常用牌堆
PREFIXES = (
    'DuYu1305__noname-HeroCodexEdition/image/background/',
    'DuYu1305__noname-HeroCodexEdition/image/splash/',
    'DuYu1305__noname-HeroCodexEdition/image/mode/',
    'DuYu1305__noname-HeroCodexEdition/image/card/',
    'DuYu1305__noname-HeroCodexEdition/image/pointer/',
    'DuYu1305__noname-HeroCodexEdition/image/zhanfa/',
    'DuYu1305__noname-HeroCodexEdition/font/',
    'Buzzshock__decadeUI/shoushaUI/character/',
    'Buzzshock__decadeUI/shoushaUI/skill/',
    'Buzzshock__decadeUI/shoushaUI/sayplay/',
    'Mogara__QQunyingce-v2/image/generals/',
    'Mogara__QQunyingce-v2/image/big-card/',
    'Mogara__QQunyingce-v2/image/card/',
    'Mogara__QQunyingce-v2/image/system/',
    'Mogara__QQunyingce-v2/image/mark/',
    'Mogara__QQunyingce-v2/image/kingdom/',
    'Mogara__QQunyingce-v2/image/equips/',
    'Mogara__QQunyingce-v2/image/small-equips/',
    'Mogara__QQunyingce-v2/image/compact/',
    'RIsiSky__noname-yys/card/',
)
AUDIO_EXT = ('.mp3', '.ogg', '.wav')


def selected(name):
    if name.endswith('/'):
        return False
    if name.startswith(PREFIXES):
        return True
    low = name.lower()
    return low.endswith(AUDIO_EXT) and not any(x in low for x in ('/readme', '/docs/'))


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for old in OUT.glob('geweisha-core-part-*.zip'):
        old.unlink()
    zin = zipfile.ZipFile(SRC)
    items = [i for i in zin.infolist() if selected(i.filename)]
    total = sum(i.file_size for i in items)
    print(f'selected={len(items)} files, raw={total} B ({total/1048576:.1f} MiB)')

    parts = []
    cur = None
    cur_path = None
    cur_size = 0
    manifest = []
    for info in sorted(items, key=lambda x: x.filename):
        data = zin.read(info)
        sha = hashlib.sha256(data).hexdigest()
        if cur is None or cur_size + len(data) + 128 > PART_LIMIT:
            if cur is not None:
                cur.close()
                parts.append(cur_path)
            cur_path = OUT / f'geweisha-core-part-{len(parts)+1:02d}.zip'
            cur = zipfile.ZipFile(cur_path, 'w', compression=zipfile.ZIP_STORED)
            cur_size = 0
        cur.writestr(info.filename, data)
        cur_size += len(data) + 128
        manifest.append((info.filename, len(data), sha, cur_path.name))
    if cur is not None:
        cur.close()
        parts.append(cur_path)

    # 88 仓署名随包（三处同源之一）
    credits = (ROOT / 'm1_hall' / 'config' / 'credits.txt').read_bytes()
    with zipfile.ZipFile(parts[-1], 'a', compression=zipfile.ZIP_DEFLATED) as z:
        z.writestr('credits.txt', credits)
    manifest.append(('credits.txt', len(credits), hashlib.sha256(credits).hexdigest(), parts[-1].name))

    with (OUT / 'MANIFEST.tsv').open('w', encoding='utf-8', newline='') as f:
        f.write('path\tbytes\tsha256\tpart\n')
        for row in manifest:
            f.write('\t'.join(map(str, row)) + '\n')
    sums = []
    for p in parts:
        b = p.read_bytes()
        sums.append(f'{hashlib.sha256(b).hexdigest()}  {p.name}  ({len(b)} B)')
    (OUT / 'SHA256SUMS').write_text('\n'.join(sums) + '\n', encoding='utf-8')
    meta = {
        'schema': 'M17-apk-core-assets-v1',
        'source': 'public_packs/dist/body_pack.zip (authorized cleaned pool)',
        'rawBytes': total + len(credits),
        'fileCount': len(manifest),
        'partCount': len(parts),
        'partBytes': [p.stat().st_size for p in parts],
        'partLimitBytes': PART_LIMIT,
        'targetApkRangeMB': [150, 300],
        'prefixes': list(PREFIXES),
        'audioExtensions': list(AUDIO_EXT),
    }
    (OUT / 'core_assets_manifest.json').write_text(json.dumps(meta, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print('parts', len(parts), 'partBytes', meta['partBytes'],
          'sumMiB %.1f' % (sum(meta['partBytes']) / 1048576))


if __name__ == '__main__':
    main()
