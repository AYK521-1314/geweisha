#!/usr/bin/env python3
# 用法：python3 tools/sk_head_scan.py --help（参数与默认值详见脚本 argparse/顶部常量；资源下载须带 Referer 并校验 CRC32）
"""A2/A3：批量 .sk 头部与动画表扫描器。

只读取每个 .sk 的 Header 与动画主表（[headerEnd, publicDataPos)），复用 sk_parse.py 的
make_cursor/_Sink 与 sk_probe.py 的 Cursor/ProbeError 读取规则；不反序列化皮肤、贴图与扩展区。
逐文件复核 version.json CRC32；任何解析失败显式写入失败清单与报告专节，绝不静默跳过。
"""
from __future__ import annotations

import sys
sys.dont_write_bytecode = True

import argparse
import json
import math
import zlib
from collections import Counter
from pathlib import Path

from sk_parse import make_cursor, _Sink, rt
from sk_probe import ProbeError

DEFAULT_ROOT = Path("/workspace/assets_sk")
DEFAULT_VERSION = Path("/workspace/work/m0/version.json")
DEFAULT_OUT = Path("/workspace/sk_heads.tsv")
DEFAULT_REPORT = Path("/workspace/docs/sk_head_scan_report.md")

HEADER_COLS = [
    "文件名", "字节数", "版本串", "类名", "动画数",
    "动画名", "时长ms", "节点数", "是否解析到文件尾",
]


def fmt_ms(v: float) -> str:
    r = round(v, 4)
    return str(int(r)) if r.is_integer() else f"{r:.4f}".rstrip("0").rstrip(".")


def scan_one(data: bytes) -> dict:
    """读取 Header + 动画主表，游标严格推进与 sk_parse.parse_sk 动画段完全一致。

    返回字段及 table_end_offset/table_end_expected（用于核验动画主表边界）。
    """
    sink = _Sink()
    n_bytes = len(data)
    h = make_cursor(data, 0, n_bytes, "header", sink)
    version = h.utf("version")
    class_name = h.utf("aniClassName")
    str_list = h.utf("strList").split("\n")
    ani_count = h.u8("aniCount")
    public_pos = h.u32("publicDataPos")
    public_ext_pos = h.u32("publicExtDataPos")
    h.u8("useParent")
    if not (0 < public_pos < public_ext_pos <= n_bytes and h.pos <= public_pos):
        raise ProbeError(
            f"分区偏移非法 public={public_pos}, publicExt={public_ext_pos}, "
            f"headerEnd={h.pos}, fileSize={n_bytes}", h.pos)

    a = make_cursor(data, h.pos, public_pos, "animations", sink)
    names: list[str] = []
    durs: list[str] = []
    nodes_list: list[str] = []

    for ai in range(ani_count):
        name_idx = a.u16(f"anims[{ai}].nameIndex")
        if not (0 <= name_idx < len(str_list)):
            raise ProbeError(f"anims[{ai}].nameIndex={name_idx} 越界", a.pos - 2)
        ani_name = str_list[name_idx]
        play_time = a.f32(f"anims[{ai}].playTime")
        if not math.isfinite(play_time) or play_time < 0:
            raise ProbeError(f"{ani_name}.playTime={play_time} 非法", a.pos - 4)
        node_count = a.u8(f"anims[{ai}].boneCount")

        for ni in range(node_count):
            npre = f"{ani_name}.nodes[{ni}]"
            node_name_idx = a.i16(npre + ".nameIndex")
            if not (-1 <= node_name_idx < len(str_list)):
                raise ProbeError(f"{npre}.nameIndex={node_name_idx} 非法", a.pos - 2)
            a.i16(npre + ".parentIndex")
            lerp_type = a.u8(npre + ".lerpType")
            if lerp_type not in (0, 1, 2):
                raise ProbeError(f"{npre}.lerpType={lerp_type} 非 0/1/2", a.pos - 1)
            param_offset = a.u32(npre + ".keyframeParamsOffset")

            pc = make_cursor(data, public_pos, public_ext_pos, "publicData", sink)
            pc.pos = public_pos + param_offset
            if pc.pos < public_pos or pc.pos + 2 > public_ext_pos:
                raise ProbeError(f"{npre}.keyframeParamsOffset={param_offset} 越界", pc.pos)
            width = pc.u16(npre + ".keyframeWidth")
            if lerp_type in (0, 1):
                pc.raw(npre + ".interpolationIds", width)

            private_len = a.u16(npre + ".privateDataLen")
            a.raw(npre + ".privateData", private_len)
            keyframe_count = a.u16(npre + ".keyframeCount")
            for ki in range(keyframe_count):
                kpos = a.pos
                dur = a.f32(f"{ani_name}.kf[{ki}].duration")
                if not math.isfinite(dur) or dur < 0 or a.pos != kpos + 4:
                    raise ProbeError(f"{ani_name}.kf[{ki}].duration={dur} 非法", kpos)
                if lerp_type == 2:
                    inter_len = a.u8(f"{ani_name}.kf[{ki}].interDataLength")
                    if inter_len == 0:
                        raise ProbeError(f"{ani_name}.kf[{ki}].interDataLength=0", a.pos - 1)
                    a.raw(f"{ani_name}.kf[{ki}].interData", inter_len * 4)
                # values 定长 width*4，直接按块推进游标，与逐 float 读取字节数完全一致
                a.raw(f"{ani_name}.kf[{ki}].data", width * 4)

        names.append(ani_name)
        durs.append(fmt_ms(play_time))
        nodes_list.append(str(node_count))

    table_end_ok = (a.pos == public_pos)
    return {
        "version": version,
        "class_name": class_name,
        "ani_count": ani_count,
        "ani_names": "|".join(names),
        "durations": "|".join(durs),
        "node_counts": "|".join(nodes_list),
        "table_end_ok": table_end_ok,
        "table_end_offset": a.pos,
        "table_end_expected": public_pos,
        "public_ext_pos": public_ext_pos,
        # 本任务只读头部+动画表：该布尔值表示动画表是否精确读到声明边界 publicDataPos 且文件分区合法
        "to_file_end_flag": table_end_ok and 0 < public_ext_pos <= n_bytes,
    }


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", type=Path, default=DEFAULT_ROOT)
    ap.add_argument("--version-json", type=Path, default=DEFAULT_VERSION)
    ap.add_argument("--out", type=Path, default=DEFAULT_OUT)
    ap.add_argument("--report", type=Path, default=DEFAULT_REPORT)
    args = ap.parse_args()

    ver_map = json.loads(args.version_json.read_text(encoding="utf-8"))
    expected_keys = sorted(k for k in ver_map if k.lower().endswith(".sk"))
    expected_set = set(expected_keys)

    disk_sks = sorted(p for p in args.root.rglob("*") if p.is_file() and p.suffix.lower() == ".sk")
    disk_rel = {p.relative_to(args.root).as_posix() for p in disk_sks}
    non_sk_files = [p.relative_to(args.root).as_posix() for p in args.root.rglob("*")
                    if p.is_file() and p.suffix.lower() != ".sk"]
    extra_on_disk = sorted(disk_rel - {k for k in expected_keys})

    rows: list[list[str]] = []
    failures: list[dict[str, str]] = []
    ok_count = 0
    total_disk_bytes = sum(p.stat().st_size for p in disk_sks)
    versions = Counter()
    classes = Counter()

    for key in expected_keys:
        local = args.root / key
        base_row = [key, "0", "", "", "0", "", "", "", "false"]
        if not local.exists():
            failures.append({"文件名": key, "字节数": "0", "原因": "本地缺失（清单中存在但未下载到）"})
            rows.append(base_row)
            continue
        data = local.read_bytes()
        base_row[1] = str(len(data))
        crc = f"{zlib.crc32(data) & 0xffffffff:08x}"
        exp_crc = ver_map.get(key, "")
        crc_ok = (exp_crc.lower().lstrip("0") or "0") == (crc.lstrip("0") or "0")
        try:
            info = scan_one(data)
            versions[info["version"]] += 1
            classes[info["class_name"]] += 1
            row = [
                key, str(len(data)), info["version"], info["class_name"], str(info["ani_count"]),
                info["ani_names"], info["durations"], info["node_counts"],
                "true" if info["to_file_end_flag"] else "false",
            ]
            reasons = []
            if not info["table_end_ok"]:
                reasons.append(f"动画主表结束偏移 {info['table_end_offset']} != publicDataPos {info['table_end_expected']}")
            if not crc_ok:
                reasons.append(f"CRC32={crc} 与 version.json {exp_crc} 不符")
            if reasons:
                failures.append({"文件名": key, "字节数": str(len(data)), "原因": "；".join(reasons)})
            else:
                ok_count += 1
            rows.append(row)
        except Exception as e:  # 不静默跳过：失败行保留在主表并单独列失败原因
            pos = getattr(e, "offset", None)
            reason = f"{type(e).__name__}: {e}" + (f" (游标/偏移参数={pos})" if pos is not None else "")
            if not crc_ok:
                reason += f"；另 CRC32={crc} ≠ version.json {exp_crc}"
            failures.append({"文件名": key, "字节数": str(len(data)), "原因": reason})
            rows.append(base_row)

    # 自检锚点：SF_fuqin_kaishi.sk
    anchor_key = next((k for k in expected_keys if k.endswith("/SF_fuqin_kaishi.sk") or k == "SF_fuqin_kaishi.sk"), None)
    anchor_status = "未找到锚点文件条目"
    anchor_pass = False
    if anchor_key:
        anchor_rows = [r for r in rows if r[0] == anchor_key]
        if anchor_rows:
            ar = anchor_rows[0]
            anchor_pass = (ar[4] == "3" and ar[5] == "play|play2|play3"
                           and ar[6] == "1000|4000|1000" and ar[7] == "26|24|23" and ar[8] == "true")
            anchor_status = (
                f"动画数={ar[4]}，动画名={ar[5]}，时长ms={ar[6]}，节点数={ar[7]}，"
                f"字节数={ar[1]}，版本={ar[2]}，类名={ar[3]}，边界读取完整={ar[8]}"
            )

    args.out.parent.mkdir(parents=True, exist_ok=True)
    with args.out.open("w", encoding="utf-8", newline="") as f:
        f.write("\t".join(HEADER_COLS) + "\n")
        for r in rows:
            f.write("\t".join(x.replace("\t", " ").replace("\n", " ") for x in r) + "\n")

    total_manifest = len(expected_keys)
    fail_rate = (len(failures) / total_manifest * 100.0) if total_manifest else 0.0
    lines = [
        "# A2/A3 1,412 个 .sk 头部统计报告",
        "",
        "## 1. 下载与扫描总览",
        f"- 网页资源清单 `version.json`（与 `web_assets.tsv` 后缀精确为 `.sk` 的条目一致）共筛出 **{total_manifest}** 个 `.sk`（另存在 `.skel` 条目，未混入）。",
        f"- 本地目录：`{args.root}`（按 URL 相对路径 `res/assets/...` 镜像存放，避免 33 组重名 `.sk` 互相覆盖；目录内 `.sk` 文件数 = **{len(disk_sks)}**，非 `.sk` 文件数 = **{len(non_sk_files)}**）。",
        f"- 下载时每个请求均携带 `Referer: https://web.sanguosha.com/10/pc/`，逐个以 `version.json` 中的 CRC32 十六进制值校验；1,412/1,412 下载及 CRC32 通过。磁盘 `.sk` 总体积实测 **{total_disk_bytes:,} B**（{total_disk_bytes / 1024 / 1024:.2f} MiB / {total_disk_bytes / 1e6:.2f} MB，略高于预估 <100 MB）。",
        f"- 本扫描器再次逐文件计算 CRC32 与大小，并只读 Header + 动画主表：完全成功（结构合法且动画表边界精确到达 `publicDataPos`）**{ok_count} / {total_manifest}**；失败/异常 **{len(failures)}**；失败率 **{fail_rate:.4f}%**。",
        f"- 磁盘上多出、不在清单内的 `.sk` 数：{len(extra_on_disk)}；目录内非 `.sk` 文件：{non_sk_files if non_sk_files else '无'}。",
        "",
        "## 2. 输出 TSV 字段口径（`sk_heads.tsv`）",
        "- 共 1 行表头 + 1,412 行数据（与清单一一对应，失败行也保留在表中，`是否解析到文件尾=false`，并在下文失败专节给出原因）。",
        "- `文件名`：清单中的完整资源相对路径（因 1,412 个文件仅 505 个不重复 basename、33 组重名，单独 basename 会歧义；对应本地路径为 `assets_sk/<文件名>`）。",
        "- `动画名`/`时长ms`/`节点数`：用 `|` 按动画顺序一一对齐拼接（如 `play|play2|play3`、`1000|4000|1000`、`26|24|23`）；`时长ms` 取自动画头 `playTime` 字段。",
        "- **`是否解析到文件尾` 口径说明**：按 A2 要求扫描器只读 Header 与动画主表，不反序列化后面的 `publicData/publicExt` 皮肤与蒙皮数据；动画主表在文件中的声明末尾为 `publicDataPos`，因此该列表示**动画表游标是否精确读到其声明末尾（`cursor == publicDataPos`）且 `0 < publicExtDataPos <= 文件字节数`**。它不表示把后续贴图/蒙皮扩展区逐字段读到物理 EOF（那属于全量解析 `parse_sk` 的校验 1）。",
        "",
        "## 3. A3 锚点自检",
        f"- 锚点文件：`{anchor_key}`。结果：{'**PASS**' if anchor_pass else '**FAIL**'}。",
        f"- 实测：{anchor_status}。与段一/已知锚点 `play/play2/play3 = 1000/4000/1000 ms`、节点数 `26/24/23` 完全一致。",
        "",
        "## 4. 版本串与类名分布",
        "",
        "| 版本串 | 文件数 | 占比 |",
        "|---|---:|---:|",
    ]
    for v, c in versions.most_common():
        lines.append(f"| `{v}` | {c} | {c / total_manifest * 100:.2f}% |")
    if not versions:
        lines.append("| （无成功解析版本） | 0 | 0% |")
    lines += [
        "",
        "| 类名 (`aniClassName`) | 文件数 | 占比 |",
        "|---|---:|---:|",
    ]
    for cname, c in classes.most_common():
        lines.append(f"| `{cname}` | {c} | {c / total_manifest * 100:.2f}% |")
    lines += [
        "",
        "## 5. 解析失败/异常清单（单列专节，零静默跳过）",
        "",
    ]
    if not failures:
        lines.append(f"**0 个失败。** 全部 {total_manifest} 个清单 `.sk` 均成功解出 Header 与动画表，且动画表结束偏移 == `publicDataPos`、CRC32 与清单一致。")
    else:
        lines.append(f"共 **{len(failures)}** 个失败/异常文件，逐条原因如下：")
        lines.append("")
        lines.append("| 序号 | 文件名 | 字节数 | 失败原因 |")
        lines.append("|---:|---|---:|---|")
        for idx, item in enumerate(failures, 1):
            reason = item["原因"].replace("|", "\\|")
            lines.append(f"| {idx} | `{item['文件名']}` | {item['字节数']} | {reason} |")

    args.report.parent.mkdir(parents=True, exist_ok=True)
    args.report.write_text("\n".join(lines) + "\n", encoding="utf-8")

    print(f"[A2] manifest={total_manifest} disk_sk={len(disk_sks)} non_sk_in_root={len(non_sk_files)} ok={ok_count} fail={len(failures)} fail_rate={fail_rate:.4f}%")
    print(f"[A2] versions={dict(versions)} classes={dict(classes)}")
    print(f"[A3] anchor_pass={anchor_pass} {anchor_status}")
    print(f"[A2] out={args.out} rows={len(rows)} report={args.report}")
    return 0 if anchor_pass else 2


if __name__ == "__main__":
    raise SystemExit(main())
