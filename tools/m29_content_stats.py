#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""M29：ZIP 中央目录条目 → 可验证事实统计（只读，不解压素材、不含主观评价）。

输入是 (name, uncompressed_size) 列表，可来自 HTTP Range 中央目录解析，
也可来自本地 zipfile.infolist()，两边共用本模块保证抽验误差 0。
"""

from __future__ import annotations

import json
import os
import re
from collections import Counter, defaultdict
from typing import Iterable

IMG_EXT = {".png", ".jpg", ".jpeg", ".webp", ".gif", ".bmp", ".tga", ".svg"}
AUDIO_EXT = {".mp3", ".ogg", ".wav", ".m4a", ".aac", ".flac", ".opus", ".wma"}
FONT_EXT = {".ttf", ".otf", ".woff", ".woff2", ".ttc"}
SPINE_EXT = {".skel", ".atlas"}
VIDEO_EXT = {".mp4", ".webm", ".mov", ".avi"}

SKIN_DIR_HINTS = ("card-skins", "card_skins", "skins", "皮肤", "portrait", "character-skin")
CHARACTER_EXCLUDE = {"translation", "translations", "index.js", "package.js"}


def ext_of(name: str) -> str:
    return os.path.splitext(name)[1].lower()


def classify_bytes(name: str, size: int, out: Counter) -> None:
    e = ext_of(name)
    low = name.lower()
    if e in IMG_EXT:
        cat = "图片"
    elif e in AUDIO_EXT:
        cat = "音频"
    elif e in SPINE_EXT or "/animation/" in low or "/spine" in low:
        cat = "骨骼动画"
    elif e in FONT_EXT:
        cat = "字体"
    elif e in VIDEO_EXT:
        cat = "视频"
    elif e in {".js", ".ts", ".json", ".css", ".html", ".lua", ".mjs", ".cjs", ".md", ".txt", ".ini"}:
        cat = "代码与文本"
    else:
        cat = "其他"
    out[cat] += max(0, size)


def _is_character_js(name: str) -> bool:
    """严格统计扩展根下 character/ 的武将定义文件，不把 ui/character/ 等界面脚本算作武将。"""
    if ext_of(name) != ".js":
        return False
    parts = name.split("/")
    is_char_dir = (
        (len(parts) >= 2 and parts[0].lower() == "character")
        or (len(parts) >= 4 and parts[0] == "extension" and parts[2].lower() == "character")
    )
    if not is_char_dir:
        return False
    base = parts[-1].lower()
    return base not in CHARACTER_EXCLUDE


def _is_skin_image(name: str) -> bool:
    if ext_of(name) not in IMG_EXT:
        return False
    low = name.lower()
    return any(h in low for h in SKIN_DIR_HINTS)


def group_entries(entries: Iterable[tuple[str, int]]) -> tuple[dict[str, list[tuple[str, int]]], str]:
    """按扩展分组：优先 extension/<名>/，否则 ZIP 根即单扩展。"""
    arr = [(n.replace("\\", "/"), int(s or 0)) for n, s in entries if not n.endswith("/")]
    by_ext: dict[str, list[tuple[str, int]]] = defaultdict(list)
    has_ext_dir = any(n.startswith("extension/") and n.count("/") >= 2 for n, _ in arr)
    if has_ext_dir:
        for n, s in arr:
            parts = n.split("/")
            if parts[0] == "extension" and len(parts) >= 3:
                by_ext[parts[1]].append((n, s))
            else:
                by_ext["(共享资源)"].append((n, s))
        layout = "extension/<名>/"
    else:
        by_ext["(包根扩展)"] = arr
        layout = "包根即扩展"
    return dict(by_ext), layout


def analyze_entries(entries: Iterable[tuple[str, int]], display_name: str | None = None) -> dict:
    """统计单组条目；所有数字均为文件级可验证事实。"""
    arr = [(n, int(s or 0)) for n, s in entries if not n.endswith("/")]
    imgs = [n for n, _ in arr if ext_of(n) in IMG_EXT]
    auds = [n for n, _ in arr if ext_of(n) in AUDIO_EXT]
    skels = [n for n, _ in arr if ext_of(n) == ".skel"]
    atlases = [n for n, _ in arr if ext_of(n) == ".atlas"]
    fonts = [n for n, _ in arr if ext_of(n) in FONT_EXT]
    chars = [n for n, _ in arr if _is_character_js(n)]
    skins = [n for n, _ in arr if _is_skin_image(n)]
    char_imgs = [n for n, _ in arr if ext_of(n) in IMG_EXT and "/image/character/" in "/" + n.lower()]

    audio_formats = Counter(ext_of(n).lstrip(".") for n in auds)
    font_formats = Counter(ext_of(n).lstrip(".") for n in fonts)
    skel_bases = {os.path.splitext(os.path.basename(n))[0] for n in skels}
    atlas_bases = {os.path.splitext(os.path.basename(n))[0] for n in atlases}
    paired = len(skel_bases & atlas_bases)

    dir_files: Counter = Counter()
    dir_bytes: Counter = Counter()
    for n, s in arr:
        seg = n.split("/")
        key = "/".join(seg[:2]) if len(seg) > 2 else (seg[0] if len(seg) > 1 else "(根文件)")
        dir_files[key] += 1
        dir_bytes[key] += s

    cat_bytes: Counter = Counter()
    for n, s in arr:
        classify_bytes(n, s, cat_bytes)
    total_bytes = sum(cat_bytes.values()) or 1
    cat_share = [
        {"name": k, "bytes": v, "percent": round(v * 1000.0 / total_bytes) / 10.0}
        for k, v in cat_bytes.most_common()
    ]

    return {
        "extensionName": display_name,
        "bytes": sum(s for _, s in arr),
        "files": len(arr),
        "characters": len(chars),
        "skins": len(skins),
        "voices": len(auds),
        "voiceFormats": dict(audio_formats.most_common()),
        "skeletonAnimations": {
            "has": bool(skels or atlases),
            "skel": len(skels),
            "atlas": len(atlases),
            "pairedSets": paired,
        },
        "fonts": len(fonts),
        "fontFormats": dict(font_formats.most_common()),
        "images": len(imgs),
        "characterImages": len(char_imgs),
        "categoryShare": cat_share,
        "topDirs": [
            {"path": k, "files": dir_files[k], "bytes": dir_bytes[k]}
            for k, _ in dir_bytes.most_common(12)
        ],
        "notes": [
            f"character/ 下武将定义文件 {len(chars)} 个",
            f"皮肤/立绘目录图片 {len(skins)} 张",
            f"音频 {len(auds)} 条（{', '.join(f'{k} {v}' for k, v in audio_formats.most_common()) or '无'}）",
            f"骨骼动画 {'有' if (skels or atlases) else '无'}：.skel {len(skels)} / .atlas {len(atlases)}，同名配对 {paired} 套",
            f"字体文件 {len(fonts)} 个" + (f"（{', '.join(f'{k} {v}' for k, v in font_formats.most_common())}）" if font_formats else ""),
        ],
    }


def parse_info_json(text: str | None) -> dict:
    if not text:
        return {}
    try:
        d = json.loads(text)
        return d if isinstance(d, dict) else {}
    except Exception:  # noqa: BLE001
        return {}


def parse_dependencies(info: dict, extra_texts: dict[str, str]) -> dict:
    """只从可验证元数据中提取依赖与适配版本，不臆测。"""
    deps: list[str] = []
    adapter = str(info.get("minNonameVersion") or info.get("nonameVersion") or "").strip()
    blob = "\n".join([json.dumps(info, ensure_ascii=False)] + list(extra_texts.values()))
    # 常见显式依赖字段
    for key in ("dependencies", "depends", "require", "requires"):
        v = info.get(key)
        if isinstance(v, list):
            deps.extend(str(x) for x in v)
        elif isinstance(v, dict):
            deps.extend(str(k) for k in v.keys())
        elif isinstance(v, str):
            deps.append(v)
    for m in re.finditer(r"(?:需要|依赖|需先安装|需先装|先装)\s*[「《\"']?([^\s，,。、》」\"']{2,30})", blob):
        cand = m.group(1)
        if any(k in cand for k in ("扩展", "UI", "ui", "包", "基础")) and cand not in deps:
            deps.append(cand)
    if not adapter:
        m = re.search(r"(?:minNonameVersion|适配无名杀版本|无名杀版本)\D{0,8}(\d+(?:\.\d+){1,3})", blob)
        if m:
            adapter = m.group(1)
    return {
        "dependencies": deps,
        "dependenciesNote": "、".join(deps) if deps else "包元数据未声明其他扩展依赖",
        "nonameVersion": adapter or "包元数据未声明",
    }


def readme_summary(readme: str | None, max_chars: int = 90) -> str:
    """从 README 提取一句事实性描述（取首个非空非标题段落）。"""
    if not readme:
        return "未提供 README 摘要"
    for raw in readme.splitlines():
        line = re.sub(r"[#>*`\[\]\(\)\s]+", " ", raw).strip()
        line = re.sub(r"\s+", " ", line)
        if len(line) >= 6 and not line.startswith("http"):
            return line[:max_chars]
    return "未提供 README 摘要"


def build_extension_items(
    entries: Iterable[tuple[str, int]],
    repo: str,
    default_name: str,
    extra_texts: dict[str, str] | None = None,
) -> list[dict]:
    """把整个 ZIP 的条目表拆成逐扩展摘要列表。"""
    groups, layout = group_entries(entries)
    texts = dict(extra_texts or {})
    out = []
    for key, es in groups.items():
        if key == "(共享资源)" and len(groups) > 1:
            continue
        info = parse_info_json(texts.get(f"{key}/info.json") or texts.get("info.json"))
        info_name = str(info.get("name") or "").strip()
        if key == "(包根扩展)":
            name = info_name or default_name or repo.split("/")[-1]
        else:
            name = info_name or key
        st = analyze_entries(es, display_name=name)
        prefix = "" if key == "(包根扩展)" else f"extension/{key}/"
        local_texts = {k.replace(prefix, "", 1): v for k, v in texts.items() if k.startswith(prefix)}
        if key == "(包根扩展)":
            local_texts = dict(texts)
        dep = parse_dependencies(info, local_texts)
        st.update({
            "layout": layout,
            "infoVersion": str(info.get("version") or "").strip(),
            "author": str(info.get("author") or "").strip(),
            "dependencies": dep["dependencies"],
            "dependenciesNote": dep["dependenciesNote"],
            "nonameVersion": dep["nonameVersion"],
        })
        out.append(st)
    return out
