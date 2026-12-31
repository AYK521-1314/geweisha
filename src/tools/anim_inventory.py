#!/usr/bin/env python3
"""M1.5-0 动画资源盘点：扫 version.json（资源清单）+ main.pretty.js（使用位置），只读取文件头，不下载整文件。

判定（以实测字节为准）：
  sk   : 文件头 `13 00` + `LAYAANIMATION:<ver>`（“LAYA” 位于第 2–5 字节；兼容裸 `LAYA` 开头）
  spine: `.skel` 二进制头（8 字节 hash 之后为版本串）或 JSON 内 "skeleton":{"spine":"x.y.z"}
  unknown: 其它
网络：仅对每个文件发一次 HTTP Range（≤2 KB）请求，必带 Referer；不落盘、不全量拉取。
用法：python3 tools/anim_inventory.py
"""
import concurrent.futures as cf
import csv
import json
import re
import subprocess
import sys
from collections import Counter, OrderedDict
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent.parent
VERSION = ROOT / "work/m0/version.json"
PRETTY = ROOT / "work/m0/main.pretty.js"
JS_INDEX = ROOT / "data/web_js_index.tsv"
OUT_TSV = ROOT / "data/anim_inventory.tsv"
CDN = "https://web.sanguosha.com/10/pc/"
REFERER = "https://web.sanguosha.com/10/pc/"
SPINE_RE = re.compile(r'"spine"\s*:\s*"(\d+\.\d+\.\d+)"')


def range_head(res_path: str, n: int) -> bytes:
    h = VERSION_HASH.get(res_path)
    url = CDN + res_path + ("?v=" + h if h else "")
    p = subprocess.run(["curl", "-sL", "-H", "Referer: " + REFERER, "-r", f"0-{n - 1}", url],
                       capture_output=True, timeout=60)
    return p.stdout[:n]


def classify_sk(res_path: str):
    head = range_head(res_path, 32)
    if head[2:6] == b"LAYA" or head[:4] == b"LAYA":
        m = re.search(rb"LAYAANIMATION:([\d.]+)", head)
        return "sk", (m.group(1).decode() if m else "?"), "head:" + head[:20].hex()
    return "unknown", "", "head:" + head[:20].hex()


def classify_skel(res_path: str):
    head = range_head(res_path, 96)
    m = re.search(rb"(\d+\.\d+\.\d+)", head)
    if m:
        return "spine", m.group(1).decode(), "head:" + head[:16].hex() + "…"
    return "unknown", "", "head:" + head[:20].hex()


def classify_json(res_path: str):
    head = range_head(res_path, 2048)
    text = head.decode("utf-8", "replace")
    m = SPINE_RE.search(text)
    if m:
        return "spine", m.group(1), '"skeleton":{"spine":"%s"}' % m.group(1)
    return "unknown", "", "head:" + head[:12].hex()


def classify(item):
    path, ext = item
    try:
        if ext == "sk":
            return path, *classify_sk(path)
        if ext == "skel":
            return path, *classify_skel(path)
        return path, *classify_json(path)
    except Exception as e:  # 网络异常如实记录
        return path, "unknown", "", "error:" + type(e).__name__


def build_js_usage():
    """一次遍历 main.pretty.js：记录资源 basename 与目录字符串的首次出现行及所在类。"""
    classes = []  # (line, class)
    with JS_INDEX.open(encoding="utf-8") as f:
        for row in csv.reader(f, delimiter="\t"):
            classes.append((int(row[1]), row[0]))
    classes.sort()
    import bisect
    lines = [c[0] for c in classes]

    def owner(line_no):
        i = bisect.bisect_right(lines, line_no) - 1
        return classes[i][1] if i >= 0 else "?"

    base = {}
    dirs = {}
    name_re = re.compile(r"([A-Za-z0-9_]+)\.(?:sk|skel)\b")
    dir_re = re.compile(r"res/assets/[A-Za-z0-9_./-]+/")
    with PRETTY.open(encoding="utf-8") as f:
        for n, line in enumerate(f, 1):
            for m in name_re.finditer(line):
                base.setdefault(m.group(1), (n, owner(n)))
            for m in dir_re.finditer(line):
                d = m.group(0)
                dirs.setdefault(d, (n, owner(n)))
    return base, dirs


def main() -> int:
    global VERSION_HASH
    VERSION_HASH = json.loads(VERSION.read_text(encoding="utf-8"))
    v = VERSION_HASH
    sk = [k for k in v if k.endswith(".sk")]
    skel = [k for k in v if k.endswith(".skel")]
    atlas = {k[:-6] for k in v if k.endswith(".atlas")}
    js = [k for k in v if k.endswith(".json")]
    # JSON 仅盘点“同名 .atlas 存在”或路径含 spine/skel 关键词的；其余 793 个 JSON 多为配置表
    json_cand = [k for k in js if k[:-5] in atlas or "spine" in k.lower()]
    items = [(k, "sk") for k in sk] + [(k, "skel") for k in skel] + [(k, "json") for k in json_cand]
    print(f"version.json: sk={len(sk)} skel={len(skel)} json候选={len(json_cand)}（json 总数 {len(js)}）")

    with cf.ThreadPoolExecutor(max_workers=8) as ex:
        results = list(ex.map(classify, items))
    base, dirs = build_js_usage()

    rows = []
    for path, typ, ver, ev in results:
        stem = path.rsplit("/", 1)[-1].rsplit(".", 1)[0]
        companions = []
        for ext_ in (".atlas", ".png"):
            if path.rsplit(".", 1)[0] + ext_ in v:
                companions.append(ext_[1:])
        if typ == "sk" and not companions and (path[:-3] + ".png") in v:
            companions.append("png")
        key = stem
        if key in base:
            line, cls = base[key]
            usage = f"{cls}（main.pretty.js:{line}）"
        else:
            # 未按文件名直接引用：用最长目录前缀定位
            best = None
            for d, (line, cls) in dirs.items():
                if path.startswith(d) and (best is None or len(d) > len(best[0])):
                    best = (d, line, cls)
            usage = (f"{best[2]}（目录 {best[0]} 首现 main.pretty.js:{best[1]}；文件名由运行期拼接）"
                     if best else "未在 main.pretty.js 中找到引用（TODO）")
        rows.append((path, typ, ver, "+".join(companions) or "none", usage, ev))

    with OUT_TSV.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t", lineterminator="\n")
        w.writerow(["path", "type", "format_version", "companion", "usage_scene", "evidence"])
        w.writerows(rows)
    cnt = Counter(r[1] for r in rows)
    vers = Counter((r[1], r[2]) for r in rows)
    print("类型统计:", dict(cnt))
    print("版本分布:", vers.most_common(12))
    print("写出", OUT_TSV, len(rows), "行")
    return 0


if __name__ == "__main__":
    sys.exit(main())
