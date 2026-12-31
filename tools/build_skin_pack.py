#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""从 17.1 GB 全量包抽取 26 名标准武将的皮肤立绘（fullskin/generals/full），
转码为轻量 WebP 打进 APK，作为「皮肤鉴赏」的真正皮肤原画（不再是手牌卡面）。

- 源：Mogara__QQunyingce-v2/image/fullskin/generals/full/*.png（MIT，见 licenses/hall）
- 输出：src/android-build/hall_assets/skins/<pinyin>/<n>.webp
- 清单：docs/skin_pack_manifest.json（含源路径、SHA256、许可，供署名与审计）
"""
from pathlib import Path
import hashlib
import io
import json
import zipfile

from PIL import Image

ROOT = Path("/workspace")
ZIP = ROOT / "public_packs/dist/geweisha_full.zip"
OUT = ROOT / "src/android-build/hall_assets/skins"
MANIFEST = ROOT / "docs/skin_pack_manifest.json"
REPO = "DuYu1305__noname-HeroCodexEdition/image/character/"

PINYIN = [
    "liubei", "guanyu", "zhangfei", "zhugeliang", "zhaoyun", "machao", "huangyueying",
    "tw_sunquan", "ganning", "lvmeng", "huanggai", "zhouyu", "daqiao", "luxun",
    "sunshangxiang", "caocao", "simayi", "xiahoudun", "zhangliao", "xuchu", "guojia",
    "zhenji", "huatuo", "lvbu", "diaochan", "huaxiong",
]
NAMES = [
    "刘备", "关羽", "张飞", "诸葛亮", "赵云", "马超", "黄月英",
    "孙权", "甘宁", "吕蒙", "黄盖", "周瑜", "大乔", "陆逊",
    "孙尚香", "曹操", "司马懿", "夏侯惇", "张辽", "许褚", "郭嘉",
    "甄姬", "华佗", "吕布", "貂蝉", "华雄",
]
# 立绘前缀 → 中文标签
LABELS = {
    "": "经典立绘", "tw_": "TW 绘", "sp_": "SP 绘", "kof_": "KOF 绘", "kof_nos_": "KOF 绚",
    "heg_": "霸业绘", "bgm_": "乐章绘", "jg_soul_": "晶魂绘", "jsp_": "JSP 绘", "vs_": "VS 绘",
    "neo_": "新绘", "shen": "神绘", "nos_": "NOS 绘", "pr_": "PR 绘", "yt_": "宴绘",
    "mb_": "MB 绘", "jun_": "军争绘", "re_": "RE 绘", "sb_": "SB 绘", "dc_": "DC 绘",
    "huan_": "幻绘", "boss_": "首领绘", "old_": "旧绘", "gz_": "国战绘", "jsrg_": "江山绘",
}
MAX_PER_HERO = 3
MAX_SIDE = 1024


def label_for(stem: str, base: str) -> str:
    if stem == base:
        return LABELS[""]
    for k, v in sorted(LABELS.items(), key=lambda kv: -len(kv[0])):
        if k and stem.startswith(k):
            return v
    return "皮肤立绘"


def main() -> None:
    z = zipfile.ZipFile(ZIP)
    names = z.namelist()
    index = {}
    for n in names:
        if not n.startswith(REPO):
            continue
        low = n.rsplit("/", 1)[-1].lower()
        if not low.endswith((".jpg", ".png", ".jpeg")):
            continue
        if any(k in low for k in ("shadow", "mark", "boss", "zhanfa", "icon")):
            continue
        index.setdefault(low, []).append(n)

    OUT.mkdir(parents=True, exist_ok=True)
    manifest = {"schema": "geweisha-skin-pack-v1", "license": "MIT (Mogara/QSanguosha-v2)",
                "source": "public_packs/dist/geweisha_full.zip#" + REPO, "heroes": []}
    total = 0
    for i, py in enumerate(PINYIN):
        base = py.split("_")[-1] if py.startswith("tw_") else py
        cands = []
        for fname, paths in index.items():
            stem = fname.rsplit(".", 1)[0]
            if stem == base or stem.endswith("_" + base) or stem.startswith(base + "_"):
                cands.append((0 if stem == base else 1, fname, paths[0]))
        if not cands:
            # 回退：许褚等在 DuYu character 缺失的武将，用 Mogara fullskin 立绘补足
            for n in names:
                low = n.rsplit("/", 1)[-1].lower()
                if "/image/fullskin/generals/full/" in n and low.endswith(".png") \
                        and (low[:-4] == base or low[:-4].endswith("_" + base)):
                    cands.append((0 if low[:-4] == base else 1, low, n))
        cands.sort()
        picked = cands[:MAX_PER_HERO]
        hero_dir = OUT / py
        hero_dir.mkdir(parents=True, exist_ok=True)
        skins = []
        for k, (_, fname, path) in enumerate(picked):
            raw = z.read(path)
            src_sha = hashlib.sha256(raw).hexdigest()
            try:
                im = Image.open(io.BytesIO(raw)).convert("RGB")
            except Exception as e:  # noqa: BLE001
                print("skip", path, e)
                continue
            w, h = im.size
            scale = min(1.0, MAX_SIDE / max(w, h))
            if scale < 1.0:
                im = im.resize((max(1, int(w * scale)), max(1, int(h * scale))), Image.LANCZOS)
            buf = io.BytesIO()
            im.save(buf, format="WEBP", quality=86, method=4)
            data = buf.getvalue()
            out_file = hero_dir / f"{k}.webp"
            out_file.write_bytes(data)
            total += len(data)
            skins.append({
                "file": f"../skins/{py}/{k}.webp",
                "label": label_for(fname.rsplit(".", 1)[0], base),
                "src": path,
                "srcSha256": src_sha,
                "bytes": len(data),
            })
        manifest["heroes"].append({"pinyin": py, "name": NAMES[i], "skins": skins})
        print(f"{NAMES[i]:<4} {py:<14} {len(skins)} 张  {sum(s['bytes'] for s in skins)//1024} KB")

    tsv = []
    for h in manifest["heroes"]:
        labels = ",".join(s["label"] for s in h["skins"])
        tsv.append(f'{h["pinyin"]}\t{len(h["skins"])}\t{labels}')
    (OUT / "index.tsv").write_text("\n".join(tsv) + "\n", encoding="utf-8")
    MANIFEST.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print("total", total // 1024, "KB;", MANIFEST)


if __name__ == "__main__":
    main()
