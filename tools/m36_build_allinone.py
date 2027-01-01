#!/usr/bin/env python3
"""M36：重建「戈帷杀一体包」，包名与签名对齐旧薄壳，安装即覆盖升级，彻底消除同名双包。

关键修复（M35 遗留问题）：
  M35 一体包沿用上游包名 com.libnoname.noname + 新自签证书，与旧薄壳
  com.geweisha.game（公开固定自签证书 43e82a3a…）可同时安装，且两者桌面图标
  都叫「戈帷杀」，导致用户从镜像网装了一体包后仍可能打开旧薄壳的导入页。

M36 做法：
  1. AndroidManifest.xml 二进制字符串池（UTF-16LE）等长替换包名与权限/authority：
       com.libnoname.noname                         -> com.geweisha.game
       com.libnoname.noname.DYNAMIC_RECEIVER_...     -> com.geweisha.game.DYNAMIC_RECEIVER_...
       com.libnoname.noname.fileprovider             -> com.geweisha.game.fileprovider
       com.libnoname.noname.androidx-startup         -> com.geweisha.game.androidx-startup
     保留 com.libnoname.noname.MainActivity 全限定类名不变，dex 无需改动。
  2. 同 M35 薄壳级挂接：resources.arsc 应用名、index.html 标题与致谢、
     扩展管理菜单「戈帷杀 · 扩展中心」、内置设置面板与致谢脚本。
  3. 使用仓库公开固定自签证书 src/android-build/signing/geweisha-public.jks
     签名（证书 SHA256 43e82a3ac43e642b706025a203b24136537b611c43ba806827f15d56438c01d5），
     与旧薄壳同包名同证书 -> Android 直接覆盖升级，桌面永远只有一个「戈帷杀」。
"""
import hashlib
import json
import os
import shutil
import subprocess
import zipfile

ROOT = "/workspace"
SRC_APK = os.path.join(ROOT, "public_packs", "dist", "mirror_l1", "noname.android.apk")
INTEG = os.path.join(ROOT, "deploy", "geweisha-integration")
SETTINGS = os.path.join(INTEG, "geweisha_settings.html")
CREDITS = os.path.join(INTEG, "credits.js")
OUT_DIR = os.path.join(ROOT, "内测产物", "M36")
OUT_APK = os.path.join(OUT_DIR, "geweisha-allinone-com.geweisha.game.apk")
WORK = "/root/.codebuddy/artifact/2f8a7d30-9c21-4f0b-1dac-207517528000"
UNSIGNED = os.path.join(WORK, "geweisha-m36-unsigned.apk")
ALIGNED = os.path.join(WORK, "geweisha-m36-aligned.apk")
KS = os.path.join(ROOT, "src", "android-build", "signing", "geweisha-public.jks")
KS_PASS = "geweisha-public-release"
KS_ALIAS = "geweisha"
CERT_SHA256 = "43e82a3ac43e642b706025a203b24136537b611c43ba806827f15d56438c01d5"
APK_SIGNER = "/opt/android-sdk/build-tools/34.0.0/apksigner"
ZIPALIGN = "/opt/android-sdk/build-tools/34.0.0/zipalign"
AAPT = "/opt/android-sdk/build-tools/34.0.0/aapt"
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

# 仅替换包名/权限/authority；不触碰 MainActivity 全限定类名（dex 中类定义不变）
MANIFEST_RENAMES = [
    ("com.libnoname.noname.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
     "com.geweisha.game.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"),
    ("com.libnoname.noname.androidx-startup", "com.geweisha.game.androidx-startup"),
    ("com.libnoname.noname.fileprovider", "com.geweisha.game.fileprovider"),
    ("com.libnoname.noname", "com.geweisha.game"),
]


def patch_manifest(data: bytes) -> bytes:
    out = data
    for old, new in MANIFEST_RENAMES:
        o16 = old.encode("utf-16-le")
        n16 = new.encode("utf-16-le")
        assert len(n16) <= len(o16), (old, new)
        # 精确匹配整个 UTF-16LE 字符串后跟 0x0000 结束符，避免误伤 MainActivity
        needle = o16 + b"\x00\x00"
        assert needle in out, f"Manifest 未命中 {old}"
        padded = n16 + b"\x00\x00" + b"\x00" * (len(o16) - len(n16))
        assert len(padded) == len(needle)
        out = out.replace(needle, padded, 1)
    assert "com.libnoname.noname.MainActivity".encode("utf-16-le") in out
    assert "com.geweisha.game".encode("utf-16-le") in out
    return out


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
    old, new = "无名杀".encode("utf8"), "戈帷杀".encode("utf8")
    assert len(old) == len(new) and data.count(old) == 1
    return data.replace(old, new, 1)


def build_unsigned() -> dict:
    settings = open(SETTINGS, "rb").read()
    credits = open(CREDITS, "rb").read()
    added = ["assets/public/geweisha_settings.html", "assets/public/credits.js"]
    os.makedirs(WORK, exist_ok=True)
    report = {"source": SRC_APK, "patched": [], "added": [], "keptEntries": 0}
    with zipfile.ZipFile(SRC_APK, "r") as zin, \
         zipfile.ZipFile(UNSIGNED, "w", allowZip64=True) as zout:
        for info in zin.infolist():
            name = info.filename
            data = None
            if name == "AndroidManifest.xml":
                data = patch_manifest(zin.read(info))
            elif name == "resources.arsc":
                data = patch_arsc(zin.read(info))
            elif name == "assets/public/index.html":
                data = patch_index(zin.read(info).decode("utf8")).encode("utf8")
            elif name == MENU_REL:
                data = patch_menu(zin.read(info).decode("utf8")).encode("utf8")
            new_info = zipfile.ZipInfo(name, date_time=info.date_time)
            new_info.compress_type = info.compress_type
            new_info.external_attr = info.external_attr
            new_info.create_system = info.create_system
            if data is not None:
                zout.writestr(new_info, data, compress_type=info.compress_type,
                              compresslevel=1 if info.compress_type == zipfile.ZIP_DEFLATED else None)
                report["patched"].append(name)
            else:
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
    if os.path.exists(ALIGNED):
        os.remove(ALIGNED)
    al = subprocess.run([ZIPALIGN, "-p", "-f", "4", UNSIGNED, ALIGNED], capture_output=True, text=True)
    if al.returncode != 0:
        raise RuntimeError("zipalign 失败: " + al.stderr)
    os.makedirs(OUT_DIR, exist_ok=True)
    if os.path.exists(OUT_APK):
        os.remove(OUT_APK)
    sg = subprocess.run([
        APK_SIGNER, "sign", "--ks", KS, "--ks-key-alias", KS_ALIAS,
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
    badging = subprocess.run([AAPT, "dump", "badging", OUT_APK], capture_output=True, text=True)
    pkg = [l for l in badging.stdout.splitlines() if l.startswith("package:")][0]
    label = [l for l in badging.stdout.splitlines() if l.startswith("application-label:")][0]
    launch = [l for l in badging.stdout.splitlines() if l.startswith("launchable-activity:")][0]
    h = hashlib.sha256()
    with open(OUT_APK, "rb") as f:
        for chunk in iter(lambda: f.read(8 * 1024 * 1024), b""):
            h.update(chunk)
    return {
        "output": OUT_APK,
        "sizeBytes": os.path.getsize(OUT_APK),
        "sha256": h.hexdigest(),
        "package": pkg,
        "label": label,
        "launchable": launch,
        "cert_expected": CERT_SHA256,
        "cert_in_verify": CERT_SHA256.replace(":", "").lower() in vf.stdout.replace(":", "").lower(),
        "v2_v3_verified": "Verified using v2 scheme" in vf.stdout and "Verified using v3 scheme" in vf.stdout,
    }


def main():
    rep = build_unsigned()
    print("UNSIGNED PATCH:", json.dumps(rep, ensure_ascii=False))
    print("SIGNED:", json.dumps(align_and_sign(), ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
