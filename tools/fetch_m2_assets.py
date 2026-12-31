#!/usr/bin/env python3
"""M2 B1-B5 资源拉取与 CRC32/SHA-256 校验工具（M2.5 持久可移植版）。

口径说明：
1. 冻结基线：本地 work/m0/version.json（47,512 条）→ in-version union 31,054 + 1 个未登记钉死图集 = 31,055 行。
2. 线上漂移口径：--version-json 指向线上最新 version.json（47,515 条）时，B1-B5 union 31,057 + 1 钉死 = 31,058 行。
3. 上游过期哈希覆盖：version.json 中 general/head/544303.png 期望 5be092d7，但官方 CDN 固定返回 783c922e。
   默认用 work/m2_data/upstream_hash_overrides.json 的显式 SHA-256/CRC32 钉死覆盖（绝不改 version.json）；
   --strict-version-json 关闭覆盖，纯按 version.json 校验并如实返回非零退出码。
4. --dry-run 完全只读（不落盘、不覆写冻结 TSV/JSON 清单）；--verify-only 只读本地文件并写校验报告 JSON。
"""
import argparse
import csv
import hashlib
import json
import os
import shutil
import subprocess
import time
import urllib.request
import zlib
from collections import Counter
from concurrent.futures import ThreadPoolExecutor, as_completed
from pathlib import Path

CDN_BASE = "https://web.sanguosha.com/10/pc/"
REFERER = "https://web.sanguosha.com/10/pc/"
ROOT = Path(os.environ.get("M2_WORKSPACE_ROOT", str(Path(__file__).resolve().parents[1]))).resolve()
DEST_ROOT = Path(os.environ.get("M2_ASSET_ROOT", str(ROOT / "assets_m2")))
SK_CACHE = Path(os.environ.get("M2_SK_CACHE", str(ROOT / "assets_sk")))
WORK_DIR = Path(os.environ.get("M2_WORK_DIR", str(ROOT / "work/m2_data")))

EXPECTED_IN_VERSION_UNION = 31054
EXPECTED_TOTAL_WITH_PINNED = 31055

PINNED_EXTRA = [
    {
        "version_key": "res/assets/newStyleWindow/generalSkin/generalSkinImage.png",
        "url": CDN_BASE + "res/assets/newStyleWindow/generalSkin/generalSkinImage.png",
        "expected_crc32": "c1b5a877",
        "expected_size": 663094,
        "expected_sha256": "8cc7cdc80b390ca5c921f3ddc4d823c3f757f7f666f5e4940044a321d18d07d9",
        "hash_source": "pinned_official_cdn_unmanifested",
        "tags": "B1",
    }
]


def default_version_json():
    p = ROOT / "work/m0/version.json"
    return p if p.is_file() else ROOT / "data/version.json"


def default_res_json():
    return ROOT / "work/m0/default.res.json"


def load_json(p):
    with open(p, "r", encoding="utf-8") as f:
        return json.load(f)


def crc32_hex_bytes(b):
    return f"{zlib.crc32(b) & 0xffffffff:08x}"


def file_crc32(path):
    h = 0
    with open(path, "rb") as f:
        while True:
            chunk = f.read(1024 * 1024)
            if not chunk:
                break
            h = zlib.crc32(chunk, h)
    return f"{h & 0xffffffff:08x}"


def file_sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        while True:
            chunk = f.read(1024 * 1024)
            if not chunk:
                break
            h.update(chunk)
    return h.hexdigest()


def expected_crc_norm(raw_hex):
    return f"{int(raw_hex, 16):08x}"


def target_path(key):
    return DEST_ROOT / key


def load_overrides():
    p = WORK_DIR / "upstream_hash_overrides.json"
    if not p.is_file():
        return {}
    data = load_json(p)
    return data.get("overrides", {})


def build_manifest(version_json_path=None, strict_version_json=False, expect_frozen_count=True):
    ver_path = Path(version_json_path) if version_json_path else default_version_json()
    v = load_json(ver_path)
    cfg = load_json(default_res_json())
    rmap = {r["name"]: r for r in cfg["resources"]}
    gmap = {g["name"]: g for g in cfg["groups"]}

    tags = {k: set() for k in v}
    group_names = [
        "NSGeneralWindow", "NSGeneralSkinWindow", "NSGeneralSkinInfo",
        "generalSkinCollect", "newStyleUserSetting",
    ]
    for gn in group_names:
        g = gmap.get(gn)
        assert g is not None, f"group missing in default.res.json: {gn}"
        for raw_k in [s.strip() for s in g.get("keys", "").split(",") if s.strip()]:
            r = rmap.get(raw_k) or rmap.get(raw_k + "_atlas")
            assert r is not None, f"unresolved group key: {gn} -> {raw_k}"
            vk = "res/" + r["url"]
            if vk in v:
                tags[vk].add("B1")
            if vk.endswith(".atlas"):
                png = vk[:-len(".atlas")] + ".png"
                if png in v:
                    tags[png].add("B1")
            if vk.endswith(".sk"):
                for ext in (".png", ".atlas"):
                    cand = vk[:-len(".sk")] + ext
                    if cand in v:
                        tags[cand].add("B1")

    prefix_map = {
        "B2": ["res/assets/runtime/window/skinCollect/", "res/assets/animate/generalSkin/", "res/assets/animate/generalWindow/"],
        "B3": ["res/assets/runtime/general/head/", "res/assets/runtime/general/window/", "res/assets/runtime/general/big/static/", "res/assets/runtime/general/seat/static/"],
        "B4": ["res/assets/runtime/general/big/dynamic/"],
        "B5": ["res/assets/runtime/voice/skin/", "res/assets/runtime/voice/skinDescAudio/"],
    }
    for tag, prefixes in prefix_map.items():
        for k in v:
            if any(k.startswith(p) for p in prefixes):
                tags[k].add(tag)

    rows = []
    in_ver_set = set()
    for k in sorted(v):
        if not tags[k]:
            continue
        in_ver_set.add(k)
        vh = v[k]
        rows.append({
            "version_key": k, "url": CDN_BASE + k + "?v=" + vh, "fallback_url": CDN_BASE + k,
            "expected_crc32": expected_crc_norm(vh), "expected_size": 0, "expected_sha256": "",
            "hash_source": "version.json", "version_json_crc32": expected_crc_norm(vh),
            "tags": "|".join(sorted(tags[k])),
        })

    for extra in PINNED_EXTRA:
        assert extra["version_key"] not in in_ver_set, "pinned extra unexpectedly appeared in version.json"
        row = dict(extra)
        row["fallback_url"] = row["url"]
        row["version_json_crc32"] = ""
        rows.append(row)

    override_meta = {}
    if not strict_version_json:
        ov = load_overrides()
        for r in rows:
            o = ov.get(r["version_key"])
            if o:
                r["expected_crc32"] = o["expected_crc32"]
                r["expected_size"] = int(o["expected_size"])
                r["expected_sha256"] = o["expected_sha256"]
                r["hash_source"] = o["hash_source"]
                override_meta[r["version_key"]] = {
                    "version_json_expected_crc32": r["version_json_crc32"],
                    "override_crc32": o["expected_crc32"],
                    "override_sha256": o["expected_sha256"],
                }

    rows.sort(key=lambda r: r["version_key"])
    if expect_frozen_count:
        assert len(in_ver_set) == EXPECTED_IN_VERSION_UNION, (
            f"in-version union drift: {len(in_ver_set)} != {EXPECTED_IN_VERSION_UNION}"
        )
        assert len(rows) == EXPECTED_TOTAL_WITH_PINNED, (
            f"total manifest drift: {len(rows)} != {EXPECTED_TOTAL_WITH_PINNED}"
        )
    return rows, {
        "version_json_path": str(ver_path),
        "version_json_entries": len(v),
        "in_version_union_files": len(in_ver_set),
        "total_manifest_files": len(rows),
        "expect_frozen_count": expect_frozen_count,
        "strict_version_json": strict_version_json,
        "overrides_applied": override_meta,
    }


def write_manifest_files(rows, manifest_tsv_name="m2_download_manifest.tsv"):
    WORK_DIR.mkdir(parents=True, exist_ok=True)
    mpath = WORK_DIR / manifest_tsv_name
    cols = ["version_key", "url", "expected_crc32", "expected_size", "expected_sha256", "hash_source", "tags"]
    with open(mpath, "w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=cols, delimiter="\t", extrasaction="ignore")
        w.writeheader()
        w.writerows(rows)

    subset_counts = {t: sum(1 for r in rows if t in r["tags"].split("|")) for t in ("B1", "B2", "B3", "B4", "B5")}
    subset_counts["B1_version_manifest_only"] = sum(
        1 for r in rows if r["hash_source"] == "version.json" and "B1" in r["tags"].split("|")
    )
    plan = {
        "total_manifest_unique_files": len(rows),
        "subset_counts_tag_membership_overlapping": subset_counts,
        "local_assets_sk_cache_intersection": sum(1 for r in rows if (SK_CACHE / r["version_key"]).is_file()),
        "dest_root": str(DEST_ROOT),
        "manifest_tsv": str(mpath),
    }
    plan_name = "m2_manifest_plan.json" if manifest_tsv_name == "m2_download_manifest.tsv" else manifest_tsv_name.replace(".tsv", "_plan.json")
    with open(WORK_DIR / plan_name, "w", encoding="utf-8") as f:
        json.dump(plan, f, ensure_ascii=False, indent=2)
    return plan


def body_verified(body, row, headers):
    if not body:
        return False, "empty body"
    clen = headers.get("Content-Length") if headers else None
    if clen is not None and clen.isdigit() and int(clen) != len(body):
        return False, f"Content-Length {clen} != actual {len(body)}"
    if crc32_hex_bytes(body) != row["expected_crc32"]:
        return False, f"crc32 mismatch got {crc32_hex_bytes(body)} expected {row['expected_crc32']}"
    if row.get("expected_size") and len(body) != int(row["expected_size"]):
        return False, f"size mismatch got {len(body)} expected {row['expected_size']}"
    if row.get("expected_sha256"):
        got_sha = hashlib.sha256(body).hexdigest()
        if got_sha != row["expected_sha256"]:
            return False, f"sha256 mismatch got {got_sha} expected {row['expected_sha256']}"
    return True, ""


def process_one(row):
    key = row["version_key"]
    dst = target_path(key)
    dst.parent.mkdir(parents=True, exist_ok=True)

    if dst.is_file() and file_crc32(dst) == row["expected_crc32"]:
        if not row.get("expected_size") or dst.stat().st_size == int(row["expected_size"]):
            if not row.get("expected_sha256") or file_sha256(dst) == row["expected_sha256"]:
                return key, "reused_existing", "", dst.stat().st_size

    src_sk = SK_CACHE / key
    if src_sk.is_file() and file_crc32(src_sk) == row["expected_crc32"]:
        tmp_copy = dst.with_name(dst.name + ".copytmp." + str(os.getpid()))
        try:
            shutil.copy2(src_sk, tmp_copy)
            os.replace(tmp_copy, dst)
            if file_crc32(dst) == row["expected_crc32"]:
                return key, "reused_assets_sk", "", dst.stat().st_size
        finally:
            if tmp_copy.exists():
                tmp_copy.unlink()

    last_err = ""
    for attempt in range(5):
        url = row["url"] if attempt % 2 == 0 else row.get("fallback_url", row["url"])
        try:
            req = urllib.request.Request(url, headers={"Referer": REFERER})
            with urllib.request.urlopen(req, timeout=90) as resp:
                status = resp.getcode()
                headers = dict(resp.headers.items())
                body = resp.read()
            if status != 200:
                last_err = f"http status {status}"
            else:
                ok, why = body_verified(body, row, headers)
                if ok:
                    part = dst.with_name(dst.name + ".part")
                    with open(part, "wb") as f:
                        f.write(body)
                    os.replace(part, dst)
                    return key, "downloaded", "", len(body)
                last_err = why
        except Exception as exc:
            last_err = repr(exc)
        time.sleep(2 ** attempt)

    part = dst.with_name(dst.name + ".part")
    if part.exists():
        try:
            part.unlink()
        except OSError:
            pass
    return key, "failed", last_err, 0


def run_downloads(rows, workers):
    DEST_ROOT.mkdir(parents=True, exist_ok=True)
    free_b = shutil.disk_usage(str(DEST_ROOT)).free
    print(f"[preflight] disk free bytes = {free_b:,} ({free_b / 1024**3:.2f} GiB)", flush=True)
    if free_b < 15 * 1024 ** 3:
        raise SystemExit("可用磁盘空间低于 15 GiB 安全线，停止拉取。")
    t0 = time.time()
    status_rows = []
    counts = Counter()
    with ThreadPoolExecutor(max_workers=workers) as ex:
        futs = {ex.submit(process_one, r): r for r in rows}
        for i, fut in enumerate(as_completed(futs), 1):
            key, st, err, nbytes = fut.result()
            counts[st] += 1
            status_rows.append({"version_key": key, "status": st, "bytes": nbytes, "error": err})
            if i % 500 == 0 or i == len(rows):
                print(f"[progress] {i}/{len(rows)} counts={dict(counts)} elapsed={time.time() - t0:.1f}s", flush=True)
    items_name = "m2_download_items.tsv" if len(rows) == EXPECTED_TOTAL_WITH_PINNED else "m2_online_download_items.tsv"
    with open(WORK_DIR / items_name, "w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=["version_key", "status", "bytes", "error"], delimiter="\t")
        w.writeheader()
        w.writerows(sorted(status_rows, key=lambda r: r["version_key"]))
    return dict(counts)


def compute_disk_stats(keys, sha_keys):
    """单遍真实读盘：按目录局部性顺序排序，4MB 流式计算 CRC32，必要时同遍流式计算 SHA-256。"""
    stats = {}
    keys_sorted = sorted(keys, key=lambda s: (os.path.dirname(s), os.path.basename(s)))
    t0 = time.time()
    for i, k in enumerate(keys_sorted, 1):
        p = target_path(k)
        present = p.is_file()
        size = p.stat().st_size if present else 0
        crc = ""
        sha = None
        if present:
            need_sha = k in sha_keys
            h = hashlib.sha256() if need_sha else None
            hcrc = 0
            with open(p, "rb") as f:
                while True:
                    chunk = f.read(4 * 1024 * 1024)
                    if not chunk:
                        break
                    hcrc = zlib.crc32(chunk, hcrc)
                    if h is not None:
                        h.update(chunk)
            crc = f"{hcrc & 0xffffffff:08x}"
            if need_sha:
                sha = h.hexdigest()
        stats[k] = (present, size, crc, sha)
        if i % 2000 == 0 or i == len(keys_sorted):
            print(f"[verify-read] {i}/{len(keys_sorted)} files, elapsed={time.time() - t0:.1f}s", flush=True)
    return stats


def verify_all(rows, report_path, manifest_meta, disk_stats=None):
    per_file = {}
    crc_map = {}
    actual_present = total_bytes = crc_passed = missing_count = crc_failed_count = 0
    for r in rows:
        k = r["version_key"]
        if disk_stats is not None:
            present, size, got_crc, got_sha = disk_stats[k]
        else:
            p = target_path(k)
            present = p.is_file()
            size = p.stat().st_size if present else 0
            got_crc = file_crc32(p) if present else ""
            got_sha = file_sha256(p) if (present and r.get("expected_sha256")) else None
        ok = False
        if present:
            actual_present += 1
            total_bytes += size
            ok = got_crc == r["expected_crc32"]
            if row_has_size(r) and size != int(r["expected_size"]):
                ok = False
            if ok and r.get("expected_sha256"):
                ok = (got_sha if got_sha is not None else file_sha256(target_path(k))) == r["expected_sha256"]
        if not present:
            missing_count += 1
        elif ok:
            crc_passed += 1
        else:
            crc_failed_count += 1
        per_file[k] = (present, ok, size)
        crc_map[k] = got_crc

    atlas_companion_missing = []
    ui_atlases = sorted({r["version_key"] for r in rows if r["version_key"].endswith(".atlas") and "B1" in r["tags"].split("|")})
    for ak in ui_atlases:
        ap = target_path(ak)
        if not ap.is_file():
            continue
        try:
            obj = json.loads(ap.read_text(encoding="utf-8"))
        except Exception:
            continue
        imgs = (obj.get("meta") or {}).get("image", [])
        if isinstance(imgs, str):
            imgs = [imgs]
        for im in imgs:
            comp_key = ak.rsplit("/", 1)[0] + "/" + im
            if not target_path(comp_key).is_file():
                atlas_companion_missing.append({"atlas": ak, "missing_companion_key": comp_key})

    subset_stats = {}
    for t in ("B1", "B2", "B3", "B4", "B5"):
        sub = [r for r in rows if t in r["tags"].split("|")]
        subset_stats[t] = {
            "scope_total_files": len(sub),
            "actual_files": sum(1 for r in sub if per_file[r["version_key"]][0]),
            "crc_passed": sum(1 for r in sub if per_file[r["version_key"]][1]),
            "missing_count": sum(1 for r in sub if not per_file[r["version_key"]][0]),
            "crc_failed_count": sum(1 for r in sub if per_file[r["version_key"]][0] and not per_file[r["version_key"]][1]),
        }

    strict_failed = []
    for r in rows:
        vkey = r.get("version_json_crc32", "")
        if vkey and per_file[r["version_key"]][0] and crc_map[r["version_key"]] != vkey:
            strict_failed.append({"version_key": r["version_key"], "version_json_crc32": vkey,
                                  "actual_crc32": crc_map[r["version_key"]]})

    ok_all = (
        actual_present == len(rows) and crc_passed == len(rows)
        and missing_count == 0 and crc_failed_count == 0 and len(atlas_companion_missing) == 0
    )
    report = {
        "PASS": ok_all,
        "total_manifest_files": len(rows),
        "actual_files": actual_present,
        "total_bytes": total_bytes,
        "crc_passed": crc_passed,
        "missing_count": missing_count,
        "crc_failed_count": crc_failed_count,
        "atlas_companion_missing": atlas_companion_missing,
        "hash_source_counts": dict(Counter(r["hash_source"] for r in rows)),
        "manifest_unmanifested_or_overridden_files": [r["version_key"] for r in rows if r["hash_source"] != "version.json"],
        "strict_version_json_comparison": {
            "would_pass_all_version_json_crc": len(strict_failed) == 0,
            "version_json_mismatched_rows_count": len(strict_failed),
            "mismatches": strict_failed[:10],
            "note": "默认 PASS 使用显式官方 CDN 当前字节覆盖；strict_version_json 关闭覆盖后如实失败。",
        },
        "manifest_meta": manifest_meta,
        "subset_stats_overlapping_tags": subset_stats,
        "dest_root": str(DEST_ROOT),
    }
    report_path.parent.mkdir(parents=True, exist_ok=True)
    with open(report_path, "w", encoding="utf-8") as f:
        json.dump(report, f, ensure_ascii=False, indent=2)
    return report


def row_has_size(r):
    return bool(r.get("expected_size"))


def print_report_brief(rep):
    print("==================== M2 RESOURCE VERIFICATION ====================")
    print(f"总清单文件数                   : {rep['total_manifest_files']:,}")
    print(f"实际文件数 (actual_files)      : {rep['actual_files']:,}")
    print(f"总字节数 (total_bytes)         : {rep['total_bytes']:,} B ({rep['total_bytes'] / 1024**2:.2f} MiB)")
    print(f"校验通过数 (crc_passed)        : {rep['crc_passed']:,}")
    print(f"缺失数   (missing_count)       : {rep['missing_count']:,}")
    print(f"哈希不匹配数 (crc_failed_count): {rep['crc_failed_count']:,}")
    print(f"UI图集缺配套贴图数             : {len(rep['atlas_companion_missing']):,}")
    print(f"hash_source 分布               : {rep['hash_source_counts']}")
    print(f"PASS = {rep['PASS']}")


def main():
    ap = argparse.ArgumentParser(description="M2 B1-B5 asset fetch & CRC32 verifier (portable, M2.5).")
    g = ap.add_mutually_exclusive_group()
    g.add_argument("--dry-run", action="store_true", help="只读构建清单并检查口径；不写任何文件、不联网")
    g.add_argument("--verify-only", action="store_true", help="只校验本地文件并写报告 JSON；不联网、不改冻结清单 TSV")
    g.add_argument("--verify-all-modes", action="store_true", help="单遍读盘同时产出冻结默认、线上31,058、严格version.json三份报告并自检")
    ap.add_argument("--online-version-json", default=None, help="--verify-all-modes 使用的线上 version.json 快照路径")
    ap.add_argument("--version-json", default=None, help="自定义 version.json（如线上最新清单，用于 31,058 漂移口径校验）")
    ap.add_argument("--strict-version-json", action="store_true", help="禁用上游哈希覆盖，严格按 version.json 校验（会如实报 544303 失败并退出 2）")
    ap.add_argument("--report", default=None, help="自定义校验报告输出路径（仅 --verify-only / 下载模式写报告）")
    ap.add_argument("--workers", type=int, default=10)
    args = ap.parse_args()

    if args.verify_all_modes:
        online_v = args.online_version_json or str(WORK_DIR / "online_version_47515.json")
        rows_def, meta_def = build_manifest(None, False, True)
        rows_str, meta_str = build_manifest(None, True, True)
        rows_onl, meta_onl = build_manifest(online_v, False, False)
        union_keys = {r["version_key"] for r in rows_def} | {r["version_key"] for r in rows_onl}
        sha_keys = {r["version_key"] for r in rows_def + rows_onl if r.get("expected_sha256")}
        print(f"[verify-all-modes] 单遍读盘校验并集 {len(union_keys)} 个路径（冻结31,055 / 线上{len(rows_onl):,} / 严格同冻结31,055）", flush=True)
        stats = compute_disk_stats(union_keys, sha_keys)
        rep_def = verify_all(rows_def, WORK_DIR / "m2_download_report.json", meta_def, stats)
        rep_onl = verify_all(rows_onl, WORK_DIR / "m2_online_download_report.json", meta_onl, stats)
        rep_str = verify_all(rows_str, WORK_DIR / "m2_strict_version_json_report.json", meta_str, stats)
        print("\n--- 冻结默认（显式覆盖） ---"); print_report_brief(rep_def)
        print("\n--- 线上 31,058 口径（显式覆盖） ---"); print_report_brief(rep_onl)
        print("\n--- 严格 version.json（无覆盖，预期因 544303 失败） ---"); print_report_brief(rep_str)
        self_check_ok = (
            rep_def["PASS"] and rep_onl["PASS"] and not rep_str["PASS"]
            and rep_str["missing_count"] == 0 and rep_str["crc_failed_count"] == 1
            and len(rep_str["strict_version_json_comparison"]["mismatches"]) == 1
        )
        print(f"\n三口径自检符合预期 = {self_check_ok}（默认 PASS、线上 PASS、严格因且仅因 544303 失败）")
        if not self_check_ok:
            raise SystemExit(2)
        return

    is_default_frozen = args.version_json is None
    rows, meta = build_manifest(
        version_json_path=args.version_json,
        strict_version_json=args.strict_version_json,
        expect_frozen_count=is_default_frozen,
    )
    plan_preview = {
        "total_manifest_unique_files": len(rows),
        "subset_counts_tag_membership_overlapping": {
            t: sum(1 for r in rows if t in r["tags"].split("|")) for t in ("B1", "B2", "B3", "B4", "B5")
        },
        "manifest_meta": meta,
        "dest_root": str(DEST_ROOT),
        "dry_run_writes_nothing": True,
    }

    if args.dry_run:
        print(json.dumps(plan_preview, ensure_ascii=False, indent=2))
        print("DRY-RUN PASS: manifest built read-only, zero files written, zero files downloaded.")
        return

    if not args.verify_only:
        tsv_name = "m2_download_manifest.tsv" if is_default_frozen and not args.strict_version_json else "m2_active_manifest.tsv"
        write_manifest_files(rows, tsv_name)
        run_downloads(rows, max(1, min(args.workers, 32)))

    if args.report:
        rep_path = Path(args.report)
    elif not is_default_frozen:
        rep_path = WORK_DIR / ("m2_strict_version_json_report.json" if args.strict_version_json else "m2_online_download_report.json")
    else:
        rep_path = WORK_DIR / ("m2_strict_version_json_report.json" if args.strict_version_json else "m2_download_report.json")
    rep = verify_all(rows, rep_path, meta)
    print_report_brief(rep)
    print(f"报告路径: {rep_path}")
    if not rep["PASS"]:
        raise SystemExit(2)


if __name__ == "__main__":
    main()
