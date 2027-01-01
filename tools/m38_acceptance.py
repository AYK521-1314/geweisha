#!/usr/bin/env python3
"""M37 验收：鸿蒙/Android 解析合法性、包名与签名一致性、上游逐字节完整性。"""
import hashlib
import json
import os
import struct
import subprocess
import sys
import zipfile

sys.path.insert(0, os.path.dirname(__file__))
import m38_build_allinone as B

ROOT = "/workspace"
UPSTREAM = os.path.join(ROOT, "public_packs", "dist", "mirror_l1", "noname.android.apk")
OLD_SHELL = os.path.join(ROOT, "public_packs", "dist", "mirror_l1", "geweisha-android-v0.1.0.apk")
OUT = os.path.join(ROOT, "内测产物", "M38", "geweisha-allinone-com.geweisha.game.apk")
AAPT = "/opt/android-sdk/build-tools/34.0.0/aapt"
APK_SIGNER = "/opt/android-sdk/build-tools/34.0.0/apksigner"
ZIPALIGN = "/opt/android-sdk/build-tools/34.0.0/zipalign"

results = {}


def ck(name, cond, detail=""):
    results[name] = "PASS" if cond else "FAIL"
    if not cond:
        print("FAIL:", name, detail)
    return bool(cond)


def manifest_pool(buf):
    for t, hs, sz, off in B.walk_chunks(buf, 8, len(buf)):
        if t == 0x0001:
            return B.pool_entries(buf, off, hs)
    raise AssertionError("无字符串池")


def main():
    a = zipfile.ZipFile(UPSTREAM)
    b = zipfile.ZipFile(OUT)

    # 1. AXML 字符串池严格校验（解析失败根因）
    entries = manifest_pool(b.read("AndroidManifest.xml"))
    vals = [s for _, _, _, _, s in entries]
    ck("axml_no_nul_in_any_string", "\x00" not in "".join(vals),
       [s for s in vals if "\x00" in s][:5])
    for s in [B.NEW_PKG,
              B.NEW_PKG + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
              B.NEW_PKG + ".androidx-startup",
              B.NEW_PKG + ".fileprovider",
              B.OLD_PKG + ".MainActivity"]:
        ck("axml_has_" + s, s in vals)
    ck("axml_no_old_pkg", B.OLD_PKG not in vals and
       (B.OLD_PKG + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION") not in vals)

    # 2. AXML 属性（versionCode / targetSdkVersion）
    tree = subprocess.run([AAPT, "dump", "xmltree", OUT, "AndroidManifest.xml"],
                          capture_output=True, text=True).stdout
    ck("version_code_2", "android:versionCode(0x0101021b)=(type 0x10)0x2" in tree)
    ck("target_sdk_34", "android:targetSdkVersion(0x01010270)=(type 0x10)0x22" in tree)
    ck("min_sdk_26", "android:minSdkVersion(0x0101020c)=(type 0x10)0x1a" in tree)
    ck("main_activity_fqcn_kept", 'A: android:name(0x01010003)="com.libnoname.noname.MainActivity"' in tree)
    ck("package_attr_correct", 'A: package="com.geweisha.game"' in tree)

    # 3. resources.arsc 包名与应用名一致性
    arsc = b.read("resources.arsc")
    ck("arsc_package_name_utf16", B.NEW_PKG.encode("utf-16-le") in arsc)
    ck("arsc_old_package_utf16_absent", B.OLD_PKG.encode("utf-16-le") not in arsc)
    ck("arsc_old_package_utf8_absent", B.OLD_PKG.encode("utf8") not in arsc)
    ck("arsc_app_label_geweisha", "戈帷杀".encode("utf8") in arsc and "无名杀".encode("utf8") not in arsc)
    for t, hs, sz, off in B.walk_chunks(arsc, 12, len(arsc)):
        if t == 0x0200:
            pkg16 = arsc[off + 12:off + 12 + 256].decode("utf-16-le").split("\x00", 1)[0]
            ck("arsc_res_table_package_exact", pkg16 == B.NEW_PKG, pkg16)

    # 4. 签名 / 对齐 / 证书与旧薄壳一致
    vf = subprocess.run([APK_SIGNER, "verify", "--verbose", "--print-certs", OUT],
                        capture_output=True, text=True)
    ck("apksigner_verify", vf.returncode == 0)
    ck("v2_v3_verified", "Verified using v2 scheme" in vf.stdout and "Verified using v3 scheme" in vf.stdout)
    ck("cert_matches_old_shell", B.CERT_SHA256.replace(":", "").lower() in vf.stdout.replace(":", "").lower())
    old_vf = subprocess.run([APK_SIGNER, "verify", "--print-certs", OLD_SHELL],
                            capture_output=True, text=True).stdout.replace(":", "").lower()
    ck("cert_exact_same_as_old_shell", B.CERT_SHA256.replace(":", "").lower() in old_vf)
    al = subprocess.run([ZIPALIGN, "-c", "-v", "4", OUT], capture_output=True, text=True)
    ck("zipalign_4", al.returncode == 0 and "Verification succesful" in al.stdout)

    # 5. 上游内容逐字节完整性
    sa, sb = set(a.namelist()), set(b.namelist())
    expected_patched = {"AndroidManifest.xml", "resources.arsc",
                        "assets/public/index.html", B.MENU_REL, B.PRELOAD_REL}
    expected_added = {"assets/public/geweisha_settings.html", "assets/public/credits.js",
                      B.BUNDLE_INDEX_REL,
                      "META-INF/GEWEISHA.RSA", "META-INF/GEWEISHA.SF", "META-INF/MANIFEST.MF"}
    diff = [n for n in sorted(sa & sb) if a.read(n) != b.read(n)]
    ck("entry_set_exact", sb - sa == expected_added and sa - sb == set(),
       {"added": sb - sa, "removed": sa - sb})
    ck("only_five_shell_files_patched", set(diff) == expected_patched, diff)
    ck("all_16454_upstream_assets_byte_identical", len(diff) == 5 and len(sa & sb) - len(diff) == 16454)

    # 6. 薄壳功能挂接
    idx = b.read("assets/public/index.html").decode("utf8")
    menu = b.read(B.MENU_REL).decode("utf8")
    ck("credits_injected", './credits.js' in idx and 'geweisha_credits_seen_v1' in b.read("assets/public/credits.js").decode("utf8"))
    ck("settings_entry_in_menu", "戈帷杀 · 扩展中心" in menu and "geweisha_settings.html" in menu)
    ck("settings_panel_full", "一键导入" in b.read("assets/public/geweisha_settings.html").decode("utf8") and
       "扩展市场" in b.read("assets/public/geweisha_settings.html").decode("utf8") and
       "网盘连接器" in b.read("assets/public/geweisha_settings.html").decode("utf8"))

    # 7. M38 核心：移除上游 Android SAF 目录授权门禁
    preload = b.read(B.PRELOAD_REL).decode("utf8")
    ck("no_saf_plugin_call", 'registerPlugin("SafFs")' not in preload and 'requestAccess()' not in preload
       and "未授权游戏目录" not in preload)
    ck("zero_saf_boot_patch", "/* GEWEISHA ZERO-SAF BOOT BEGIN */" in preload
       and "new IosFileSystem(gwBundled)" in preload)
    ck("attach_readfile_binary_compatible", "typeof result.data === \"string\" ? base64ToArrayBuffer(result.data) : result.data" in preload)
    bundle = json.loads(b.read(B.BUNDLE_INDEX_REL).decode("utf8"))
    ck("bundle_index_complete", "noname.js" in bundle["f"] and "character" in bundle["d"]
       and "noname/init/index.js" in bundle["f"] and len(bundle["f"]) > 15000,
       {"dirs": len(bundle["d"]), "files": len(bundle["f"])})
    # 8. 启动链实测（从最终 APK 抽取，Node 模拟 Android Capacitor 环境）
    import shutil
    sim_root = "/tmp/m38_boot"
    os.makedirs(sim_root, exist_ok=True)
    for rel, out in [(B.BUNDLE_INDEX_REL, "geweisha_bundle_index.json"),
                     ("assets/public/noname.js", "noname.js"),
                     (B.PRELOAD_REL, "preload.mjs")]:
        with open(os.path.join(sim_root, out), "wb") as f:
            f.write(b.read(rel))
    sim = subprocess.run(["node", os.path.join(ROOT, "tools", "m38_boot_sim.mjs"),
                          sim_root, os.path.join(sim_root, "preload.mjs")],
                         capture_output=True, text=True)
    ck("android_boot_sim_8_of_8", sim.returncode == 0 and '"passed": 8' in sim.stdout,
       sim.stdout[-400:] + sim.stderr[-400:])

    h = hashlib.sha256()
    with open(OUT, "rb") as f:
        for c in iter(lambda: f.read(8 * 1024 * 1024), b""):
            h.update(c)
    report = {
        "version": "M38",
        "root_cause": "M37 解决了解析失败后暴露真正门禁：上游 v1.11.7 Android preload.js 的 initializeAndroid() 强制调用 SafFs.hasAccess()/requestAccess() 弹系统 SAF 目录选择器，未授权即抛「未授权游戏目录」，且鸿蒙 7 禁止选择内部存储根目录",
        "fix": "Android 启动改复用上游 iOS 的「内置资产 + 应用私有 Documents」文件系统（Filesystem 插件），新增内置资产索引，彻底移除 SafFs 授权弹窗与导入门禁；保留 M37 规范 AXML/ARSC 与同包名同签名覆盖升级",
        "apk": os.path.basename(OUT),
        "bytes": os.path.getsize(OUT),
        "sha256": h.hexdigest(),
        "package": "com.geweisha.game",
        "versionCode": 2,
        "targetSdkVersion": 34,
        "cert_sha256": B.CERT_SHA256,
        "checks": results,
        "passed": sum(1 for v in results.values() if v == "PASS"),
        "total": len(results),
    }
    print(json.dumps(report, ensure_ascii=False, indent=2))
    os.makedirs(os.path.join(ROOT, "内测产物", "M38"), exist_ok=True)
    with open(os.path.join(ROOT, "内测产物", "M38", "m38_零SAF启动验收.json"), "w", encoding="utf8") as f:
        json.dump(report, f, ensure_ascii=False, indent=2)
    return 0 if all(v == "PASS" for v in results.values()) else 1


if __name__ == "__main__":
    sys.exit(main())
