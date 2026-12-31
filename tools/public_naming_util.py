#!/usr/bin/env python3
"""M14-2/M15 公开线避让改名工具：长度保持的 ASCII 替换 + 专有中文文案映射。"""
import json, re
from pathlib import Path

ROOT = Path('/workspace')
MAP = json.loads((ROOT / 'docs/public_naming_map.json').read_text(encoding='utf-8'))
BAD_PATH = re.compile(r'(sanguosha|yijiangchengming|zhujiemian|newStyle|fqyz|mingzhaoyun|SF_|三国杀|一将成名|冥赵云)', re.I)
BAD_TEXT = re.compile(r'(sanguosha\.com|yjcm-feihuo|三国杀|一将成名|冥赵云|zhujiemian_mingzhaoyun|Powered by LayaAir)', re.I)

# 等长 ASCII 替换：可在二进制 .skel 中安全字节级替换，不破坏 Spine 内部偏移
PATH_ASCII_EQUAL_LEN = [('SANGUOSHA', 'QUNYINGCE'), ('Sanguosha', 'Qunyingce'),
                        ('SanguoSha', 'QunyingCe'), ('sanguosha', 'qunyingce'),
                        ('YIJIANGCHENGMING', 'HEROCODEXEDITION'),
                        ('YiJiangChengMing', 'HeroCodexEdition'),
                        ('yijiangchengming', 'herocodexedition'),
                        ('ZHUJIEMIAN', 'MAINHALLUI'), ('Zhujiemian', 'Mainhallui'),
                        ('zhujiemian', 'mainhallui'),
                        ('SF_', 'GF_'), ('sf_', 'gf_'), ('newStyle', 'pubStyle')]


def public_path(path):
    out = path
    for old, new in PATH_ASCII_EQUAL_LEN:
        out = out.replace(old, new)
    for old, new in MAP['ruleTextReplacements']:
        out = out.replace(old, new)
    return out


def public_content(data, path=''):
    """文本按公开命名映射改写；二进制 .skel 仅做等长 ASCII 路径替换。"""
    ext = Path(path).suffix.lower()
    if ext == '.skel':
        out = data
        for old, new in PATH_ASCII_EQUAL_LEN:
            out = out.replace(old.encode('ascii'), new.encode('ascii'))
        return out
    if ext in {'.png', '.jpg', '.jpeg', '.webp', '.gif', '.mp3', '.wav', '.ogg',
               '.m4a', '.ttf', '.otf', '.woff', '.woff2', '.zip', '.psd', '.woff2'}:
        return data
    try:
        text = data.decode('utf-8')
    except UnicodeDecodeError:
        out = data
        for old, new in PATH_ASCII_EQUAL_LEN:
            out = out.replace(old.encode('ascii'), new.encode('ascii'))
        return out
    for old, new in PATH_ASCII_EQUAL_LEN:
        text = text.replace(old, new)
    for old, new in MAP['ruleTextReplacements']:
        text = text.replace(old, new)
    return text.encode('utf-8')


def is_clean_path(path):
    return BAD_PATH.search(path) is None


def is_clean_text(data, path=''):
    if Path(path).suffix.lower() in {'.js', '.html', '.css', '.md', '.json', '.tsv', '.skel', '.atlas'}:
        return BAD_TEXT.search(data.decode('utf-8', 'replace')) is None
    return True
