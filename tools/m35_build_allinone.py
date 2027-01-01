#!/usr/bin/env python3
"""M35：由本地真实 libnoname/noname v1.11.7 APK 构建「戈帷杀一体包」。

核心修复：主入口即游戏本体，打开直接进对局菜单，不再经过任何扩展导入门禁。
仅做薄壳级挂接，不动上游对局画面 / 规则内核 / 武将技能 / 联机协议：
  1. resources.arsc 应用显示名等长 UTF-8 替换 无名杀 → 戈帷杀（9B→9B，保留署名与许可证）；
  2. assets/public/index.html 注入首启致谢 credits.js 与独立标题；
  3. 扩展管理菜单挂「戈帷杀 · 扩展中心」入口，iframe 加载同一套三合一设置面板；
  4. 内置大型游戏级 geweisha_settings.html 与 credits.js；
  5. zipalign + apksigner v1/v2/v3 签名，产出可直接安装游玩的一体包 APK。
"""
import argparse
import hashlib
import json
import os
import shutil
import subprocess
import sys
import zipfile

ROOT = "/workspace"
SRC_APK = os.path.join(ROOT, "public_packs", "dist", "mirror_l1", "noname.android.apk")
INTEG = os.path.join(ROOT, "deploy", "geweisha-integration")
SETTINGS = os.path.join(INTEG, "geweisha_settings.html")
CREDITS = os.path.join(INTEG, "credits.js")
OUT_DIR = os.path.join(ROOT, "内测产物", "M35")
OUT_APK = os.path.join(OUT_DIR, "geweisha-allinone-v1.11.7.apk")
WORK = "/root/.codebuddy/artifact/2f8a7d30-9c21-4f0b-1dac-207517528000"
UNSIGNED = os.path.join(WORK, "geweisha-allinone-unsigned.apk")
ALIGNED = os.path.join(WORK, "geweisha-allinone-aligned.apk")
KS = os.path.join(WORK, "geweisha-allinone.jks")
# 临时自签 keystore 口令每次构建随机生成，仅存于本次进程内存，不写入仓库
KS_PASS = os.environ.get("GEWEISHA_SIGN_PASS") or ("gw-" + hashlib.sha256(os.urandom(16)).hexdigest()[:24])
APK_SIGNER = "/opt/android-sdk/build-tools/34.0.0/apksigner"
ZIPALIGN = "/opt/android-sdk/build-tools/34.0.0/zipalign"
MENU_REL = "assets/public/noname/ui/create/menu/pages/exetensionMenu.js"

INJECT = """  /* GEWEISHA SETTINGS BEGIN */
  (function () {
    var gwNode = ui.create.div(".menubutton.large", "戈帷杀 · 扩展中心", start.firstChild, clickMode);
    gwNode.mode = "geweisha_console";
    gwNode._initLink = function () {
      var pane = ui.create.div(".geweisha-console");
      pane.style.cssText = "position:relative;width:100%;height:100%;min-height:560px;background:#0B0E16";
      var frame = document.createElement("iframe");
      frame.src = "./geweisha_settings.html";
      frame.title = "戈帷杀扩展中心";
      frame.style.cssText = "display:block;width:100%;height:100%;min-height:560px;border:0;background:#0B0E16";
      pane.appendChild(frame);
      this.link = pane;
    };
  })();
  /* GEWEISHA SETTINGS END */
"""


def patch_index(html: str) -> str:
    out = html
    if "<title>" in out:
        out = out.replace("<title>无名杀</title>", "<title>戈帷杀</title>")
    else:
        out = out.replace("<head>", "<head>\n  <title>戈帷杀</title>", 1)
    if "./credits.js" not in out:
        out = out.replace("</head>", '\t<script src="./credits.js" defer></script>\n</head>', 1)
    return out


def patch_menu(js: str) -> str:
    if "/* GEWEISHA SETTINGS BEGIN */" in js:
        return js
    skip_anchor = "      var node = start.firstChild.childNodes[i];"
    if skip_anchor not in js:
        raise RuntimeError("上游 updateNodes 锚点未匹配")
    js = js.replace(skip_anchor,
                    skip_anchor + '\n      if (node.mode === "geweisha_console") {\n        continue;\n      }', 1)
    tail = "  rightPane.appendChild(active.link);\n  updateNodes();"
    if tail not in js:
        raise RuntimeError("上游菜单尾部锚点未匹配")
    return js.replace(tail, INJECT + tail, 1)


def patch_arsc(data: bytes) -> bytes:
    old = "无名杀".encode("utf8")
    new = "戈帷杀".encode("utf8")
    if len(old) != len(new):
        raise RuntimeError("应用名非等长，无法原地替换")
    n = data.count(old)
    if n != 1:
        raise RuntimeError(f"resources.arsc 应用名命中 {n} 次，预期 1 次")
    return data.replace(old, new, 1)


def build_unsigned() -> dict:
    settings = open(SETTINGS, "rb").read()
    credits = open(CREDITS, "rb").read()
    added = [
        "assets/public/geweisha_settings.html",
        "assets/public/credits.js",
    ]
    os.makedirs(WORK, exist_ok=True)
    report = {"source": SRC_APK, "patched": [], "added": [], "keptEntries": 0}
    with zipfile.ZipFile(SRC_APK, "r") as zin, \
         zipfile.ZipFile(UNSIGNED, "w", allowZip64=True) as zout:
        for info in zin.infolist():
            name = info.filename
            data = None
            if name == "resources.arsc":
                data = patch_arsc(zin.read(info))
            elif name == "assets/public/index.html":
                data = patch_index(zin.read(info).decode("utf8")).encode("utf8")
            elif name == MENU_REL:
                data = patch_menu(zin.read(info).decode("utf8")).encode("utf8")
            if data is not None:
                new_info = zipfile.ZipInfo(name, date_time=info.date_time)
                new_info.compress_type = info.compress_type
                new_info.external_attr = info.external_attr
                new_info.create_system = info.create_system
                zout.writestr(new_info, data, compress_type=info.compress_type,
                              compresslevel=1 if info.compress_type == zipfile.ZIP_DEFLATED else None)
                report["patched"].append(name)
            else:
                # 流式复制，保持原压缩方式与条目属性
                new_info = zipfile.ZipInfo(name, date_time=info.date_time)
                new_info.compress_type = info.compress_type
                new_info.external_attr = info.external_attr
                new_info.create_system = info.create_system
                new_info.flag_bits = info.flag_bits
                with zin.open(info, "r") as src, zout.open(new_info, "w",
                        force_zip64=info.file_size >= 0xFFFFFFFF) as dst:
                    shutil.copyfileobj(src, dst, 1024 * 1024)
                report["keptEntries"] += 1
        for rel, blob in zip(added, (settings, credits)):
            zi = zipfile.ZipInfo(rel, date_time=(1981, 1, 1, 1, 1, 1))
            zi.compress_type = zipfile.ZIP_DEFLATED
            zi.external_attr = 0o644 << 16
            zout.writestr(zi, blob, compresslevel=6)
            report["added"].append(rel)
    return report


def align_and_sign() -> dict:
    if os.path.exists(KS):
        os.remove(KS)
    gen = subprocess.run([
        "keytool", "-genkeypair", "-v", "-keystore", KS, "-alias", "geweisha",
        "-keyalg", "RSA", "-keysize", "2048", "-validity", "10000",
        "-storepass", KS_PASS, "-keypass", KS_PASS,
        "-dname", "CN=Geweisha, OU=OpenSource, O=Geweisha, L=Shanghai, ST=Shanghai, C=CN"
    ], capture_output=True, text=True)
    if gen.returncode != 0:
        raise RuntimeError("keystore 生成失败: " + gen.stderr)

    if os.path.exists(ALIGNED):
        os.remove(ALIGNED)
    al = subprocess.run([ZIPALIGN, "-p", "-f", "4", UNSIGNED, ALIGNED], capture_output=True, text=True)
    if al.returncode != 0:
        raise RuntimeError("zipalign 失败: " + al.stderr)

    os.makedirs(OUT_DIR, exist_ok=True)
    if os.path.exists(OUT_APK):
        os.remove(OUT_APK)
    sg = subprocess.run([
        APK_SIGNER, "sign", "--ks", KS, "--ks-key-alias", "geweisha",
        "--ks-pass", "pass:" + KS_PASS, "--key-pass", "pass:" + KS_PASS,
        "--v1-signing-enabled", "true", "--v2-signing-enabled", "true",
        "--v3-signing-enabled", "true", "--out", OUT_APK, ALIGNED
    ], capture_output=True, text=True)
    if sg.returncode != 0:
        raise RuntimeError("apksigner 签名失败: " + sg.stderr)

    vf = subprocess.run([APK_SIGNER, "verify", "--verbose", "--print-certs", OUT_APK],
                        capture_output=True, text=True)
    if vf.returncode != 0:
        raise RuntimeError("签名验证失败: " + vf.stderr)

    return {
        "output": OUT_APK,
        "sizeBytes": os.path.getsize(OUT_APK),
        "sha256": hashlib.sha256(open(OUT_APK, "rb").read(8 * 1024 * 1024)).hexdigest() + " (head sample)",
        "verify": vf.stdout.strip().splitlines()[:6],
    }


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--skip-sign", action="store_true")
    args = ap.parse_args()
    rep = build_unsigned()
    print("UNSIGNED PATCH:", json.dumps(rep, ensure_ascii=False))
    if not args.skip_sign:
        print("SIGNED:", json.dumps(align_and_sign(), ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
