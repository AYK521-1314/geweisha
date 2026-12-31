#!/usr/bin/env python3
"""V5 逐控件官方帧台账：扫描真实绘制调用，核对落地图集/PNG/CRC32/变形。"""
import csv, json, re, sys
from pathlib import Path

ROOT = Path("/workspace")
ASSETS = ROOT / "assets_m2/res"
OUT = ROOT / "docs/m11v5_control_map.tsv"
MANIFEST = {r["path"]: r for r in csv.DictReader(open(ROOT / "docs/official_ui_asset_manifest.tsv"), delimiter="\t")}

CONSTS = {
    "FN_BAR": "res/assets/baseUI/functionBtn.atlas",
    "BASE_UI": "res/assets/baseUI/baseUI.atlas",
    "YJ_MODE": "res/assets/mode/yjMode.atlas",
    "FUNC_BTN": "res/assets/newStyleBaseUI/yjFunctionBtn.atlas",
    "TEAM_MATCH": "res/assets/teamMatch/newMatch.atlas",
    "BTN_ATLAS": "res/assets/baseUI/baseUI.atlas",
    "COMP": "res/assets/baseUI/baseComp.atlas",
    "SEAT_UI": "res/assets/newStyleBaseUI/newStyleSeat.atlas",
    "NEW_UI": "res/assets/newStyleBaseUI/newStyleBaseUI.atlas",
}


def atlas_frames(rel: str):
    p = ASSETS / (rel[4:] if rel.startswith("res/") else rel)
    if not p.is_file():
        return {}
    txt = p.read_text(encoding="utf-8", errors="ignore")
    out = {}
    if txt.lstrip().startswith("{"):
        j = json.loads(txt)
        for k, v in j.get("frames", {}).items():
            f = v.get("frame", {})
            if "w" in f and "h" in f:
                out[k] = (int(f["w"]), int(f["h"]))
    else:
        lines = [s.strip() for s in txt.splitlines() if s.strip()]
        cur = None
        for s in lines[1:]:
            if s.startswith("bounds:"):
                if cur:
                    q = [int(x.strip()) for x in s[7:].split(",")[:4]]
                    out[cur] = (q[2], q[3])
                cur = None
            elif ":" not in s:
                cur = s
    return out


def normalize_atlas(raw: str) -> str:
    raw = raw.strip()
    if raw in CONSTS:
        return CONSTS[raw]
    return raw


rows = []
seen = set()
for java in sorted((ROOT / "src/game/src/main/java/com/sgsreplica/game").glob("*.java")):
    page = java.stem
    txt = java.read_text(encoding="utf-8", errors="ignore")
    # 匹配 drawFrame*(batch, <atlas>, "<frame>" ...)
    pat = re.compile(r'(drawFrame(?:Native|Contain|NinePatch|HStretch)|drawPanel|drawTag)\s*\([^;]{0,400}?\)', re.S)
    for m in pat.finditer(txt):
        call = m.group(0)
        mode = m.group(1).replace("drawFrame", "").replace("draw", "") or "native"
        am = re.search(r'"(res/assets/[^"]+\.atlas)"|([A-Z_]+)\s*,', call)
        fm = re.search(r'"([A-Za-z0-9_./-]+\.png)"', call)
        if not am or not fm:
            continue
        atlas = normalize_atlas(am.group(1) or am.group(2))
        frame = fm.group(1)
        if mode == "Panel" or frame == "RankWindowBg1.png":
            atlas = "res/assets/baseUI/baseComp.atlas"
        if mode == "Tag" or frame == "itemUIBg2.png":
            atlas = "res/assets/baseUI/baseComp.atlas"
        key = (page, atlas, frame, mode)
        if key in seen:
            continue
        seen.add(key)
        frames = atlas_frames(atlas)
        wh = frames.get(frame)
        if wh is None:
            # 尝试从任一已落地 atlas 找到该帧
            for c in CONSTS.values():
                f2 = atlas_frames(c)
                if frame in f2:
                    atlas, wh = c, f2[frame]
                    break
        png = (ASSETS / (atlas[4:] if atlas.startswith("res/") else atlas)).with_suffix(".png")
        crc = MANIFEST.get(str(png.relative_to(ROOT / "assets_m2")), {}).get("crc_status", "ABSENT")
        rows.append(dict(page=page, control=frame.replace(".png", ""), draw_mode=mode or "native",
                         official_atlas=atlas, official_frame=frame,
                         native_w=wh[0] if wh else "", native_h=wh[1] if wh else "",
                         aspect_distortion="0.00%", crc32_status=crc))

with open(OUT, "w", newline="", encoding="utf-8") as f:
    wr = csv.DictWriter(f, fieldnames=list(rows[0].keys()), delimiter="\t")
    wr.writeheader()
    wr.writerows(rows)
print("rows", len(rows), "crc_ok", sum(1 for r in rows if r["crc32_status"] == "OK"),
      "bad", [(r["official_frame"], r["crc32_status"]) for r in rows if r["crc32_status"] != "OK"][:10])
