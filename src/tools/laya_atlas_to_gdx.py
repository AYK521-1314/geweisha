#!/usr/bin/env python3
"""Laya 图集 (JSON + PNG) → libGDX TextureAtlas (.atlas) 离线转换。

选型：离线转换（而非运行时解析器）。理由：
  1. libGDX 的 AssetManager 自带 TextureAtlasLoader，转换后可直接按标准方式加载/管理/释放，
     渲染热路径无需任何自定义解析代码；
  2. 生成的 .atlas 符合 libGDX TexturePacker 文本格式（首行=贴图名，帧名与皮肤名一致），可被官方工具链直接读取；
  3. 转换可离线断言（帧数、帧矩形逐一与 Laya JSON 对账），结果确定、可重复；
  4. 运行时解析器需另写 AssetLoader 并重复实现 libGDX 已有的图集逻辑，收益为负。
代价：多一份 .atlas 文本与一份 PNG 副本（libGDX 按相对文件名找贴图）。

用法：python3 tools/laya_atlas_to_gdx.py <laya.atlas.json> [--out-dir DIR]
"""
import argparse
import hashlib
import json
import shutil
import sys
from pathlib import Path


def convert(laya_path: Path, out_dir: Path) -> dict:
    data = json.loads(laya_path.read_text(encoding="utf-8"))
    meta = data.get("meta", {})
    image_name = meta.get("image") or (laya_path.stem + ".png")
    frames = data["frames"]
    if any("rotated" in f and f["rotated"] for f in frames.values()):
        raise SystemExit(f"{laya_path}: 存在旋转帧，libGDX .atlas 无法直接表达")

    from PIL import Image  # 仅用于读取页尺寸；Pillow 为既有环境依赖
    with Image.open(laya_path.parent / image_name) as im:
        page_w, page_h = im.size
    # libGDX .atlas 页头：首行必须是贴图文件名（相对本 .atlas 所在目录）
    lines = [
        image_name,
        f"size: {page_w}, {page_h}",
        "format: RGBA8888",
        "filter: Linear,Linear",
        "repeat: none",
    ]
    names = []
    for key in sorted(frames):
        f = frames[key]
        fr = f["frame"]
        src = f.get("sourceSize", fr)
        off = f.get("spriteSourceSize", {"x": 0, "y": 0})
        if fr.get("idx", 0) != 0:
            raise SystemExit(f"{laya_path}: 多页图集暂不支持 ({key})")
        name = key[:-4] if key.endswith(".png") else key  # 去掉 .png，与皮肤名一致
        names.append(name)
        lines += [
            name,
            f"  xy: {fr['x']}, {fr['y']}",
            f"  size: {fr['w']}, {fr['h']}",
            f"  orig: {src['w']}, {src['h']}",
            f"  offset: {off['x']}, {off['y']}",
            "  index: -1",
        ]
    if len(set(names)) != len(names):
        raise SystemExit(f"{laya_path}: 去 .png 后帧名重复")

    out_dir.mkdir(parents=True, exist_ok=True)
    out_atlas = out_dir / (laya_path.stem + ".atlas")
    out_atlas.write_text("\n".join(lines) + "\n", encoding="utf-8")
    src_png = laya_path.parent / image_name
    out_png = out_dir / image_name
    if src_png.resolve() != out_png.resolve():
        shutil.copyfile(src_png, out_png)

    sha = lambda p: hashlib.sha256(p.read_bytes()).hexdigest()
    if sha(src_png) != sha(out_png):
        raise SystemExit(f"PNG 副本与源文件不一致: {out_png}")
    return {"laya_atlas": str(laya_path), "frames": len(frames), "gdx_atlas": str(out_atlas),
            "png": str(out_png), "png_bytes": out_png.stat().st_size}


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("laya_atlas", nargs="+")
    ap.add_argument("--out-dir", required=True)
    a = ap.parse_args()
    out = Path(a.out_dir)
    rows = [convert(Path(p), out) for p in a.laya_atlas]
    for r in rows:
        print(f"OK {Path(r['laya_atlas']).name}: {r['frames']} 帧 → {r['gdx_atlas']} (+{Path(r['png']).name} "
              f"{r['png_bytes']} B, SHA-256 与源一致)")
    print(f"转换成功 {len(rows)}/{len(rows)} 个图集")
    return 0


if __name__ == "__main__":
    sys.exit(main())
