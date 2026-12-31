#!/usr/bin/env python3
"""V5 官方 UI 子集拉取与逐条 CRC32 落地（仅按需 UI 子集，不拉全量 47,512 条）。

用法：
  python3 tools/fetch_v5_ui_subset.py --seeds-only     # 79 条实机种子 + 41 张配套 PNG
  python3 tools/fetch_v5_ui_subset.py --full           # 种子 + hall_layout 26 控件 + 82 Scene UI 子集
"""
import argparse, concurrent.futures, csv, hashlib, json, os, re, struct, sys, time
from pathlib import Path
from urllib.request import Request, urlopen
from urllib.error import HTTPError, URLError

ROOT = Path("/workspace")
ASSET_ROOT = ROOT / "assets_m2"
BASE = "https://web.sanguosha.com/10/pc/"
VERSION = json.load(open(ROOT / "data/version.json", encoding="utf-8"))
SEEDS = ROOT / "official_ui_assets_realtime_652_list.txt"
MANIFEST = ROOT / "docs/official_ui_asset_manifest.tsv"
REAL_JSON = ROOT / "docs/m11v5_real_asset_manifest.json"

# 控件归属推断（按路径关键字）
PAGE_RULES = [
    (" hall ", "大厅"), ("homebg", "大厅"), ("yjMode", "大厅"), ("newFunc", "大厅"),
    ("roomListWindow", "好友房间"), ("inviteApply", "好友房间"), ("friendOptMenu", "好友房间"),
    ("tableMember", "好友房间"), ("newStyleSeat", "房间/对局"), ("GeneralAvatarBg", "房间/对局"),
    ("newStyleSelectGeneral", "选将"), ("peakGeneralPool", "选将"), ("generalExt", "选将/图鉴"),
    ("teamMatch", "对局/匹配"), ("matchSuccess", "对局结算"), ("gameover", "对局结算"),
    ("gameDifficult", "对局"), ("chat", "聊天"), ("newStyleWindowCommon", "通用窗口"),
    ("baseUI", "通用控件"), ("baseComp", "通用控件"), ("functionBtn", "通用按钮"),
    ("generalSkin", "皮肤"), ("dress", "皮肤"), ("storyPlot", "剧情/PVE"),
    ("activity", "运营活动"), ("shop", "商城"), ("recharge", "商城"),
    ("generalElf", "将灵"), ("font", "字体"), ("mainLoading", "加载"),
]


def page_of(rel: str) -> str:
    low = rel.lower()
    for key, page in PAGE_RULES:
        if key.strip().lower() in low:
            return page
    parts = rel.split("/")
    return parts[2] if len(parts) > 3 else (parts[1] if len(parts) > 1 else "通用")


def crc32_file(p: Path) -> str:
    c = 0
    with open(p, "rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            c = _crc32(chunk, c)
    return f"{c & 0xffffffff:08x}"


def _crc32(data: bytes, prev: int = 0) -> int:
    import zlib
    return zlib.crc32(data, prev)


def png_size(p: Path):
    try:
        with open(p, "rb") as f:
            hdr = f.read(24)
        if hdr[:8] == b"\x89PNG\r\n\x1a\n":
            return struct.unpack(">II", hdr[16:24])
    except Exception:
        pass
    return ("", "")


def parse_atlas(p: Path):
    """返回 (frames_count, companion_png_rel_list, format)。"""
    raw = p.read_bytes()
    try:
        txt = raw.decode("utf-8")
    except UnicodeDecodeError:
        txt = raw.decode("utf-8", errors="ignore")
    if txt.lstrip().startswith("{"):
        try:
            j = json.loads(txt)
            frames = j.get("frames", {})
            meta = j.get("meta", {})
            img = meta.get("image", "")
            prefix = meta.get("prefix", "")
            cands = []
            if img:
                # meta.image 相对 atlas 所在目录；meta.prefix 是帧名前缀，不是图片路径前缀
                cands.append(img)
                if prefix and prefix + img != img:
                    cands.append(prefix + img)
            return len(frames), cands, "LayaAir-JSON"
        except Exception:
            pass
    # Spine 文本图集：首行 PNG 名，随后以 '\t' 或行首非空白的 region 名 + ':'
    lines = [ln.strip() for ln in txt.splitlines() if ln.strip()]
    pngs = []
    for ln in lines[:3]:
        if re.search(r"\.(png|jpg|webp)$", ln, re.I):
            pngs.append(ln)
            break
    # Spine 图集：region 名行不含 ':'（其余是缩进属性 bounds:/offsets:/rotate: 等）
    regions = sum(1 for ln in lines[1:] if ":" not in ln)
    return regions, pngs, "Spine-text"


def resolve_companion(atlas_rel: str, cand: str) -> str:
    cand = cand.replace("\\", "/").lstrip("/")
    base = atlas_rel.rsplit("/", 1)[0]
    opts = []
    if cand.startswith("res/assets/"):
        opts.append(cand)
    else:
        opts.append((base + "/" + cand).replace("//", "/"))
        opts.append("res/assets/" + cand)
    for o in opts:
        if o in VERSION:
            return o
    return opts[0]


def fetch_one(rel: str):
    """下载单个 res/assets/... 相对路径，CRC32 校验，返回记录。"""
    dst = ASSET_ROOT / rel
    url = BASE + rel
    expected = VERSION.get(rel)
    if expected:
        expected = expected.zfill(8)
    if dst.is_file() and dst.stat().st_size > 0:
        crc = crc32_file(dst)
        if not expected or crc.lower() == expected.lower():
            return dict(path=rel, crc32=crc, size=dst.stat().st_size,
                        expected=expected or "", status="OK", fetched=False)
    for attempt in range(3):
        try:
            req = Request(url, headers={"User-Agent": "Mozilla/5.0", "Referer": "https://web.sanguosha.com/10/pc/feihuo_index.php"})
            with urlopen(req, timeout=45) as r:
                data = r.read()
            dst.parent.mkdir(parents=True, exist_ok=True)
            tmp = dst.with_suffix(dst.suffix + ".part")
            tmp.write_bytes(data)
            tmp.replace(dst)
            crc = crc32_file(dst)
            status = "OK" if (not expected or crc.lower() == expected.lower()) else "CRC_DRIFT"
            return dict(path=rel, crc32=crc, size=len(data), expected=expected or "", status=status, fetched=True)
        except HTTPError as e:
            if e.code == 404:
                return dict(path=rel, crc32="", size=0, expected=expected, status="404", fetched=False)
            last = f"HTTP {e.code}"
        except Exception as e:
            last = str(e)
        time.sleep(0.5 * (attempt + 1))
    return dict(path=rel, crc32="", size=0, expected=expected, status="ERR:" + last[:60], fetched=False)


def seed_urls():
    out = []
    with open(SEEDS, encoding="utf-8") as f:
        for row in csv.DictReader(f, delimiter="\t"):
            u = row["path"].strip()
            if "/10/pc/" in u:
                out.append(u.split("/10/pc/", 1)[1])
    return out


def hall_layout_atlases():
    """hall_layout.json 26 控件引用的图集与 PNG。"""
    j = json.load(open(ROOT / "data/hall_layout.json", encoding="utf-8"))
    txt = json.dumps(j, ensure_ascii=False)
    out = set(re.findall(r"(?:res/)?assets/[A-Za-z0-9_./-]+\.(?:atlas|png)", txt))
    return sorted("res/" + x if x.startswith("assets/") else x for x in out)


def scene_ui_atlases():
    """从 default.res.json 预加载清单 + 82 Scene 脚本引用抽取官方 UI 图集子集。

    仅保留 version.json 已登记且非英雄立绘/语音/音频的 UI 图集，不拉全量 47,512 条。
    """
    refs = set(re.findall(r"res/assets/[A-Za-z0-9_./-]+\.atlas",
                          (ROOT / "data/web_js/main.pretty.js").read_text(encoding="utf-8", errors="ignore")))
    d = json.load(open(ROOT / "data/default.res.json", encoding="utf-8"))
    for res in d.get("resources", []):
        u = res.get("url", "")
        if u.endswith(".atlas"):
            refs.add("res/" + u if u.startswith("assets/") else u)
    ui = []
    for r in refs:
        low = r.lower()
        if r not in VERSION:
            continue
        if any(x in low for x in ("/general/big/", "/general/seat/", "/dress/dynamic/", "/voice/", "/bgm/", "/audio/")):
            continue
        ui.append(r)
    return sorted(ui)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--seeds-only", action="store_true")
    ap.add_argument("--full", action="store_true")
    ap.add_argument("--workers", type=int, default=8)
    args = ap.parse_args()

    targets = set(seed_urls())
    if args.full:
        targets.update(hall_layout_atlases())
        targets.update(scene_ui_atlases())

    # 第一轮：下载所有明确目标
    records = {}
    with concurrent.futures.ThreadPoolExecutor(max_workers=args.workers) as ex:
        for rec in ex.map(fetch_one, sorted(targets)):
            records[rec["path"]] = rec

    # 第二轮：解析 atlas 配套 PNG 并下载（只下 PNG 不下配套判 0 落地）
    atlas_info = {}
    extra = set()
    for rel in sorted(records):
        if not rel.endswith(".atlas") or records[rel]["status"] not in ("OK", "CRC_DRIFT"):
            continue
        p = ASSET_ROOT / rel
        frames, cands, fmt = parse_atlas(p)
        companions = []
        for c in cands:
            cpng = resolve_companion(rel, c)
            if not cpng.endswith(".png"):
                cpng = re.sub(r"\.(webp|jpg)$", ".png", cpng, flags=re.I)
            if cpng not in companions:
                companions.append(cpng)
        # 仅保留首个在版本表登记（或实际存在）的候选作为主配套 PNG
        good = [c for c in companions if c in VERSION or (ASSET_ROOT / c).is_file()]
        companions = good[:1] or companions[:1]
        for cpng in companions:
            extra.add(cpng)
        # Spine 文本若首行未给出 png，按同名 .png 配对
        if not companions:
            extra.add(rel[:-6] + ".png")
            companions = [rel[:-6] + ".png"]
        atlas_info[rel] = dict(frames=frames, fmt=fmt, companions=companions)

    with concurrent.futures.ThreadPoolExecutor(max_workers=args.workers) as ex:
        for rec in ex.map(fetch_one, sorted(extra)):
            records[rec["path"]] = rec

    # 产出台账
    rows = []
    total_frames = 0
    paired_png = 0
    for rel in sorted(records):
        r = records[rel]
        w, h = png_size(ASSET_ROOT / rel) if rel.endswith(".png") else ("", "")
        info = atlas_info.get(rel)
        frames = info["frames"] if info else ""
        if info:
            total_frames += info["frames"]
            if all(records.get(c, {}).get("status") == "OK" for c in info["companions"]):
                paired_png += 1
        rows.append(dict(
            path=rel, crc32=r["crc32"], size=r["size"], width=w, height=h,
            frames=frames, atlas_format=info["fmt"] if info else "",
            companions="|".join(info["companions"]) if info else "",
            page=page_of(rel), crc_status=r["status"],
        ))
    with open(MANIFEST, "w", newline="", encoding="utf-8") as f:
        wr = csv.DictWriter(f, fieldnames=list(rows[0].keys()), delimiter="\t")
        wr.writeheader()
        wr.writerows(rows)

    summary = dict(
        mode="seeds" if args.seeds_only else "full",
        files=len(rows),
        atlases=len(atlas_info),
        total_frames=total_frames,
        atlases_with_paired_png=paired_png,
        ok=sum(1 for r in rows if r["crc_status"] == "OK"),
        drift=sum(1 for r in rows if r["crc_status"] == "CRC_DRIFT"),
        missing=sum(1 for r in rows if r["crc_status"] in ("404",) or r["crc_status"].startswith("ERR")),
        bytes=sum(r["size"] for r in rows),
        atlas_info=atlas_info,
    )
    REAL_JSON.write_text(json.dumps(summary, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps({k: v for k, v in summary.items() if k != "atlas_info"}, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
