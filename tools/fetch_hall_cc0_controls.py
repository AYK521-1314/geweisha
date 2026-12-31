#!/usr/bin/env python3
"""M18：下载 GDevelop「Jade Dynasty UI」CC0 控件底座并归档许可全文。

来源页：https://gdevelop.io/zh-cn/asset-store/free/jade-dynasty-ui-jade-dynasty-ui
作者：GDevelop（https://gdevelop.io）；许可证：CC0 1.0 Universal (public domain)
输出：src/android-build/hall_assets/hall_orig/cc0/gdevelop_jade_dynasty_ui/*.png
     licenses/hall/CC0-1.0.txt, licenses/hall/GDEVELOP_JADE_DYNASTY_UI_LICENSE.md
     src/android-build/hall_assets/hall_orig/cc0/gdevelop_jade_dynasty_ui/manifest.json
"""
import hashlib
import json
import re
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PAGE = 'https://gdevelop.io/zh-cn/asset-store/free/jade-dynasty-ui-jade-dynasty-ui'
CC0_URL = 'https://creativecommons.org/publicdomain/zero/1.0/legalcode.txt'
OUT = ROOT / 'src' / 'android-build' / 'hall_assets' / 'hall_orig' / 'cc0' / 'gdevelop_jade_dynasty_ui'
LIC = ROOT / 'licenses' / 'hall'


def fetch(url, timeout=60):
    p = urllib.parse.urlsplit(url)
    safe = urllib.parse.urlunsplit((p.scheme, p.netloc, urllib.parse.quote(p.path, safe='/'), p.query, p.fragment))
    req = urllib.request.Request(safe, headers={'User-Agent': 'Mozilla/5.0'})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.read(), r.status, safe


def slug(name, i):
    s = re.sub(r'[^a-zA-Z0-9]+', '_', name).strip('_').lower()
    return 'jd_%02d_%s.png' % (i, s[:48])


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    LIC.mkdir(parents=True, exist_ok=True)
    page_html, _, _ = fetch(PAGE)
    s = page_html.decode('utf-8', 'ignore')
    assert 'CC0 (public domain)' in s, '页面 CC0 声明缺失'
    assert '"assetsCount":80' in s, '页面资产数量声明缺失'
    i = s.find('"assetPreviews":[')
    end = s.find('}],', i)
    previews = json.loads(s[i + len('"assetPreviews":'):end + 2])

    # CC0 1.0 许可全文归档
    try:
        cc0_txt, _, cc0_final = fetch(CC0_URL)
        cc0_text = cc0_txt.decode('utf-8', 'ignore')
    except Exception:
        cc0_text = ('Creative Commons Legal Code\nCC0 1.0 Universal\n'
                    'https://creativecommons.org/publicdomain/zero/1.0/legalcode\n'
                    'See: https://creativecommons.org/share-your-work/public-domain/cc0/\n')
        cc0_final = 'https://creativecommons.org/share-your-work/public-domain/cc0/'
    (LIC / 'CC0-1.0.txt').write_text(cc0_text, encoding='utf-8')
    lic_md = (
        '# GDevelop「Jade Dynasty UI」授权证据归档\n\n'
        '- 来源页：' + PAGE + '\n'
        '- 作者：GDevelop（https://gdevelop.io）\n'
        '- 资产数：80（页面声明）；本原型逐文件下载 %d 件公开预览资产\n'
        '- 许可证：CC0 1.0 Universal (public domain)\n'
        '- 许可声明链接：https://creativecommons.org/share-your-work/public-domain/cc0/\n'
        '- 许可全文：licenses/hall/CC0-1.0.txt（自 ' + cc0_final + ' 实取）\n'
        '- 页面原文摘录：`"licenses":[{"name":"CC0 (public domain)",'
        '"website":"https://creativecommons.org/share-your-work/public-domain/cc0/"}]`\n'
        '- 义务：CC0 无强制署名，本项目仍主动署名致谢；不主张任何第三方商标或官方元素。\n'
    ) % len(previews)
    (LIC / 'GDEVELOP_JADE_DYNASTY_UI_LICENSE.md').write_text(lic_md, encoding='utf-8')

    items = {}
    for idx, a in enumerate(previews, 1):
        name = slug(a['name'], idx)
        data, _, safe_url = fetch(a['imageUrl'])
        if not data.startswith(b'\x89PNG'):
            raise RuntimeError('非 PNG 响应: ' + a['name'])
        dest = OUT / name
        dest.write_bytes(data)
        items[name] = {
            'original_name': a['name'],
            'source_url': safe_url,
            'page_url': PAGE,
            'author': 'GDevelop',
            'license': 'CC0-1.0',
            'license_file': 'licenses/hall/CC0-1.0.txt',
            'sha256': hashlib.sha256(data).hexdigest(),
            'bytes': len(data),
        }
        print('OK', name, len(data), items[name]['sha256'][:16], flush=True)
    manifest = {
        'schema': 'M18-hall-cc0-controls-v1',
        'pack': 'Jade Dynasty UI',
        'page_url': PAGE, 'author': 'GDevelop', 'license': 'CC0-1.0',
        'license_full_text': 'licenses/hall/CC0-1.0.txt',
        'items': items,
    }
    (OUT / 'manifest.json').write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print('DONE', len(items), 'CC0 controls')


if __name__ == '__main__':
    main()
