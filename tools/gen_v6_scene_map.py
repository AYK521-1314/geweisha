#!/usr/bin/env python3
"""V6-1 场景→资源组映射：default.res.json groups × resources × version.json × 82 Scene × hall_layout。

产出：
  docs/official_scene_resource_map.tsv   全部 group 的逐资源映射（路径/类型/CRC32/落地状态）
  docs/m11v6_key_scene_groups.json       本轮优先落地并挂载的关键场景组
"""
import csv, json, sys
from pathlib import Path
from collections import defaultdict

sys.path.insert(0, "/workspace/tools")
import fetch_v5_ui_subset as fetch

ROOT = Path("/workspace")
D = json.load(open(ROOT / "data/default.res.json", encoding="utf-8"))
V = json.load(open(ROOT / "data/version.json", encoding="utf-8"))
SCENES = [ln.split("\t")[0].strip() for ln in (ROOT / "data/web_scenes.tsv").read_text(encoding="utf-8").splitlines()[1:] if ln.strip()]
LAYOUT = json.load(open(ROOT / "data/hall_layout.json", encoding="utf-8"))
BY_NAME = {x["name"]: x["url"] for x in D["resources"]}
TYPE_BY_NAME = {x["name"]: x.get("type", "") for x in D["resources"]}

KEY_GROUPS = [
    "mainLoading", "login", "hall", "fqyzHall", "NSHallScene", "roomListWindow",
    "newStyleCreatRoom", "newStyleSelectGeneral", "nsSelectGeneral", "rankSelectWindow",
    "teamMatch", "newMatch", "matchBroadcas", "NSGeneralSkinWindow", "generalSkinBag",
    "generalBaseUI", "generalYJCMBaseUI", "storyPlot", "gameTongQueDuoPao",
    "gameActivity", "welfare", "shop", "generalElf", "elfHome", "nsAnnSignLottery",
]

EXT_TYPE = {".atlas": "atlas", ".png": "png", ".jpg": "jpg", ".skel": "spine_skel",
            ".sk": "laya_sk", ".json": "json", ".ttf": "font", ".webp": "webp"}


def kind_of(path: str, res_type: str):
    ext = Path(path).suffix.lower()
    if ext == ".atlas":
        txt = (fetch.ASSET_ROOT / path)
        if txt.is_file():
            head = txt.read_text(encoding="utf-8", errors="ignore").lstrip()
            return "atlas_laya_json" if head.startswith("{") else "atlas_spine_text"
        return "atlas"
    return EXT_TYPE.get(ext, res_type or ext.lstrip("."))


def scene_of(group: str):
    for s in SCENES:
        stem = s.replace("Scene", "")
        if stem and (stem.lower() == group.lower() or stem.lower() in group.lower()):
            return s
    return "Scene/" + group


def control_of(path: str):
    """与 hall_layout.json 26 控件交叉，返回匹配控件名（若有）。"""
    for c in LAYOUT.get("controls", []):
        cid = c.get("id", "")
        if cid and cid.lower() in path.lower():
            return cid
    return ""


def main():
    rows = []
    key_paths = set()
    group_defs = {g["name"]: [k.strip() for k in g["keys"].split(",") if k.strip()] for g in D["groups"]}
    for gname, keys in group_defs.items():
        scene = scene_of(gname)
        key_str = "|".join(keys)
        for k in keys:
            url = BY_NAME.get(k)
            if not url:
                rows.append(dict(scene=scene, group=gname, group_keys=key_str, resource_key=k,
                                 path="", type="unmapped", crc32="", version_crc32="",
                                 status="UNMAPPED", control=""))
                continue
            rel = "res/" + url if url.startswith("assets/") else url
            exp = V.get(rel, "")
            if exp:
                exp = exp.zfill(8)
            p = fetch.ASSET_ROOT / rel
            actual = fetch.crc32_file(p) if p.is_file() else ""
            status = ("OK" if (not exp or actual.lower() == exp.lower()) else "CRC_DRIFT") if actual else "NOT_LANDED"
            rows.append(dict(scene=scene, group=gname, group_keys=key_str, resource_key=k,
                             path=rel, type=kind_of(rel, TYPE_BY_NAME.get(k, "")),
                             crc32=actual, version_crc32=exp, status=status,
                             control=control_of(rel)))
            if gname in KEY_GROUPS and rel.endswith((".atlas", ".png", ".jpg", ".skel", ".sk", ".ttf", ".json")):
                key_paths.add(rel)

    out = ROOT / "docs/official_scene_resource_map.tsv"
    with open(out, "w", newline="", encoding="utf-8") as f:
        wr = csv.DictWriter(f, fieldnames=list(rows[0].keys()), delimiter="\t")
        wr.writeheader()
        wr.writerows(rows)

    # 下载关键场景组资源 + atlas 配套 PNG
    print("key groups", len(KEY_GROUPS), "direct paths", len(key_paths))
    from concurrent.futures import ThreadPoolExecutor
    with ThreadPoolExecutor(max_workers=12) as ex:
        initial = list(ex.map(fetch.fetch_one, sorted(key_paths)))
    extra = set()
    for rec in initial:
        if rec["path"].endswith(".atlas") and rec["status"] in ("OK", "CRC_DRIFT"):
            _, cands, _ = fetch.parse_atlas(fetch.ASSET_ROOT / rec["path"])
            for c in cands:
                cp = fetch.resolve_companion(rec["path"], c)
                if not cp.endswith(".png"):
                    cp = cp.rsplit(".", 1)[0] + ".png"
                extra.add(cp)
            if not cands:
                extra.add(rec["path"][:-6] + ".png")
    with ThreadPoolExecutor(max_workers=12) as ex:
        extra_res = list(ex.map(fetch.fetch_one, sorted(extra)))
    all_res = initial + extra_res
    print("landed", len(all_res), "OK", sum(1 for r in all_res if r["status"] == "OK"),
          "drift", sum(1 for r in all_res if r["status"] == "CRC_DRIFT"),
          "miss", sum(1 for r in all_res if r["status"] not in ("OK", "CRC_DRIFT")))
    (ROOT / "docs/m11v6_key_scene_groups.json").write_text(
        json.dumps(dict(groups=KEY_GROUPS, resources=sorted(key_paths | extra),
                        group_defs={k: group_defs[k] for k in KEY_GROUPS}),
                   ensure_ascii=False, indent=2), encoding="utf-8")
    print("map rows", len(rows), "groups", len(group_defs), "scenes", len(SCENES))


if __name__ == "__main__":
    main()
