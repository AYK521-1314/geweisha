#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""从 17.1 GB 全量包抽取「无名杀」社区武将库（DuYu1305__noname-HeroCodexEdition），
生成 2,300+ 名可查可看的武将图鉴，打进 APK。

- 数据：character/<pack>/character.js（势力/体力/技能） + translate.js（武将名/技能名/技能说明）
- 立绘：image/character/<id>.jpg → WebP 400x472 q82
- 排除：已由 core 提供的 26 名标准武将（由 CodexView.heroesJson() 输出，避免重复）
- 输出：
    src/android-build/hall_assets/heroes/art/<id>.webp
    src/android-build/hall_assets/heroes/index.js     （window.__GW_HEROES=[...]）
    src/android-build/hall_assets/heroes/index.tsv    （原生 CodexView：id\tname\tfaction\thp\tskills\tart）
    docs/hero_library_manifest.json
"""
from pathlib import Path
from concurrent.futures import ThreadPoolExecutor
import io
import json
import os
import re
import subprocess
import zipfile

from PIL import Image

ROOT = Path("/workspace")
ZIP = ROOT / "public_packs/dist/geweisha_full.zip"
OUT = ROOT / "src/android-build/hall_assets/heroes"
ART = OUT / "art"
NAT = OUT / "nat"
MANIFEST = ROOT / "docs/hero_library_manifest.json"
PACK = "DuYu1305__noname-HeroCodexEdition"
CHAR_DIR = PACK + "/character/"
IMG_DIR = PACK + "/image/character/"

# core 已提供的 26 名标准武将（generalId 1..26），库中不再重复
CORE_SKIP = {
    "liubei", "guanyu", "zhangfei", "zhugeliang", "zhaoyun", "machao", "huangyueying",
    "tw_sunquan", "ganning", "lvmeng", "huanggai", "zhouyu", "daqiao", "luxun",
    "sp_sunshangxiang", "caocao", "simayi", "xiahoudun", "zhangliao", "xuchu", "guojia",
    "zhenji", "huatuo", "lvbu", "diaochan", "huaxiong",
}

FACTION = {
    "wei": "魏", "shu": "蜀", "wu": "吴", "qun": "群", "jin": "晋", "shen": "神",
    "key": "幻", "western": "西", "devil": "魔",
}

MAX_SIDE = 472
QUALITY = 82
NAT_SIDE = 300
MAX_DESC = 150
ID_RE = re.compile(r"^[A-Za-z0-9_]+$")

TR_PAT = re.compile(r'^\s*([A-Za-z0-9_$]+):\s*(?:"((?:[^"\\]|\\.)*)"|`([^`]*)`)', re.M)


def load_chars(z: zipfile.ZipFile):
    chars = {}
    files = sorted(n for n in z.namelist() if n.startswith(CHAR_DIR) and n.endswith("/character.js"))
    for n in files:
        s = z.read(n).decode("utf-8", "ignore")
        s = s.replace("export default characters;", "").replace("const characters =", "var characters =")
        js = "var characters;\n" + s + "\nconsole.log(JSON.stringify(characters));"
        r = subprocess.run(["node", "-e", js], capture_output=True, text=True)
        if r.returncode != 0:
            print("skip pack", n, r.stderr[:120].replace("\n", " "))
            continue
        try:
            d = json.loads(r.stdout)
        except Exception as e:  # noqa: BLE001
            print("bad json", n, e)
            continue
        for k, v in d.items():
            if k not in chars and isinstance(v, dict):
                v["_pack"] = n[len(CHAR_DIR):].split("/")[0]
                chars[k] = v
    return chars


def load_translates(z: zipfile.ZipFile):
    tr = {}
    files = sorted(n for n in z.namelist() if n.startswith(CHAR_DIR) and n.endswith("/translate.js"))
    for n in files:
        s = z.read(n).decode("utf-8", "ignore")
        for m in TR_PAT.finditer(s):
            k = m.group(1)
            if m.group(2) is not None:
                try:
                    v = json.loads('"' + m.group(2) + '"')
                except Exception:  # noqa: BLE001
                    v = m.group(2)
            else:
                v = m.group(3)
                v = re.sub(r"\$\{[^}]*\}", "", v)
                v = re.sub(r"<[^>]+>", "", v)
            tr.setdefault(k, v)
    return tr


def short(s: str) -> str:
    s = re.sub(r"\s+", " ", (s or "")).strip()
    return s if len(s) <= MAX_DESC else s[:MAX_DESC] + "…"


def main() -> None:
    z = zipfile.ZipFile(ZIP)
    names = z.namelist()
    imgs = {}
    for n in names:
        if not n.startswith(IMG_DIR):
            continue
        low = n.rsplit("/", 1)[-1].lower()
        if not low.endswith((".jpg", ".jpeg", ".png")):
            continue
        imgs.setdefault(n.rsplit("/", 1)[-1].rsplit(".", 1)[0], n)

    chars = load_chars(z)
    tr = load_translates(z)
    print("chars", len(chars), "translates", len(tr))

    entries = []
    for cid, c in chars.items():
        if cid in CORE_SKIP:
            continue
        if not ID_RE.match(cid) or len(cid) > 48:
            continue
        name = tr.get(cid) or c.get("names") or cid
        if isinstance(name, str) and "|" in name:
            name = name.replace("|", "")
        if not isinstance(name, str) or not name.strip():
            name = cid
        src = None
        im = c.get("img")
        if isinstance(im, str):
            b = os.path.basename(im).rsplit(".", 1)[0]
            if b in imgs:
                src = imgs[b]
        if src is None and cid in imgs:
            src = imgs[cid]
        if src is None:
            continue  # 无立绘的极少数条目不入库
        groups = []
        for g in [c.get("group")] + list(c.get("doubleGroup") or []):
            if isinstance(g, str) and FACTION.get(g) and FACTION[g] not in groups:
                groups.append(FACTION[g])
        if not groups:
            groups = ["群"]
        hp = c.get("hp")
        if not isinstance(hp, int) or hp <= 0 or hp > 12:
            hp = 4
        skills, descs = [], []
        for sk in c.get("skills") or []:
            if not isinstance(sk, str):
                continue
            nm = tr.get(sk)
            if not nm or not isinstance(nm, str):
                # 无译名（少数事件/衍生技）跳过
                continue
            if nm in skills:
                continue
            skills.append(nm)
            d = tr.get(sk + "_info")
            descs.append(short(d) if isinstance(d, str) else "")
        entries.append({
            "id": cid, "name": name.strip(), "faction": "/".join(groups), "hp": hp,
            "skills": skills, "desc": descs, "src": src,
        })

    # 排序：先按势力（魏蜀吴群晋神幻西魔），再按名字，保证展示稳定
    order = {v: i for i, v in enumerate(["魏", "蜀", "吴", "群", "晋", "神", "幻", "西", "魔"])}
    entries.sort(key=lambda e: (order.get(e["faction"].split("/")[0], 9), e["name"], e["id"]))
    print("library heroes", len(entries), "with skills", sum(1 for e in entries if e["skills"]))

    ART.mkdir(parents=True, exist_ok=True)
    NAT.mkdir(parents=True, exist_ok=True)
    for old in ART.glob("*.webp"):
        old.unlink()
    for old in NAT.glob("*.jpg"):
        old.unlink()

    def convert(e):
        raw = z.read(e["src"])
        try:
            im = Image.open(io.BytesIO(raw)).convert("RGB")
        except Exception as ex:  # noqa: BLE001
            print("bad image", e["src"], ex)
            return e, 0, 0
        w, h = im.size
        sc = min(1.0, MAX_SIDE / max(w, h))
        if sc < 1.0:
            im = im.resize((max(1, int(w * sc)), max(1, int(h * sc))), Image.LANCZOS)
        buf = io.BytesIO()
        im.save(buf, format="WEBP", quality=QUALITY, method=4)
        data = buf.getvalue()
        (ART / (e["id"] + ".webp")).write_bytes(data)
        # 原生 CodexView 用 JPEG（libGDX 纹理解码不保证支持 WebP）
        ni = im.copy()
        ni.thumbnail((NAT_SIDE, NAT_SIDE), Image.LANCZOS)
        nbuf = io.BytesIO()
        ni.save(nbuf, format="JPEG", quality=82, optimize=True)
        nb = nbuf.getvalue()
        (NAT / (e["id"] + ".jpg")).write_bytes(nb)
        e["_nat"] = len(nb)
        return e, len(data), len(raw)

    total = src_total = nat_total = 0
    done = 0
    with ThreadPoolExecutor(max_workers=8) as ex:
        for e, nbytes, nsrc in ex.map(convert, entries):
            if nbytes == 0:
                e["_skip"] = True
                continue
            total += nbytes
            nat_total += int(e.get("_nat", 0))
            src_total += nsrc
            done += 1
            if done % 300 == 0:
                print("converted", done, "/", len(entries), f"{total/1e6:.1f} MB")

    entries = [e for e in entries if not e.get("_skip")]

    lib = []
    tsv = []
    for e in entries:
        art = f"../heroes/art/{e['id']}.webp"
        lib.append({
            "id": e["id"], "name": e["name"], "faction": e["faction"], "hp": e["hp"],
            "skills": e["skills"], "desc": e["desc"], "art": art,
            "skins": [{"file": art, "label": "经典立绘"}],
        })
        tsv.append("\t".join([
            e["id"], e["name"], e["faction"], str(e["hp"]),
            "，".join(e["skills"]), f"heroes/nat/{e['id']}.jpg",
        ]))

    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / "index.js").write_text("window.__GW_HEROES=" + json.dumps(lib, ensure_ascii=False, separators=(",", ":")) + ";\n", encoding="utf-8")
    (OUT / "index.tsv").write_text("\n".join(tsv) + "\n", encoding="utf-8")
    manifest = {
        "schema": "geweisha-hero-library-v1",
        "source": "public_packs/dist/geweisha_full.zip#" + PACK,
        "license": "开源社区武将包（DuYu1305__noname-HeroCodexEdition，随全量包已通过四重零残留扫描）",
        "count": len(lib),
        "coreExcluded": len(CORE_SKIP),
        "artTotalBytes": total,
        "nativeThumbBytes": nat_total,
        "srcTotalBytes": src_total,
        "rawToWebpRatio": round(total / max(1, src_total), 4),
        "artMaxSide": MAX_SIDE,
        "webpQuality": QUALITY,
        "perFaction": {},
    }
    fac = {}
    for e in entries:
        k = e["faction"].split("/")[0]
        fac[k] = fac.get(k, 0) + 1
    manifest["perFaction"] = fac
    MANIFEST.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print("done", len(lib), "heroes;", f"art {total/1e6:.1f} MB from {src_total/1e6:.1f} MB;", manifest["perFaction"])


if __name__ == "__main__":
    main()
