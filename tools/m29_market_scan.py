#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""M29：扩展市场后台只读预分析管线（云电脑侧 / 每周定时任务）。

对候选仓库的最新 Release ZIP 仅用 HTTP Range 读取尾部 EOCD 与中央目录，
解析目录树生成可验证事实统计（market_manifest.json）；无 Release 或 Release
无打包 ZIP 的仓库解析 README 功能描述并标注「未提供打包内容统计」。

纪律：只读、不解包分发、不截取任何素材进分发物、不写主观评价。
"""

from __future__ import annotations

import argparse
import hashlib
import html
import json
import os
import re
import sys
import time
import urllib.error
import urllib.request
from datetime import datetime, timezone
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from m29_content_stats import build_extension_items, readme_summary  # noqa: E402
from m29_zip_range import RangeReader, decode_bytes, parse_central_dir, read_entry  # noqa: E402

ROOT = Path(__file__).resolve().parents[1]
CANDIDATES = ROOT / "tools" / "m29_candidates.json"
OUT_PRIMARY = ROOT / "public_packs" / "dist" / "mirror_l1" / "market_manifest.json"
OUT_SITE = ROOT / "m15_site" / "market_manifest.json"
UA = "geweisha-m29-market-scanner/1.0"
TOKEN = os.environ.get("GITHUB_TOKEN") or os.environ.get("GH_TOKEN") or ""


def http_get(url: str, timeout: int = 30, headers: dict | None = None) -> tuple[str, str]:
    h = {"User-Agent": UA}
    if TOKEN and "api.github.com" in url:
        h["Authorization"] = f"Bearer {TOKEN}"
    if headers:
        h.update(headers)
    req = urllib.request.Request(url, headers=h)
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.read().decode("utf-8", "replace"), r.geturl()


def api_json(path: str) -> dict | None:
    if not TOKEN:
        return None
    try:
        s, _ = http_get("https://api.github.com/" + path.lstrip("/"))
        d = json.loads(s)
        return d if isinstance(d, dict) else None
    except Exception:  # noqa: BLE001
        return None


def latest_release_html(repo: str) -> tuple[str | None, str | None]:
    """不依赖 API 限额：从 /releases/latest 的 302 Location 取 tag 与发布页。"""
    class NoRedirect(urllib.request.HTTPRedirectHandler):
        def redirect_request(self, req, fp, code, msg, headers, newurl):
            return None
    opener = urllib.request.build_opener(NoRedirect)
    try:
        opener.open(urllib.request.Request(
            f"https://github.com/{repo}/releases/latest", headers={"User-Agent": UA}
        ), timeout=25)
        return None, None
    except urllib.error.HTTPError as e:
        loc = e.headers.get("Location", "")
        m = re.search(r"/releases/tag/([^/?#]+)", loc)
        return (urllib.parse.unquote(m.group(1)) if m else None), loc


def expanded_assets(repo: str, tag: str) -> tuple[list[dict], str | None]:
    """解析 expanded_assets 页面里的下载直链、文件名与 sha256。"""
    url = f"https://github.com/{repo}/releases/expanded_assets/{tag}"
    try:
        page, _ = http_get(url, timeout=25)
    except Exception:  # noqa: BLE001
        return [], None
    assets = []
    for m in re.finditer(
        r'href="(/(?:[^"]+/releases/download/[^"]+))"[^>]*>.*?<span class="text-bold">([^<]+)</span>(.*?)(?=<li |</ul>)',
        page, re.S,
    ):
        href, name, rest = m.group(1), html.unescape(m.group(2).strip()), m.group(3)
        sha = re.search(r"sha256:([0-9a-f]{64})", rest)
        assets.append({
            "name": name,
            "url": "https://github.com" + href,
            "sha256": sha.group(1) if sha else None,
        })
    dt = re.search(r'datetime="(\d{4}-\d{2}-\d{2})', page)
    return assets, (dt.group(1) if dt else None)


def read_readme(repo: str) -> str:
    for branch in ("main", "master"):
        try:
            s, _ = http_get(f"https://raw.githubusercontent.com/{repo}/{branch}/README.md", timeout=20)
            if s and not s.startswith("404:"):
                return s
        except Exception:  # noqa: BLE001
            continue
    return ""


def pick_zip(assets: list[dict]) -> dict | None:
    """选定仓库 Release 的打包 ZIP：排除源码归档与精简变体，优先全量包。"""
    zips = [a for a in assets if a["name"].lower().endswith(".zip") and "/archive/" not in a["url"]]
    if not zips:
        return None
    lite = ("no-dynamics", "no-dynamic", "lite", "core", "minimal", "slim")
    full = [a for a in zips if not any(k in a["name"].lower() for k in lite)]
    pool = full or zips
    # 有 API size 时取最大；无 size 时按文件名长度与字典序稳定选择
    return max(pool, key=lambda a: (int(a.get("size") or 0), len(a["name"]), a["name"]))


def small_texts(reader: RangeReader, entries) -> dict[str, str]:
    """只读少量小文本条目用于解析名称/版本/依赖，总量上限 2 MB。"""
    wanted = {"info.json", "extension.js", "README.md", "package.json", "manifest.json"}
    got: dict[str, str] = {}
    budget = 2 * 1024 * 1024
    count = 0
    for e in entries:
        if e.is_dir:
            continue
        base = e.name.rsplit("/", 1)[-1]
        if base not in wanted:
            continue
        if count >= 40 or budget <= 0:
            break
        raw = read_entry(reader, e, max_uncomp=256 * 1024)
        count += 1
        if raw is None:
            continue
        budget -= len(raw)
        got[e.name] = decode_bytes(raw, e.flags)
    return got


def scan_repo(cand: dict, old: dict | None = None) -> dict:
    repo = cand["repo"]
    today = datetime.now(timezone.utc).strftime("%Y-%m-%d")
    item = {
        "id": repo,
        "name": cand.get("displayName") or repo.split("/")[-1],
        "category": cand.get("category") or "扩展",
        "summary": cand.get("summaryFallback") or "",
        "repoUrl": f"https://github.com/{repo}",
        "author": cand.get("author") or repo.split("/")[0],
        "license": cand.get("license") or "未标注",
        "stars": cand.get("stars"),
        "updatedAt": None,
        "scanDate": today,
        "releaseTag": None,
        "downloadUrl": None,
        "releaseBytes": None,
        "assetSha256": None,
        "hasStats": False,
        "statsStatus": "未提供打包内容统计",
        "factLine": "",
        "stats": None,
        "extensions": [],
        "hints": [],
        "rangeBytes": 0,
        "rangeRequests": 0,
        "skipped": False,
    }

    api_repo = api_json(f"repos/{repo}")
    if api_repo:
        item["stars"] = api_repo.get("stargazers_count", item["stars"])
        lic = api_repo.get("license") or {}
        if lic.get("spdx_id") and lic.get("spdx_id") != "NOASSERTION":
            item["license"] = lic["spdx_id"]
        if api_repo.get("pushed_at"):
            item["updatedAt"] = api_repo["pushed_at"][:10]

    api_rel = api_json(f"repos/{repo}/releases/latest")
    tag = None
    assets: list[dict] = []
    if api_rel and isinstance(api_rel.get("assets"), list):
        tag = api_rel.get("tag_name")
        item["updatedAt"] = (api_rel.get("published_at") or item["updatedAt"] or "")[:10] or None
        for a in api_rel["assets"]:
            assets.append({
                "name": a["name"],
                "url": a["browser_download_url"],
                "sha256": None,
                "size": a.get("size"),
            })
    else:
        tag, _ = latest_release_html(repo)
        if tag:
            assets, dt = expanded_assets(repo, tag)
            if dt and not item["updatedAt"]:
                item["updatedAt"] = dt

    if not tag or not assets:
        readme = read_readme(repo)
        item["summary"] = readme_summary(readme) if readme else item["summary"]
        item["statsStatus"] = "未提供打包内容统计"
        item["hints"] = ["该仓库无打包 Release ZIP，仅提供源码仓 README 摘要"]
        item["skipped"] = bool(old and old.get("releaseTag") is None and old.get("summary") == item["summary"])
        return item

    asset = pick_zip(assets)
    if not asset:
        readme = read_readme(repo)
        item["releaseTag"] = tag
        item["summary"] = readme_summary(readme) if readme else item["summary"]
        item["statsStatus"] = "未提供打包内容统计"
        item["hints"] = ["最新 Release 未提供 ZIP 打包产物，仅提供源码仓 README 摘要"]
        return item

    item["releaseTag"] = tag
    item["downloadUrl"] = asset["url"]
    item["assetSha256"] = asset.get("sha256")
    fingerprint = f"{tag}|{asset['name']}|{asset.get('sha256') or asset.get('size') or ''}"
    if old and old.get("cacheKey") == fingerprint and old.get("hasStats"):
        item.update({
            "hasStats": True,
            "statsStatus": old["statsStatus"],
            "factLine": old["factLine"],
            "summary": old.get("summary") or item["summary"],
            "stats": old.get("stats"),
            "extensions": old.get("extensions") or [],
            "hints": old.get("hints") or [],
            "releaseBytes": old.get("releaseBytes"),
            "scanDate": old.get("scanDate") or today,
            "rangeBytes": 0,
            "rangeRequests": 0,
            "skipped": True,
            "cacheKey": fingerprint,
        })
        return item

    reader = RangeReader(asset["url"])
    entries, meta = parse_central_dir(reader)
    texts = small_texts(reader, entries)
    item["releaseBytes"] = meta["archive_size"] or asset.get("size")
    item["rangeBytes"] = reader.bytes_read
    item["rangeRequests"] = reader.fetches

    rows = [(e.name, e.uncomp) for e in entries if not e.is_dir]
    exts = build_extension_items(rows, repo, item["name"], texts)
    main = exts[0] if exts else None
    info = {}
    for k, v in texts.items():
        if k.endswith("info.json"):
            try:
                info = json.loads(v)
                if isinstance(info, dict) and info.get("name"):
                    break
            except Exception:  # noqa: BLE001
                continue
    if info.get("version"):
        item["releaseVersion"] = str(info["version"])
    if main:
        item["stats"] = main
        item["extensions"] = exts
        item["hasStats"] = True
        item["statsStatus"] = "已统计"
        if not item["summary"] or item["summary"].startswith("无名杀扩展"):
            item["summary"] = readme_summary(texts.get("README.md") or read_readme(repo))
        item["factLine"] = f"统计基于仓库 Release 包（{item['updatedAt'] or today}），以实际包内容为准"
        hints = []
        if main.get("nonameVersion") and main["nonameVersion"] != "包元数据未声明":
            hints.append(f"包元数据声明适配无名杀版本：{main['nonameVersion']}")
        if main.get("dependenciesNote"):
            hints.append("扩展依赖：" + main["dependenciesNote"])
        mb = main["bytes"] / (1024 * 1024)
        if mb >= 100:
            hints.append(f"解压后约 {mb:.1f} MB，下载与导入耗时较长")
        if main["skeletonAnimations"]["pairedSets"] >= 50:
            hints.append(
                f"含 {main['skeletonAnimations']['pairedSets']} 套骨骼动画与 {main['voices']} 条音频，对低配设备内存有压力"
            )
        item["hints"] = hints
    else:
        item["hints"] = ["中央目录未解析到可统计扩展条目"]
    item["cacheKey"] = fingerprint
    return item


def main() -> int:
    ap = argparse.ArgumentParser(description="M29 扩展市场后台只读预分析")
    ap.add_argument("--repo", help="只扫描单个仓库 owner/repo")
    ap.add_argument("--all", action="store_true", help="扫描候选清单全部仓库")
    ap.add_argument("--out", default=str(OUT_PRIMARY), help="输出 JSON 路径")
    ap.add_argument("--publish", action="store_true", help="同时写入官网静态目录")
    ap.add_argument("--no-skip", action="store_true", help="忽略缓存强制重扫")
    args = ap.parse_args()

    cands = json.loads(CANDIDATES.read_text(encoding="utf-8"))["items"]
    if args.repo:
        cands = [c for c in cands if c["repo"] == args.repo] or [{"repo": args.repo}]
    elif not args.all:
        cands = [c for c in cands if c["repo"] == "zziyoo/decadeUI"]

    out_path = Path(args.out)
    old_items = {}
    if out_path.exists() and not args.no_skip:
        try:
            old = json.loads(out_path.read_text(encoding="utf-8"))
            old_items = {i["id"]: i for i in old.get("items", [])}
        except Exception:  # noqa: BLE001
            pass

    items = []
    for idx, c in enumerate(cands, 1):
        t0 = time.time()
        try:
            it = scan_repo(c, None if args.no_skip else old_items.get(c["repo"]))
            items.append(it)
            print(
                f"[{idx}/{len(cands)}] {it['id']} tag={it['releaseTag']} stats={it['hasStats']} "
                f"skip={it['skipped']} range={it['rangeBytes']}B/{it['rangeRequests']}req "
                f"{time.time() - t0:.1f}s",
                flush=True,
            )
        except Exception as e:  # noqa: BLE001
            print(f"[{idx}/{len(cands)}] {c['repo']} ERROR: {e}", file=sys.stderr, flush=True)
            items.append({**c, "id": c["repo"], "hasStats": False, "statsStatus": f"分析失败：{e}", "skipped": False})

    ver_src = "|".join(f"{i.get('id')}:{i.get('cacheKey') or i.get('summary')}" for i in items)
    manifest = {
        "schemaVersion": 1,
        "manifestVersion": hashlib.sha256(ver_src.encode("utf-8")).hexdigest()[:12],
        "generatedAt": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "cacheTtlMinutes": 30,
        "note": "只读分析上游仓库 Release 包中央目录，不分发素材；统计仅含可验证文件事实",
        "factLineTemplate": "统计基于仓库 Release 包（日期），以实际包内容为准",
        "items": [{k: v for k, v in i.items() if not k.startswith("_")} for i in items],
    }
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    if args.publish:
        OUT_SITE.parent.mkdir(parents=True, exist_ok=True)
        OUT_SITE.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"WROTE {out_path} version={manifest['manifestVersion']} items={len(items)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
