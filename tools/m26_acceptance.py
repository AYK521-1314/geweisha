#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""M26 一键导入器验收链路（真实夜雨四件套 / 构造样本）。

用法（执行端在服务器上拿到夜雨四件套后直接跑）：
  python3 tools/m26_acceptance.py --real \
      --apk /path/夜雨懒人包.apk \
      --zip /path/30G手杀懒人包.zip \
      --update /path/更新包.zip \
      --data "/path/无名杀 - 数据 - by夜雨触花开"

不带 --real 时，使用构造样本跑通同一条 Java CLI 链路（探测→预设解码→安装→合入→启用→零残留），
并如实标注 REPORT_MODE=synthetic，绝不冒充实体包或真机验收。
"""
import argparse
import base64
import hashlib
import json
import os
import subprocess
import sys
import time
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CORE_CLASSES = ROOT / "src/core/build/classes/java/main"
TMP = Path("/root/.codebuddy/artifact/2f8a7d30-9c21-4f0b-1dac-207517528000/m26/acceptance")


def cli(*args):
    cmd = ["java", "-cp", str(CORE_CLASSES), "com.sgsreplica.core.extslot.M26Cli", *map(str, args)]
    t0 = time.monotonic()
    p = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace")
    dt = round(time.monotonic() - t0, 3)
    out = p.stdout.strip()
    try:
        data = json.loads(out)
    except Exception:
        raise RuntimeError(f"M26Cli 输出非 JSON (rc={p.returncode}): {out[:400]} {p.stderr[:400]}")
    data["_elapsed_s"] = dt
    if not data.get("ok"):
        raise RuntimeError(f"M26Cli 失败: {data.get('error')}")
    return data


def make_preset():
    obj = {
        "noname_inited": "1",
        "noname_0.9_key": "synthetic-device-key",
        "noname_0.9_extensions": '["手杀ui","十周年UI","皮肤切换"]',
        "noname_0.9_keybind_skill_1": "q",
        "noname_0.9_keybind_skill_2": "w",
        "noname_0.9_hotkey_confirm": "Space",
        "noname_0.9_start_screen": "identity",
        "noname_0.9_theme_ui": "手杀样式",
    }
    return base64.b64encode(json.dumps(obj, ensure_ascii=False).encode("utf-8"))


def put_stored(zos, name, data):
    zi = zipfile.ZipInfo(name)
    zi.compress_type = zipfile.ZIP_STORED
    zi.CRC = 0
    zos.writestr(zi, data)


def build_fixtures(base):
    base.mkdir(parents=True, exist_ok=True)
    preset = make_preset()
    data_file = base / "无名杀 - 数据 - by夜雨触花开"
    data_file.write_bytes(preset)
    inner = base / "noname-decade.zip"
    with zipfile.ZipFile(inner, "w") as z:
        put_stored(z, "无名杀 - 数据 - by夜雨触花开", preset)
        put_stored(z, "extension/手杀ui/extension.js", b"game.import('extension',()=>{})")
        put_stored(z, "extension/手杀ui/image/a.png", b"PNG" + b"\0" * 256)
        put_stored(z, "game/noname.js", b"body-should-be-skipped")
    apk = base / "yeyu-lazy-3.9G-style.apk"
    with zipfile.ZipFile(apk, "w") as z:
        put_stored(z, "AndroidManifest.xml", b"<manifest/>")
        put_stored(z, "assets/noname-decade.zip", inner.read_bytes())
    bigzip = base / "30G-style.zip"
    with zipfile.ZipFile(bigzip, "w", allowZip64=True) as z:
        z.writestr("30G手杀懒人包/extension/手杀ui/extension.js", b"game.import('extension',()=>{})")
        z.writestr("30G手杀懒人包/extension/皮肤切换/extension.js", b"game.import('extension',()=>{})")
        z.writestr("game/noname.js", b"body-should-be-skipped")
    upd = base / "update-3.05G-style.zip"
    with zipfile.ZipFile(upd, "w", allowZip64=True) as z:
        z.writestr("extension/手杀ui/extension.js", b"game.import('extension',()=>{})")
    return {"apk": apk, "zip": bigzip, "update": upd, "data": data_file}


def check_install(root, expect_ui="手杀ui"):
    ext = root / "extension"
    leftovers = [p.name for p in ext.iterdir() if p.name.startswith(".tmp_")] if ext.exists() else []
    cfg = root / "lib.config"
    enabled = root / "lib.config.extensions"
    cfg_text = cfg.read_text(encoding="utf-8") if cfg.exists() else ""
    enabled_text = enabled.read_text(encoding="utf-8") if enabled.exists() else ""
    return {
        "tmp_residue": leftovers,
        "lib_config_exists": cfg.exists(),
        "keybind_in_lib_config": "noname_0.9_keybind_skill_1" in cfg_text,
        "ui_enabled": expect_ui in enabled_text,
        "body_dir_absent": not (ext / "game").exists(),
    }


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--real", action="store_true", help="使用真实夜雨四件套")
    ap.add_argument("--apk")
    ap.add_argument("--zip")
    ap.add_argument("--update")
    ap.add_argument("--data")
    ap.add_argument("--out", default=str(TMP / "m26_report.json"))
    ap.add_argument("--work", default=str(TMP / "workspace"))
    ap.add_argument("--smoke-zip", help="可选：真实多 GB ZIP64 包，额外做中央目录探测与单 UI 扩展流式安装冒烟")
    args = ap.parse_args()

    if not CORE_CLASSES.is_dir():
        print("需要先编译 core：cd src/android-build && ../gradlew :core:compileJava", file=sys.stderr)
        return 2

    work = Path(args.work)
    work.mkdir(parents=True, exist_ok=True)
    if args.real:
        missing = [k for k in ("apk", "zip", "update", "data") if not getattr(args, k)]
        if missing:
            ap.error("--real 需要 --apk --zip --update --data 四件套路径")
        src = {k: Path(getattr(args, k)) for k in ("apk", "zip", "update", "data")}
        for k, p in src.items():
            if not p.is_file():
                ap.error(f"{k} 文件不存在：{p}")
        mode = "real"
    else:
        src = build_fixtures(TMP / "fixtures")
        mode = "synthetic"
        print("[M26] 未传 --real：使用构造样本跑同一条 Java CLI 链路（非实体包验收）")

    report = {"mode": mode, "checks": {}, "sources": {k: {"path": str(v), "bytes": v.stat().st_size} for k, v in src.items()}}

    # 1. 设置预设文件解码与 SHA
    d = cli("preset", src["data"])
    report["checks"]["preset_decode"] = d["decoded"]
    report["checks"]["preset_sha256"] = hashlib.sha256(src["data"].read_bytes()).hexdigest()

    # 2. 三源探测（只读中央目录 / 遍历目录树）
    probe = {}
    for k in ("apk", "zip", "update"):
        probe[k] = cli("probe", src[k])
        report["checks"][f"probe_{k}"] = {
            "elapsed_s": probe[k]["_elapsed_s"],
            "count": len(probe[k]["probe"]["items"]),
            "prefix": probe[k]["probe"]["prefix"],
            "preset": probe[k]["preset"],
        }
    report["checks"]["probe_apk_subsecond"] = probe["apk"]["_elapsed_s"] < 1.0

    # 3. 从 APK 安装一个 UI 扩展（--ui-auto 默认启用），同时合入预设
    install_root = work / "apk_install"
    ins = cli("install", src["apk"], "手杀ui", "--root", install_root / "extension", "--ui-auto")
    report["checks"]["install_apk"] = {
        "elapsed_s": ins["_elapsed_s"],
        "installed": ins["report"]["installed"],
        "failed": ins["report"]["failed"],
        "preset_applied": ins["presetApplied"],
        "post": check_install(install_root),
    }

    # 4. 从 ZIP 安装并再次验证
    zip_root = work / "zip_install"
    ins2 = cli("install", src["zip"], "手杀ui", "--root", zip_root / "extension",
               "--ui-auto", "--preset", src["data"])
    report["checks"]["install_zip"] = {
        "elapsed_s": ins2["_elapsed_s"],
        "installed": ins2["report"]["installed"],
        "failed": ins2["report"]["failed"],
        "preset_applied": ins2["presetApplied"],
        "post": check_install(zip_root),
    }

    # 5. 从文件夹源探测
    src_dir = work / "dir_source"
    (src_dir / "extension/手杀ui").mkdir(parents=True, exist_ok=True)
    (src_dir / "extension/手杀ui/extension.js").write_text("game.import('extension',()=>{})", encoding="utf-8")
    (src_dir / "无名杀 - 数据 - by夜雨触花开").write_bytes(src["data"].read_bytes())
    report["checks"]["probe_dir"] = cli("probe", src_dir)["probe"]["items"]

    if args.smoke_zip and Path(args.smoke_zip).is_file():
        smoke_root = work / "smoke_zip64"
        pr = cli("probe", args.smoke_zip)
        small = [x for x in pr["probe"]["items"] if x["hasEntry"] and x["bytes"] < 50 * 1024 * 1024]
        smoke = {"path": args.smoke_zip, "bytes": Path(args.smoke_zip).stat().st_size,
                 "probe_elapsed_s": pr["_elapsed_s"], "extensions": len(pr["probe"]["items"])}
        if small:
            pick = small[0]["name"]
            ins3 = cli("install", args.smoke_zip, pick, "--root", smoke_root / "extension", "--ui-auto")
            smoke["install_name"] = pick
            smoke["install_elapsed_s"] = ins3["_elapsed_s"]
            smoke["installed"] = ins3["report"]["installed"]
            smoke["post"] = check_install(smoke_root, pick)
        report["checks"]["real_bundle_smoke"] = smoke

    ok = all([
        report["checks"]["preset_decode"]["keybindCount"] > 0,
        all(report["checks"][f"probe_{k}"]["count"] > 0 for k in ("apk", "zip", "update")),
        "手杀ui" in report["checks"]["install_apk"]["installed"],
        report["checks"]["install_apk"]["post"]["keybind_in_lib_config"],
        report["checks"]["install_apk"]["post"]["ui_enabled"],
        not report["checks"]["install_apk"]["post"]["tmp_residue"],
        report["checks"]["install_apk"]["post"]["body_dir_absent"],
        any("手杀ui" in x["name"] for x in report["checks"]["probe_dir"]),
    ])
    report["PASS"] = ok
    Path(args.out).parent.mkdir(parents=True, exist_ok=True)
    Path(args.out).write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False, indent=2))
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
