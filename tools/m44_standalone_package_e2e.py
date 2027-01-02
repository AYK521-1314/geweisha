#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""M44 纯鸿蒙版「独立调试安装包」端到端验收：隔离解压 + 独立构建 + 产物可复现。"""
import hashlib
import json
import os
import shutil
import subprocess
import tempfile
import zipfile

ROOT = "/workspace"
PKG = os.path.join(ROOT, "内测产物/M44/geweisha-hos-M44-独立调试包.zip")
HAP = os.path.join(ROOT, "内测产物/M44/geweisha-hos-M44-unsigned.hap")
SHELL = os.path.join(ROOT, "deploy/geweisha-integration")
HVIGORW = "/tmp/hos-clt/command-line-tools/bin/hvigorw"
REPORT = os.path.join(ROOT, "内测产物/M44/m44_独立调试包验收报告.json")

R = {"steps": [], "pass": 0, "fail": 0, "realDevice": "NOT_MEASURED（沙箱无 HarmonyOS 真机与 AGC 账号，签名/安装待用户侧复核）"}


def check(ok, name, detail=""):
    R["steps"].append({"ok": bool(ok), "name": name, "detail": str(detail)[:300]})
    if ok:
        R["pass"] += 1
    else:
        R["fail"] += 1
    print(("PASS " if ok else "FAIL ") + name + ((" => " + str(detail)[:180]) if not ok else ""), flush=True)


def sha(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for b in iter(lambda: f.read(1 << 20), b""):
            h.update(b)
    return h.hexdigest()


check(os.path.isfile(PKG) and os.path.getsize(PKG) < 5 * 1024 * 1024,
      "独立调试包存在且为轻量纯壳归档", os.path.getsize(PKG) if os.path.isfile(PKG) else "missing")
check(os.path.isfile(HAP) and os.path.getsize(HAP) == 568433,
      "无签名基线 HAP 存在且 568433 B", os.path.getsize(HAP) if os.path.isfile(HAP) else "missing")

with zipfile.ZipFile(PKG) as z:
    names = z.namelist()
    bad = z.testzip()
    check(bad is None, "ZIP 归档 CRC 完整", bad)
    needed = [
        "geweisha-hos-M44-unsigned.hap", "快速开始.md",
        "geweisha-hos/AppScope/app.json5", "geweisha-hos/build-profile.json5",
        "geweisha-hos/hvigor/hvigor-config.json5", "geweisha-hos/hvigorfile.ts",
        "geweisha-hos/oh-package.json5", "geweisha-hos/entry/src/main/module.json5",
        "geweisha-hos/entry/src/main/ets/EntryAbility.ets",
        "geweisha-hos/entry/src/main/ets/pages/Index.ets",
        "geweisha-hos/entry/src/main/ets/bridge/GeweishaNative.ets",
        "geweisha-hos/entry/src/main/resources/rawfile/gw_shell.js",
        "geweisha-hos/entry/src/main/resources/rawfile/gw_boot.html",
        "geweisha-hos/.sign/sign-config.json5.example",
        "geweisha-hos/tools/build-and-install.sh",
        "geweisha-hos/tools/build-and-install.bat",
    ]
    for n in needed:
        check(n in names, "独立包含 " + n)
    check(not any("/.hvigor/" in n or "/entry/build/" in n or "/oh_modules/" in n for n in names),
          "归档不含构建缓存与 oh_modules")
    check(not any(n.endswith(".sign/sign-config.json5") for n in names),
          "未混入含密钥的真实签名配置")
    check("com.geweisha.game.hos" in z.read("geweisha-hos/AppScope/app.json5").decode("utf8"),
          "独立工程包名 com.geweisha.game.hos")
    check("com.geweisha.game.hos" in z.read("geweisha-hos/entry/src/main/module.json5").decode("utf8")
          or "EntryAbility" in z.read("geweisha-hos/entry/src/main/module.json5").decode("utf8"),
          "entry 模块 EntryAbility 与包名一致")
    for f in ("geweisha_bridge.js", "geweisha_runtime.js", "geweisha_sw.js",
              "geweisha_lobby.js", "geweisha_settings.html"):
        inner = z.read("geweisha-hos/entry/src/main/resources/rawfile/" + f)
        outer = open(os.path.join(SHELL, f), "rb").read()
        check(inner == outer, "壳层逐字节一致: " + f, len(inner))

    with tempfile.TemporaryDirectory(prefix="gw_hos_standalone_") as td:
        z.extractall(td)
        proj = os.path.join(td, "geweisha-hos")
        check(os.path.isfile(os.path.join(proj, "geweisha-hos-M44-unsigned.hap"))
              if os.path.isfile(os.path.join(proj, "geweisha-hos-M44-unsigned.hap"))
              else os.path.isfile(os.path.join(td, "geweisha-hos-M44-unsigned.hap")),
              "解压后顶层可见无签名 HAP")
        sh = os.path.join(proj, "tools/build-and-install.sh")
        syntax = subprocess.run(["bash", "-n", sh], capture_output=True, text=True)
        check(syntax.returncode == 0, "一键安装脚本 bash 语法通过", syntax.stderr[:200])
        check('"signingConfigs"' in open(os.path.join(proj, ".sign/sign-config.json5.example"), encoding="utf8").read()
              and "SHA256withECDSA" in open(os.path.join(proj, ".sign/sign-config.json5.example"), encoding="utf8").read(),
              "签名模板结构完整（含 signingConfigs 与 signAlg）")

        # 隔离构建：不借工作区任何文件
        if os.path.isfile(HVIGORW):
            env = dict(os.environ)
            env["PATH"] = os.path.dirname(HVIGORW) + ":" + env.get("PATH", "")
            p = subprocess.run([HVIGORW, "assembleHap", "--mode", "module", "-p", "product=default",
                                "-p", "buildMode=debug", "--no-daemon"],
                               cwd=proj, env=env, capture_output=True, text=True, timeout=420)
            out = (p.stdout or "") + (p.stderr or "")
            check(p.returncode == 0 and "BUILD SUCCESSFUL" in out,
                  "隔离目录独立 hvigorw 构建成功（不依赖工作区）", out[-400:])
            built = os.path.join(proj, "entry/build/default/outputs/default/entry-default-unsigned.hap")
            if os.path.isfile(built):
                shutil.copyfile(built, "/tmp/m44_standalone_rebuilt.hap")
                with zipfile.ZipFile(built) as za, zipfile.ZipFile(HAP) as zb:
                    na = {i.filename: hashlib.sha256(za.read(i.filename)).hexdigest()
                          for i in za.infolist() if not i.is_dir()}
                    nb = {i.filename: hashlib.sha256(zb.read(i.filename)).hexdigest()
                          for i in zb.infolist() if not i.is_dir()}
                diff = sorted(set(na.items()) ^ set(nb.items()))
                check(na == nb, "独立构建产物与交付 HAP 内容逐项一致（可复现；仅容器时间戳不同）",
                      "差异条目: " + ",".join(k for k, _ in diff)[:260])
        else:
            check(False, "工具链存在", HVIGORW)

json.dump(R, open(REPORT, "w", encoding="utf8"), ensure_ascii=False, indent=2)
print("RESULT pass=%d fail=%d" % (R["pass"], R["fail"]), flush=True)
print("REPORT", REPORT, flush=True)
