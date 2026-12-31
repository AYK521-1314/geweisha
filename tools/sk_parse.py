#!/usr/bin/env python3
# 用法：python3 tools/sk_parse.py --help（参数与默认值详见脚本 argparse/顶部常量；资源下载须带 Referer 并校验 CRC32）
"""LayaAir .sk (LAYAANIMATION:1.6.0) 正式 B1 MVP 解析器。

复用 tools/sk_probe.py 的 Cursor 与 ProbeError（小端数值、u16 字节长度 UTF-8、边界与有限数检查），
不生成逐字段 TSV，只输出精简 sk_b1.json 并执行六项自洽校验与段一锚点核对。
仅读取本地文件，不联网、不修改输入文件。
"""
from __future__ import annotations

import sys
sys.dont_write_bytecode = True  # 避免在 tools/ 下新增无关 __pycache__ 文件

import argparse
import json
import math
import posixpath
import zlib
from pathlib import Path
from typing import Any

from sk_probe import (
    Cursor,
    EXPECTED_CRC32,
    EXPECTED_SIZE,
    INTERPOLATION_NAMES,
    ProbeError,
    DEFAULT_SK,
)

DEFAULT_JSON = Path("/workspace/sk_b1.json")
WEB_ASSETS_TSV = Path("/workspace/data/web_assets.tsv")
ENTRIES_TSV = Path("/workspace/data/entries.tsv")
VERSION_JSON = Path("/workspace/work/m0/version.json")
EXPECTED_PNG_CRC32 = "76e3df86"
MAX_JSON_BYTES = 20 * 1024 * 1024
TIME_ROUND = 4
FLOAT_ROUND = 6

# 段一实测锚点
ANCHORS = {
    "bones": 16,
    "slots": 10,
    "skins": 1,
    "displays": 120,
    "animations": {
        "play": {"durationMs": 1000, "nodes": 26, "keyframes": 93},
        "play2": {"durationMs": 4000, "nodes": 24, "keyframes": 216},
        "play3": {"durationMs": 1000, "nodes": 23, "keyframes": 67},
    },
}


class _Sink:
    """Cursor 需要的打点接收器：正式解析不落 TSV，也不累积打点数组。"""

    covered: list[Any]

    def __init__(self) -> None:
        self.covered = []

    def add_trace(self, *args: Any) -> None:
        return None


def rnum(v: float) -> float | int:
    r = round(v, FLOAT_ROUND)
    return int(r) if r.is_integer() else r


def rt(v: float) -> float | int:
    r = round(v, TIME_ROUND)
    return int(r) if r.is_integer() else r


def context_hex(data: bytes, center: int) -> str:
    lo, hi = max(0, center - 64), min(len(data), center + 64)
    lines = []
    for row in range(lo - lo % 16, hi, 16):
        mark = ">>" if row <= center < row + 16 else "  "
        lines.append(f"{mark} {row:06x}: {data[row:row + 16].hex(' ')}")
    return "\n".join(lines)


def make_cursor(data: bytes, start: int, end: int, section: str, sink: _Sink) -> Cursor:
    return Cursor(data, start, end, section, sink)


def derive_texture_web_path(sk_path: Path, source_texture: str) -> str:
    """把本地 assets/web/<rel> 映射回网页资源路径 res/assets/<rel> 的同目录源图。"""
    parts = sk_path.as_posix().split("/")
    if "assets" in parts and "web" in parts:
        i = len(parts) - 1 - parts[::-1].index("web")
        if i > 0 and parts[i - 1] == "assets":
            rel_dir = posixpath.join(*parts[i + 1:-1]) if parts[i + 1:-1] else ""
            base = posixpath.join("res/assets", rel_dir, source_texture)
            return posixpath.normpath(base)
    return posixpath.normpath(f"res/assets/animate/{sk_path.parent.name}/{source_texture}")


def parse_sk(data: bytes, source_path: Path) -> tuple[dict[str, Any], dict[str, Any]]:
    sink = _Sink()
    n_bytes = len(data)
    crc32 = f"{zlib.crc32(data) & 0xffffffff:08x}"

    # 1. Header（Cursor 复用 sk_probe）
    h = make_cursor(data, 0, n_bytes, "header", sink)
    version = h.utf("version")
    class_name = h.utf("aniClassName")
    str_list = h.utf("strList").split("\n")
    ani_count = h.u8("aniCount")
    public_pos = h.u32("publicDataPos")
    public_ext_pos = h.u32("publicExtDataPos")
    use_parent = h.u8("useParent")
    if version != "LAYAANIMATION:1.6.0":
        raise ProbeError(f"不支持的版本 {version!r}（本 MVP 仅支持 LAYAANIMATION:1.6.0）", 2)
    if not (0 < public_pos < public_ext_pos <= n_bytes and h.pos <= public_pos):
        raise ProbeError(f"分区偏移非法 public={public_pos}, publicExt={public_ext_pos}, headerEnd={h.pos}", h.pos)

    # 2. 动画主表
    a = make_cursor(data, h.pos, public_pos, "animations", sink)
    animations: list[dict[str, Any]] = []
    node_total_count = 0
    keyframe_total_count = 0
    for ai in range(ani_count):
        apre = f"anims[{ai}]"
        name_index = a.u16(apre + ".nameIndex")
        if not (0 <= name_index < len(str_list)):
            raise ProbeError(f"{apre}.nameIndex={name_index} 越界", a.pos - 2)
        ani_name = str_list[name_index]
        play_time = a.f32(apre + ".playTime")
        node_count = a.u8(apre + ".boneCount")
        if play_time <= 0:
            raise ProbeError(f"{ani_name}.playTime={play_time} <= 0", a.pos - 1)

        nodes: list[dict[str, Any]] = []
        ani_kf_total = 0
        for ni in range(node_count):
            npre = f"{apre}.nodes[{ni}]"
            node_name_index = a.i16(npre + ".nameIndex")
            if not (-1 <= node_name_index < len(str_list)):
                raise ProbeError(f"{npre}.nameIndex={node_name_index} 非法", a.pos - 2)
            node_name = str_list[node_name_index] if node_name_index >= 0 else None
            parent_index = a.i16(npre + ".parentIndex")
            if parent_index != -1 and not (0 <= parent_index < ni):
                raise ProbeError(f"{npre}.parentIndex={parent_index} 非法", a.pos - 2)
            lerp_type = a.u8(npre + ".lerpType")
            if lerp_type not in (0, 1, 2):
                raise ProbeError(f"{npre}.lerpType={lerp_type} 非 0/1/2", a.pos - 1)
            param_offset = a.u32(npre + ".keyframeParamsOffset")

            pc = make_cursor(data, public_pos, public_ext_pos, "publicData", sink)
            pc.pos = public_pos + param_offset
            if pc.pos < public_pos or pc.pos + 2 > public_ext_pos:
                raise ProbeError(f"{npre}.keyframeParamsOffset={param_offset} 越界", pc.pos)
            width = pc.u16(npre + ".keyframeWidth")
            interp_ids: list[int] = []
            if lerp_type in (0, 1):
                for k in range(width):
                    mid = pc.u8(f"{npre}.interpolationIds[{k}]")
                    if mid not in INTERPOLATION_NAMES:
                        raise ProbeError(f"{npre} 插值编号 {mid} 非 0..7", pc.pos - 1)
                    interp_ids.append(mid)

            private_len = a.u16(npre + ".privateDataLen")
            a.raw(npre + ".privateData", private_len)
            keyframe_count = a.u16(npre + ".keyframeCount")
            keyframes: list[dict[str, Any]] = []
            raw_start = 0.0
            for ki in range(keyframe_count):
                kpre = f"{npre}.kf[{ki}]"
                duration = a.f32(kpre + ".duration")
                if duration < 0:
                    raise ProbeError(f"{kpre}.duration={duration} < 0", a.pos - 4)
                time_ms = raw_start  # 先记录未覆盖前的累加时间
                shortcut: str | None = None
                inter_data: list[float] | None = None
                if lerp_type == 2:
                    inter_len = a.u8(kpre + ".interDataLength")
                    if inter_len == 0:
                        raise ProbeError(f"{kpre}.interDataLength=0", a.pos - 1)
                    first = a.f32(kpre + ".interData[0]")
                    if first == 254:
                        shortcut = "Linear"
                    elif first == 255:
                        shortcut = "NoInterpolation"
                    else:
                        inter_data = [first]
                        for m in range(1, inter_len):
                            inter_data.append(a.f32(f"{kpre}.interData[{m}]"))
                values = [a.f32(f"{kpre}.data[{j}]") for j in range(width)]
                raw_start += duration

                if ki == keyframe_count - 1:
                    time_ms = play_time  # 运行库 AnimationParser01 最后一帧 startTime = ani.playTime
                t_obj: dict[str, Any] = {
                    "timeMs": rt(time_ms),
                    "durationMs": rt(duration),
                }
                if width == 8:
                    t_obj["transform"] = {
                        "scaleX": rnum(values[0]),
                        "skX": rnum(values[1]),
                        "skY": rnum(values[2]),
                        "scaleY": rnum(values[3]),
                        "x": rnum(values[4]),
                        "y": rnum(values[5]),
                        "skewX": rnum(values[6]),
                        "skewY": rnum(values[7]),
                    }
                    t_obj["tweenType"] = shortcut or (f"{interp_ids[0]}" if lerp_type != 2 and len(set(interp_ids)) == 1 and interp_ids else None)
                    if t_obj["tweenType"] is None:
                        if lerp_type == 2:
                            t_obj["tweenType"] = "custom"
                            t_obj["interData"] = [rnum(v) for v in inter_data] if inter_data else []
                        else:
                            t_obj["tweenType"] = "mixed"
                            t_obj["interpolationIds"] = interp_ids
                elif width == 6:
                    ctrl = values[0]
                    alpha = values[1]
                    t_obj["attachmentIndexControl"] = rnum(ctrl)
                    t_obj["alpha"] = rnum(alpha)
                    # attachmentName 在读完公共扩展区后回填
                    t_obj["tweenType"] = (shortcut or (f"{interp_ids[0]}" if lerp_type != 2 and len(set(interp_ids)) == 1 and interp_ids else "mixed"))
                    if t_obj["tweenType"] == "mixed":
                        t_obj["interpolationIds"] = interp_ids
                    if shortcut is None and lerp_type == 2 and inter_data is not None:
                        t_obj["interData"] = [rnum(v) for v in inter_data]
                else:
                    t_obj["data"] = [rnum(v) for v in values]
                    t_obj["tweenType"] = f"lerp{lerp_type}"
                keyframes.append(t_obj)
                # 记录内部精确时间轴供单调性校验
                if ki == 0:
                    times_exact = []
                times_exact.append(time_ms)

            # 时间轴单调不减校验（内部精确值，允许 0ms 帧相等）
            for idx in range(1, len(times_exact)):
                if times_exact[idx] < times_exact[idx - 1] - 1e-6:
                    raise ProbeError(f"{npre} 时间轴非单调: {times_exact[idx - 1]} -> {times_exact[idx]}", a.pos)
            # 将名称外的插值编号转为可读名称同时保留编号
            interp_names = [INTERPOLATION_NAMES[i] for i in interp_ids]
            for t_obj in keyframes:
                if isinstance(t_obj.get("tweenType"), str) and t_obj["tweenType"].isdigit():
                    t_obj["tweenType"] = INTERPOLATION_NAMES[int(t_obj["tweenType"])]
            nodes.append({
                "index": ni,
                "name": node_name,
                "parentIndex": parent_index,
                "lerpType": lerp_type,
                "keyframeWidth": width,
                "interpolationIds": interp_ids,
                "interpolationNames": interp_names,
                "keyframeCount": keyframe_count,
                "keyframes": keyframes,
            })
            ani_kf_total += keyframe_count
        animations.append({
            "name": ani_name,
            "durationMs": rnum(play_time),
            "nodeCount": node_count,
            "keyframeCount": ani_kf_total,
            "nodes": nodes,
        })
        node_total_count += node_count
        keyframe_total_count += ani_kf_total
    if a.pos != public_pos:
        raise ProbeError(f"动画主表结束 {a.pos} != publicDataPos {public_pos}", a.pos)

    # 3. 公共扩展区：读到文件尾并收集骨骼、插槽、皮肤、纹理
    x = make_cursor(data, public_ext_pos, n_bytes, "publicExt", sink)
    texture_count = x.i32("textures.count")
    if texture_count < 0:
        raise ProbeError(f"textures.count={texture_count} < 0", x.pos - 4)
    tex_names = x.utf("textures.names").split("\n")
    if len(tex_names) < texture_count * 2:
        raise ProbeError(f"纹理名数量 {len(tex_names)} < {2 * texture_count}", x.pos)
    sub_textures: list[dict[str, Any]] = []
    sub_tex_lookup: dict[str, int] = {}
    for i in range(texture_count):
        vals = [x.f32(f"textures[{i}].rectFrame[{j}]") for j in range(8)]
        sub_name = tex_names[2 * i + 1]
        src_tex = tex_names[2 * i]
        tex_path = derive_texture_web_path(source_path, src_tex)
        sub_textures.append({
            "index": i,
            "name": sub_name,
            "textureFile": src_tex,
            "texturePath": tex_path,
            "rect": [rnum(v) for v in vals[:4]],
            "frame": [rnum(v) for v in vals[4:]],
        })
        sub_tex_lookup.setdefault(sub_name, i)

    section_count = x.u16("aniSections.count")
    ani_sections: list[list[int]] = []
    for i in range(section_count):
        vals = [x.u16(f"aniSections[{i}].v[{j}]") for j in range(4)]
        ani_sections.append(vals)
        if i >= len(animations) or sum(vals) != animations[i]["nodeCount"]:
            raise ProbeError(f"aniSections[{i}]={vals} 与动画节点数不一致", x.pos)
    # 给动画节点标注轨道类别（前 S0 骨骼轨，随后 S1 插槽轨）
    for ai, ani in enumerate(animations):
        s0, s1 = (ani_sections[ai][0], ani_sections[ai][1]) if ai < len(ani_sections) else (0, 0)
        for ni, node in enumerate(ani["nodes"]):
            node["trackType"] = "bone" if ni < s0 else ("slot" if ni < s0 + s1 else "other")

    bone_count = x.i16("bones.count")
    if bone_count < 0:
        raise ProbeError(f"bones.count={bone_count} < 0", x.pos - 2)
    raw_bones: list[dict[str, Any]] = []
    bone_dic: dict[str, int] = {}
    for i in range(bone_count):
        bpre = f"bones[{i}]"
        name = x.utf(bpre + ".name")
        parent_name = x.utf(bpre + ".parentName")
        length = x.f32(bpre + ".length")
        no_rot = x.u8(bpre + ".disableInheritRotation")
        no_scale = x.u8(bpre + ".disableInheritScale")
        if name in bone_dic:
            raise ProbeError(f"骨骼重名 {name}", x.pos)
        parent_index = bone_dic.get(parent_name, -1) if parent_name not in ("", "null") else -1
        if parent_name not in ("", "null") and parent_index < 0:
            raise ProbeError(f"骨骼 {name} 的父名 {parent_name} 未在先前骨骼中定义", x.pos)
        bone_dic[name] = i
        raw_bones.append({
            "name": name, "parentName": parent_name, "parentIndex": parent_index, "length": length,
            "disableInheritRotation": no_rot, "disableInheritScale": no_scale,
        })

    matrix_data_len = x.u16("srcTransforms.matrixDataLen")
    t_len = x.u16("srcTransforms.floatCount")
    if matrix_data_len not in (6, 8) or t_len % matrix_data_len != 0:
        raise ProbeError(f"初始矩阵参数非法 len={matrix_data_len}, count={t_len}", x.pos - 4)
    transform_count = t_len // matrix_data_len
    src_transforms = [[x.f32(f"srcTransforms[{i}].v[{j}]") for j in range(matrix_data_len)] for i in range(transform_count)]
    if transform_count != bone_count:
        raise ProbeError(f"初始 Transform 数 {transform_count} != 骨骼数 {bone_count}", x.pos)

    bones_out: list[dict[str, Any]] = []
    for i, rb in enumerate(raw_bones):
        v = src_transforms[i]
        bones_out.append({
            "index": i,
            "name": rb["name"],
            "parent": rb["parentIndex"],
            "parentName": rb["parentName"] if rb["parentIndex"] >= 0 else None,
            "length": rnum(rb["length"]),
            "inheritRotation": not bool(rb["disableInheritRotation"]),
            "inheritScale": not bool(rb["disableInheritScale"]),
            "transform": {
                "x": rnum(v[4]),
                "y": rnum(v[5]),
                "scaleX": rnum(v[0]),
                "scaleY": rnum(v[3]),
                "skewX": rnum(v[6]) if matrix_data_len == 8 else 0,
                "skewY": rnum(v[7]) if matrix_data_len == 8 else 0,
                "skX": rnum(v[1]),
                "skY": rnum(v[2]),
            },
        })

    # 跳过/计数约束段（与探针字段顺序一致）
    ik_count = x.u16("ik.count")
    for i in range(ik_count):
        p = f"ik[{i}]"
        for j in range(x.u16(p + ".boneCount")):
            x.utf(p + ".boneName"); x.i16(p + ".boneIndex")
        x.utf(p + ".name"); x.utf(p + ".targetBoneName"); x.i16(p + ".targetIndex"); x.f32(p + ".bend"); x.f32(p + ".mix")
    tf_count = x.u16("tf.count")
    for i in range(tf_count):
        p = f"tf[{i}]"
        for j in range(x.u16(p + ".boneCount")):
            x.i16(p + ".boneIndex")
        x.utf(p + ".name"); x.i16(p + ".targetIndex")
        for f in range(10):
            x.f32(f"{p}.f{f}")
    path_count = x.u16("path.count")
    for i in range(path_count):
        p = f"path[{i}]"
        x.utf(p + ".name")
        for j in range(x.u16(p + ".boneCount")):
            x.i16(p + ".boneIndex")
        for f in range(4):
            x.utf(f"{p}.mode{f}")
        for f in range(5):
            x.f32(f"{p}.f{f}")

    deform_count = x.i16("deform.count")
    if deform_count < 0:
        raise ProbeError("deform.count 为负", x.pos)
    for i in range(deform_count):
        p = f"deform[{i}]"
        for j in range(x.u8(p + ".skinCount")):
            sp = f"{p}.skin[{j}]"
            x.utf(sp + ".skinName")
            for k in range(x.i16(sp + ".slotCount")):
                ssp = f"{sp}.slot[{k}]"
                for m in range(x.i16(ssp + ".displayCount")):
                    dp = f"{ssp}.display[{m}]"
                    x.i16(dp + ".slotIndex"); x.utf(dp + ".attachment")
                    for n in range(x.i16(dp + ".timeCount")):
                        tp = f"{dp}.time[{n}]"
                        x.u8(tp + ".tween"); x.f32(tp + ".time")
                        for q in range(x.i16(tp + ".vertexCount")):
                            x.f32(tp + f".v[{q}]")
    draw_order_count = x.i16("drawOrder.count")
    if draw_order_count < 0:
        raise ProbeError("drawOrder.count 为负", x.pos)
    for i in range(draw_order_count):
        p = f"drawOrder[{i}]"
        for j in range(x.i16(p + ".timeCount")):
            tp = f"{p}.time[{j}]"
            x.f32(tp + ".time")
            for k in range(x.i16(tp + ".count")):
                x.i16(tp + f".do[{k}]")
    event_count = x.i16("events.count")
    if event_count < 0:
        raise ProbeError("events.count 为负", x.pos)
    for i in range(event_count):
        p = f"events[{i}]"
        for j in range(x.i16(p + ".eventCount")):
            ep = f"{p}.event[{j}]"
            x.utf(ep + ".name"); x.i32(ep + ".intValue"); x.f32(ep + ".floatValue"); x.utf(ep + ".stringValue"); x.f32(ep + ".time")

    attachment_len = x.i16("attachmentNames.count")
    if attachment_len < 0:
        raise ProbeError("attachmentNames.count 为负", x.pos)
    attachments = [x.utf(f"attachmentNames[{i}]") for i in range(attachment_len)]

    slot_count = x.i16("slots.count")
    if slot_count < 0:
        raise ProbeError(f"slots.count={slot_count} < 0", x.pos - 2)
    slots_out: list[dict[str, Any]] = []
    for i in range(slot_count):
        sp = f"slots[{i}]"
        name = x.utf(sp + ".name")
        bone_ref = x.utf(sp + ".parent")
        att_name = x.utf(sp + ".attachmentName")
        display_index = x.i16(sp + ".displayIndex")
        blend_type = 1 if ("_bl_add" in bone_ref or "_bl_add" in name) else 0
        if "_blend_" in name:
            try:
                blend_type = int(name.split("_blend_", 1)[1])
            except ValueError:
                pass
        if bone_ref not in bone_dic:
            raise ProbeError(f"插槽 {name} 所属骨骼 {bone_ref} 不存在", x.pos)
        slots_out.append({
            "index": i,
            "name": name,
            "bone": bone_ref,
            "boneIndex": bone_dic[bone_ref],
            "attachmentName": att_name,
            "displayIndex": display_index,
            "blendType": blend_type,
            "alpha": 1,
        })

    skin_name_table = x.utf("skinNameTable").split("\n")
    name_cursor = 0

    def take_name() -> str:
        nonlocal name_cursor
        if name_cursor >= len(skin_name_table):
            raise ProbeError("skinNameTable 名称耗尽", x.pos)
        v = skin_name_table[name_cursor]
        name_cursor += 1
        return v

    skin_count = x.u8("skins.count")
    skins_out: list[dict[str, Any]] = []
    displays_total = 0
    for i in range(skin_count):
        sp = f"skins[{i}]"
        skin_name = take_name()
        skin_slots = []
        for j in range(x.u8(sp + ".slotCount")):
            slp = f"{sp}.slot[{j}]"
            slot_name = take_name()
            displays = []
            for k in range(x.u8(slp + ".displayCount")):
                dp = f"{slp}.display[{k}]"
                disp_name = take_name()
                att_name = take_name()
                transform = [x.f32(dp + f".transform[{t}]") for t in range(6)]
                width = x.f32(dp + ".width"); height = x.f32(dp + ".height")
                dtype = x.u8(dp + ".type"); ver_len = x.u16(dp + ".verLen")
                # 6 个网格变长数组：boneIds(u16)、uvs(f32) 读取保留；weights/triangles/vertices/lengths 跳过
                b_cnt = x.u16(dp + ".bonesCount")
                x.raw(dp + ".bonesBytes", b_cnt * 2)
                uv_cnt = x.u16(dp + ".uvCount")
                uv_vals = [x.f32(dp + f".uvs[{q}]") for q in range(uv_cnt)]
                for elem_size in (4, 2, 4, 4):
                    cnt = x.u16(dp + ".arrCount")
                    x.raw(dp + ".arrBytes", cnt * elem_size)
                # 匹配子图贴图：优先 attachmentName，其次 display name 直接匹配子图名
                tex_idx = sub_tex_lookup.get(att_name, sub_tex_lookup.get(disp_name, -1))
                displays.append({
                    "name": disp_name,
                    "attachmentName": att_name,
                    "transform": [rnum(v) for v in transform],
                    "width": rnum(width),
                    "height": rnum(height),
                    "type": dtype,
                    "verLen": ver_len,
                    "subTextureIndex": tex_idx,
                    "uvs": [rnum(v) for v in uv_vals] if (dtype == 0 and len(uv_vals) == 8) else [],
                })
                displays_total += 1
            skin_slots.append({"name": slot_name, "displays": displays})
        # 皮肤对象内同时给出本文件的子图->贴图映射（满足 skins[] 每组子图名+贴图文件名要求）
        skins_out.append({
            "name": skin_name,
            "subTextures": [
                {
                    "index": st["index"],
                    "name": st["name"],
                    "textureFile": st["textureFile"],
                    "texturePath": st["texturePath"],
                    "rect": {
                        "x": st["rect"][0], "y": st["rect"][1],
                        "w": st["rect"][2], "h": st["rect"][3],
                    },
                    "frame": {
                        "x": st["frame"][0], "y": st["frame"][1],
                        "w": st["frame"][2], "h": st["frame"][3],
                    },
                }
                for st in sub_textures
            ],
            "slots": skin_slots,
        })

    y_reverse = x.u8("yReverse")
    remaining = x.remaining
    end_offset = x.pos

    # 回填插槽关键帧 attachmentName（-2 或越界 -> None，保持原控制值）
    for ani in animations:
        for node in ani["nodes"]:
            if node["keyframeWidth"] == 6:
                for t_obj in node["keyframes"]:
                    ctrl = t_obj["attachmentIndexControl"]
                    cint = int(ctrl)
                    t_obj["attachmentName"] = (
                        attachments[cint]
                        if ctrl != -2 and ctrl == cint and 0 <= cint < len(attachments)
                        else None
                    )

    # 独立校验（不依赖读入时的顺序假设）
    checks: list[dict[str, Any]] = []

    def add_check(cid: int, name: str, passed: bool, detail: str) -> None:
        checks.append({"id": cid, "name": name, "passed": bool(passed), "detail": detail})

    add_check(1, "读至文件尾剩余 0 B", remaining == 0 and end_offset == n_bytes and a.pos == public_pos,
              f"扩展区结束偏移 {end_offset}，文件大小 {n_bytes}，remaining={remaining} B；动画表结束 {a.pos}=publicDataPos")

    cycle_ok = True
    parent_range_ok = True
    for i, bobj in enumerate(bones_out):
        p = bobj["parent"]
        if p != -1 and not (0 <= p < bone_count):
            parent_range_ok = False
        seen: set[int] = set()
        cur = i
        while cur != -1:
            if cur in seen or not (0 <= cur < bone_count):
                cycle_ok = False
                break
            seen.add(cur)
            cur = bones_out[cur]["parent"]
    add_check(2, "骨骼父索引合法无环", parent_range_ok and cycle_ok,
              f"{bone_count} 根骨骼，父索引范围与祖先链遍历均无环={cycle_ok and parent_range_ok}")

    anis_ok = len(animations) >= 1 and all(float(ani["durationMs"]) > 0 for ani in animations)
    add_check(3, "animations >=1 且时长均 >0", anis_ok,
              f"动画数 {len(animations)}，时长 {[(ani['name'], ani['durationMs']) for ani in animations]}")

    mono_bad = 0
    for ani in animations:
        for node in ani["nodes"]:
            ts = [float(k["timeMs"]) for k in node["keyframes"]]
            if any(ts[k] < ts[k - 1] for k in range(1, len(ts))):
                mono_bad += 1
    add_check(4, "每节点关键帧时间轴单调不减", mono_bad == 0,
              f"检查 {node_total_count} 个节点、{keyframe_total_count} 个关键帧，非单调节点数 {mono_bad}（允许 0ms 帧）")

    # 贴图对账：web_assets.tsv + version.json + 本地 PNG CRC；entries.tsv 只记录不强行要求
    unique_tex_paths = sorted({st["texturePath"] for st in sub_textures})
    unique_tex_files = sorted({st["textureFile"] for st in sub_textures})
    web_lines = set(WEB_ASSETS_TSV.read_text(encoding="utf-8").splitlines()) if WEB_ASSETS_TSV.exists() else set()
    web_hits = [p for p in unique_tex_paths if p in web_lines]
    ver_obj = json.loads(VERSION_JSON.read_text(encoding="utf-8")) if VERSION_JSON.exists() else {}
    ver_vals = {p: ver_obj.get(p) for p in unique_tex_paths}
    png_paths = []
    for src_file in unique_tex_files:
        cand = source_path.parent / src_file
        if cand.exists():
            png_paths.append(cand)
    png_crcs = {str(p): f"{zlib.crc32(p.read_bytes()) & 0xffffffff:08x}" for p in png_paths}
    entries_lines = ENTRIES_TSV.read_text(encoding="utf-8", errors="replace").splitlines() if ENTRIES_TSV.exists() else []
    entries_hits = [p for p in unique_tex_paths if any(p in line for line in entries_lines)]
    tex_ok = (
        bool(unique_tex_paths)
        and len(web_hits) == len(unique_tex_paths)
        and all(ver_vals[p] == EXPECTED_PNG_CRC32 for p in unique_tex_paths)
        and len(png_crcs) == len(unique_tex_files)
        and all(c == EXPECTED_PNG_CRC32 for c in png_crcs.values())
    )
    add_check(5, "贴图名命中网页清单且 CRC 匹配", tex_ok,
              f"web_assets.tsv 命中 {len(web_hits)}/{len(unique_tex_paths)}；version.json 哈希 {ver_vals}；本地 PNG CRC {png_crcs}；entries.tsv 命中 {len(entries_hits)}（APK 清单不含网页资源，0 命中属正常）")

    doc: dict[str, Any] = {
        "source": source_path.name,
        "bytes": n_bytes,
        "crc32": crc32,
        "version": version,
        "className": class_name,
        "isDragonBones": True,
        "runtimeIsSpineFlag": class_name != "Dragon",
        "frameRate": 30,
        "frameRateSource": "Templet.playbackRate / parseData playbackRate default = 30 (not serialized in file)",
        "header": {
            "aniCount": ani_count,
            "strListCount": len(str_list),
            "publicDataPos": public_pos,
            "publicExtDataPos": public_ext_pos,
            "useParent": use_parent,
            "yReverse": y_reverse,
        },
        "bones": bones_out,
        "slots": slots_out,
        "skins": skins_out,
        "animations": animations,
        "attachmentNames": attachments,
        "textureCheck": {
            "sourceTextureFiles": unique_tex_files,
            "textureWebPaths": unique_tex_paths,
            "webAssetsTsvHits": web_hits,
            "versionJsonHashes": ver_vals,
            "localPngCrc32": png_crcs,
            "entriesTsvHits": entries_hits,
            "entriesTsvNote": "entries.tsv 是安卓 APK 清单，不含网页 res/assets 路径，0 命中正常",
        },
        "constraintsSummary": {
            "ik": ik_count, "transform": tf_count, "path": path_count,
            "deformAnimations": deform_count, "drawOrderAnimations": draw_order_count,
            "eventAnimations": event_count, "attachmentNames": len(attachments),
        },
    }

    payload = json.dumps(doc, ensure_ascii=False, allow_nan=False, separators=(",", ":")).encode("utf-8")
    serializable = len(payload) < MAX_JSON_BYTES
    add_check(6, "JSON 可序列化且 <20MB", serializable,
              f"json.dumps(allow_nan=False) 成功，UTF-8 大小 {len(payload)} B（{len(payload) / 1024 / 1024:.4f} MiB）< {MAX_JSON_BYTES} B")

    # 段一锚点核对
    anchor_rows: list[dict[str, Any]] = []

    def add_anchor(name: str, actual: Any, expected: Any) -> None:
        anchor_rows.append({"item": name, "actual": actual, "expected": expected, "match": actual == expected})

    add_anchor("骨骼 bones[]", len(bones_out), ANCHORS["bones"])
    add_anchor("插槽 slots[]", len(slots_out), ANCHORS["slots"])
    add_anchor("皮肤 skins[]", len(skins_out), ANCHORS["skins"])
    add_anchor("Display 总数", displays_total, ANCHORS["displays"])
    anim_by_name = {ani["name"]: ani for ani in animations}
    for aname, exp in ANCHORS["animations"].items():
        got = anim_by_name.get(aname)
        add_anchor(f"{aname} durationMs", got["durationMs"] if got else None, exp["durationMs"])
        add_anchor(f"{aname} nodeCount", got["nodeCount"] if got else None, exp["nodes"])
        add_anchor(f"{aname} keyframeSum", got["keyframeCount"] if got else None, exp["keyframes"])

    stats = {
        "jsonBytes": len(payload),
        "jsonMiB": round(len(payload) / 1024 / 1024, 6),
        "remainingBytes": remaining,
        "endOffset": end_offset,
        "boneCount": len(bones_out),
        "slotCount": len(slots_out),
        "skinCount": len(skins_out),
        "displayCount": displays_total,
        "subTextureCount": len(sub_textures),
        "attachmentNameCount": len(attachments),
        "nodeTotal": node_total_count,
        "keyframeTotal": keyframe_total_count,
        "longestAnimationMs": max(float(ani["durationMs"]) for ani in animations),
        "animations": [
            {"name": ani["name"], "durationMs": ani["durationMs"], "nodes": ani["nodeCount"], "keyframes": ani["keyframeCount"]}
            for ani in animations
        ],
        "subTextureMappedDisplays": sum(
            1 for s in skins_out for sl in s["slots"] for d in sl["displays"] if d["subTextureIndex"] >= 0
        ),
        "allDisplays": displays_total,
        "checks": checks,
        "allChecksPassed": all(c["passed"] for c in checks),
        "anchors": anchor_rows,
        "allAnchorsMatch": all(r["match"] for r in anchor_rows),
        "textureCheck": doc["textureCheck"],
    }
    return doc, stats


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("input", nargs="?", type=Path, default=DEFAULT_SK)
    ap.add_argument("--output", "-o", type=Path, default=DEFAULT_JSON, help="输出 JSON 路径（默认 /workspace/sk_b1.json）")
    ap.add_argument("--skip-crc-check", action="store_true", help="跳过文件大小与 CRC32 预检（仅测试用）")
    args = ap.parse_args()

    data = args.input.read_bytes()
    crc = f"{zlib.crc32(data) & 0xffffffff:08x}"
    try:
        if not args.skip_crc_check and (len(data) != EXPECTED_SIZE or crc != EXPECTED_CRC32):
            raise ProbeError(f"文件大小/CRC32 不匹配: size={len(data)}, crc32={crc}", 0)
        doc, stats = parse_sk(data, args.input.resolve())
    except ProbeError as exc:
        print(f"[PARSE ERROR] {exc}", file=sys.stderr)
        print(f"[PARSE ERROR] 卡点偏移 {exc.offset} (0x{exc.offset:x})", file=sys.stderr)
        print(context_hex(data, exc.offset), file=sys.stderr)
        return 2

    if not stats["allChecksPassed"] or not stats["allAnchorsMatch"]:
        print(json.dumps({"ok": False, "checks": stats["checks"], "anchors": stats["anchors"]}, ensure_ascii=False, indent=2))
        return 1

    # 仅在全部解析、六项校验与锚点核对通过后落盘
    text = json.dumps(doc, ensure_ascii=False, allow_nan=False, separators=(",", ":"))
    args.output.write_text(text, encoding="utf-8")
    # 回读文件再验证一次真实落盘字节可反序列化且体积达标
    on_disk = args.output.read_bytes()
    reloaded = json.loads(on_disk.decode("utf-8"))
    assert isinstance(reloaded, dict) and len(on_disk) < MAX_JSON_BYTES

    print(json.dumps({
        "ok": True,
        "output": str(args.output),
        "source": doc["source"],
        "bytes": doc["bytes"],
        "crc32": doc["crc32"],
        "jsonBytes": len(on_disk),
        "jsonMiB": round(len(on_disk) / 1024 / 1024, 6),
        "remainingBytes": stats["remainingBytes"],
        "endOffset": stats["endOffset"],
        "counts": {
            "bones": stats["boneCount"],
            "slots": stats["slotCount"],
            "skins": stats["skinCount"],
            "displays": stats["displayCount"],
            "subTextures": stats["subTextureCount"],
            "nodes": stats["nodeTotal"],
            "keyframes": stats["keyframeTotal"],
        },
        "animations": stats["animations"],
        "longestAnimationMs": stats["longestAnimationMs"],
        "subTextureMappedDisplays": f"{stats['subTextureMappedDisplays']}/{stats['allDisplays']}",
        "checks": stats["checks"],
        "anchorsAllMatch": stats["allAnchorsMatch"],
        "anchors": stats["anchors"],
    }, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
