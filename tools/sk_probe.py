#!/usr/bin/env python3
# 用法：python3 tools/sk_probe.py --help（参数与默认值详见脚本 argparse/顶部常量；资源下载须带 Referer 并校验 CRC32）
"""段一侦察探针：按 LayaAir 1.6 .sk 规格逐字段打点（不是正式 sk_parse.py）。

默认只读取本地已校验的 SF_fuqin_kaishi.sk，不联网、不修改任何已有输入文件。
遇到失同步立即停止，输出卡点前后各 64 字节 hex，并把已完成的打点写入 TSV。
"""
from __future__ import annotations

import argparse
import json
import math
import posixpath
import struct
import sys
import zlib
from pathlib import Path
from typing import Any

DEFAULT_SK = Path("/workspace/assets/web/animate/fuqinyizhou/SF_fuqin_kaishi.sk")
DEFAULT_TRACE = Path("/workspace/docs/sk_probe_trace.tsv")
EXPECTED_SIZE = 142546
EXPECTED_CRC32 = "f15d31ec"
INTERPOLATION_NAMES = {
    0: "Linear", 1: "Quaternion", 2: "Angle", 3: "Radians",
    4: "Matrix4x4", 5: "NoInterpolation", 6: "Bezier", 7: "BezierOffset",
}


class ProbeError(Exception):
    def __init__(self, message: str, offset: int):
        super().__init__(message)
        self.offset = max(0, offset)


def short(v: Any, limit: int = 240) -> str:
    s = json.dumps(v, ensure_ascii=False)
    return s if len(s) <= limit else s[: limit - 3] + "..."


class Cursor:
    def __init__(self, data: bytes, start: int, end: int, section: str, owner: "Probe"):
        self.data = data
        self.start = start
        self.pos = start
        self.end = end
        self.section = section
        self.owner = owner

    @property
    def remaining(self) -> int:
        return self.end - self.pos

    def raw(self, field: str, n: int, code: str | None = None) -> Any:
        off = self.pos
        if n < 0 or off + n > self.end or off + n > len(self.data):
            raise ProbeError(f"{field}: 越界，需 {n}B，字段区剩余 {self.remaining}B", off)
        raw = self.data[off:off + n]
        self.pos += n
        val: Any = raw.hex(" ")
        if code is not None:
            val = struct.unpack("<" + code, raw)[0]
            if isinstance(val, float) and not math.isfinite(val):
                raise ProbeError(f"{field}: 非有限 float32={val}", off)
        self.owner.add_trace(self.section, field, "field", off, n, raw.hex(" "), val)
        self.owner.covered.append((off, off + n))
        return val

    def u8(self, f: str) -> int: return self.raw(f, 1, "B")
    def i8(self, f: str) -> int: return self.raw(f, 1, "b")
    def u16(self, f: str) -> int: return self.raw(f, 2, "H")
    def i16(self, f: str) -> int: return self.raw(f, 2, "h")
    def u32(self, f: str) -> int: return self.raw(f, 4, "I")
    def f32(self, f: str) -> float: return self.raw(f, 4, "f")
    def i32(self, f: str) -> int: return self.raw(f, 4, "i")

    def utf(self, f: str) -> str:
        n_off = self.pos
        n = self.u16(f + ".byteLength")
        off = self.pos
        raw = self.raw(f + ".utf8Bytes", n)
        try:
            text = raw.decode("utf-8") if isinstance(raw, bytes) else bytes.fromhex(raw).decode("utf-8")
        except UnicodeDecodeError as exc:
            raise ProbeError(f"{f}: UTF-8 解码失败: {exc}", off) from exc
        # utf8Bytes 行的 value 暂存 hex 字符串供追溯；用解析后的文本补一行非重叠说明记录（mode=view）。
        self.owner.add_trace(self.section, f, "view", n_off, self.pos - n_off, "", text)
        return text


class Probe:
    def __init__(self, data: bytes):
        self.data = data
        self.trace: list[tuple[str, str, str, int, int, str, Any]] = []
        self.covered: list[tuple[int, int]] = []
        self.warnings: list[str] = []
        self.summary: dict[str, Any] = {}
        self.param_ranges: list[tuple[int, int]] = []

    def add_trace(self, section: str, field: str, mode: str, off: int, size: int, hx: str, value: Any) -> None:
        self.trace.append((section, field, mode, off, size, hx, value))

    def utf(self, c: Cursor, field: str) -> str:
        # Cursor.utf 内 utf8Bytes 的原始 hex 保留在 trace 中，这里直接使用 Cursor.utf。
        return c.utf(field)

    def nonoverlap_coverage(self, upto: int) -> tuple[int, list[tuple[int, int]]]:
        # 只合并主游标实际 field 区间；view 行不进入 covered，故不会重复计数。
        ints = sorted((max(0, a), min(upto, b)) for a, b in self.covered if a < upto and b > 0)
        merged: list[list[int]] = []
        for a, b in ints:
            if merged and a <= merged[-1][1]:
                merged[-1][1] = max(merged[-1][1], b)
            else:
                merged.append([a, b])
        return sum(b - a for a, b in merged), [(a, b) for a, b in merged]

    def run(self) -> dict[str, Any]:
        h = Cursor(self.data, 0, len(self.data), "header", self)
        version = self.utf(h, "version")
        class_name = self.utf(h, "aniClassName")
        str_blob = self.utf(h, "strList")
        str_list = str_blob.split("\n")
        # 对字符串表内部逐个 \n 分隔项做非消费性打点，便于解释 0..200 内名字与分隔符。
        blob_off = next(t[3] for t in reversed(self.trace) if t[1] == "strList.utf8Bytes" and t[2] == "field")
        bpos = blob_off
        for idx, item in enumerate(str_list):
            raw_item = item.encode("utf-8")
            self.add_trace("header.strList.view", f"strList[{idx}]", "view", bpos, len(raw_item), raw_item.hex(" "), item)
            bpos += len(raw_item)
            if idx < len(str_list) - 1:
                sep = self.data[bpos:bpos + 1]
                self.add_trace("header.strList.view", f"strList[{idx}].separator", "view", bpos, 1, sep.hex(" "), "\\n")
                bpos += 1

        ani_count = h.u8("aniCount")
        public_pos = h.u32("publicDataPos")
        public_ext_pos = h.u32("publicExtDataPos")
        use_parent = h.u8("useParent")
        if not (0 < public_pos < public_ext_pos <= len(self.data)):
            raise ProbeError(f"分区偏移非法: public={public_pos}, publicExt={public_ext_pos}, file={len(self.data)}", h.pos)
        if h.pos > public_pos:
            raise ProbeError(f"头部结束 {h.pos} 超过 publicDataPos {public_pos}", h.pos)

        header_summary = {
            "version": version, "aniClassName": class_name, "strListLengthBytes": str_blob.encode("utf-8").__len__(),
            "strListCount": len(str_list), "strList": str_list, "aniCount": ani_count,
            "publicDataPos": public_pos, "publicExtDataPos": public_ext_pos, "useParent": use_parent,
            "headerEnd": h.pos, "isSpineByRuntimeRule": class_name != "Dragon",
        }

        # 动画主表（在 publicDataPos 前顺序读取）
        a = Cursor(self.data, h.pos, public_pos, "animations", self)
        animations: list[dict[str, Any]] = []
        all_lerp_types: dict[str, int] = {}
        for ai in range(ani_count):
            ani_prefix = f"anims[{ai}]"
            name_index = a.u16(ani_prefix + ".nameIndex")
            if name_index >= len(str_list):
                raise ProbeError(f"{ani_prefix}.nameIndex={name_index} 超出 strList {len(str_list)}", a.pos - 2)
            ani_name = str_list[name_index]
            play_time = a.f32(ani_prefix + ".playTime")
            bone_count = a.u8(ani_prefix + ".boneCount")
            if play_time <= 0:
                raise ProbeError(f"{ani_name} playTime={play_time} <= 0", a.pos - 1)
            nodes: list[dict[str, Any]] = []
            ani_kf_count = 0
            ani_lerp_counts: dict[str, int] = {}
            for ni in range(bone_count):
                npre = f"{ani_prefix}.nodes[{ni}]"
                node_name_index = a.i16(npre + ".nameIndex")
                if node_name_index >= len(str_list) or node_name_index < -1:
                    raise ProbeError(f"{npre}.nameIndex={node_name_index} 非法", a.pos - 2)
                node_name = str_list[node_name_index] if node_name_index >= 0 else None
                parent_index = a.i16(npre + ".parentIndex")
                if parent_index != -1 and not (0 <= parent_index < ni):
                    raise ProbeError(f"{npre}.parentIndex={parent_index} 非前向已解析节点（0..{ni - 1}）", a.pos - 2)
                lerp_type = a.u8(npre + ".lerpType")
                if lerp_type not in (0, 1, 2):
                    raise ProbeError(f"{npre}.lerpType={lerp_type} 非 0/1/2", a.pos - 1)
                all_lerp_types[str(lerp_type)] = all_lerp_types.get(str(lerp_type), 0) + 1
                ani_lerp_counts[str(lerp_type)] = ani_lerp_counts.get(str(lerp_type), 0) + 1
                param_offset = a.u32(npre + ".keyframeParamsOffset")

                # 源码：D = new Byte(publicData = buffer[publicPos:publicExtPos]); D.pos = param_offset
                pc = Cursor(self.data, public_pos, public_ext_pos, "publicData", self)
                pc.pos = public_pos + param_offset
                if pc.pos + 2 > public_ext_pos:
                    raise ProbeError(f"{npre}.keyframeParamsOffset={param_offset} 超出公共参数区", pc.pos)
                width = pc.u16(f"{npre}.publicParams(@rel {param_offset}).keyframeWidth")
                interpolation_ids: list[int] = []
                if lerp_type in (0, 1):
                    for k in range(width):
                        mid = pc.u8(f"{npre}.publicParams.interpolation[{k}]")
                        if mid not in INTERPOLATION_NAMES:
                            raise ProbeError(f"{npre} 插值编号 {mid} 不在 0..7", pc.pos - 1)
                        interpolation_ids.append(mid)
                self.param_ranges.append((public_pos + param_offset, pc.pos))

                private_len = a.u16(npre + ".privateDataLen")
                private_off = a.pos
                if private_len:
                    private_bytes = self.data[private_off:private_off + private_len]
                    if len(private_bytes) != private_len:
                        raise ProbeError(f"{npre}.privateData 截断", private_off)
                a.raw(npre + ".privateData", private_len)
                keyframe_count = a.u16(npre + ".keyframeCount")
                keyframes: list[dict[str, Any]] = []
                start_time = 0.0
                prev_start = -1.0
                for ki in range(keyframe_count):
                    kpre = f"{npre}.kf[{ki}]"
                    duration = a.f32(kpre + ".duration")
                    if duration < 0:
                        raise ProbeError(f"{kpre}.duration={duration} < 0", a.pos - 4)
                    if start_time < prev_start:
                        raise ProbeError(f"{kpre}.startTime 非单调", a.pos - 4)
                    prev_start = start_time
                    inter_data: list[float] | None = None
                    if lerp_type == 2:
                        inter_len = a.u8(kpre + ".interDataLength")
                        if inter_len == 0:
                            raise ProbeError(f"{kpre} lerpType=2 但 interDataLength=0", a.pos - 1)
                        first = a.f32(kpre + ".interData[0]")
                        if first == 254:
                            inter_data = [5 - 5] * width  # 全线性：源码填 0
                        elif first == 255:
                            inter_data = [5] * width  # 全不插值：源码填 5
                        else:
                            inter_data = [first]
                            for m in range(1, inter_len):
                                inter_data.append(a.f32(f"{kpre}.interData[{m}]"))
                    values = []
                    for k in range(width):
                        values.append(a.f32(f"{kpre}.data[{k}]"))
                    keyframes.append({
                        "startTime": round(start_time, 6), "duration": duration,
                        "interpolationData": inter_data, "data": values,
                    })
                    start_time += duration
                nodes.append({
                    "nameIndex": node_name_index, "name": node_name, "parentIndex": parent_index,
                    "lerpType": lerp_type, "keyframeParamsOffset": param_offset, "keyframeWidth": width,
                    "interpolationIds": interpolation_ids, "privateDataOffset": private_off, "privateDataLen": private_len,
                    "keyframeCount": keyframe_count, "keyframes": keyframes,
                })
                ani_kf_count += keyframe_count
            animations.append({
                "index": ai, "nameIndex": name_index, "name": ani_name, "playTimeMs": play_time,
                "boneCountNodes": bone_count, "keyframesTotal": ani_kf_count, "lerpTypeNodes": ani_lerp_counts,
                "nodes": nodes, "endOffset": a.pos,
            })
        if a.pos != public_pos:
            raise ProbeError(f"动画主表结束于 {a.pos}，未精确对齐 publicDataPos={public_pos}", a.pos)

        # 公共扩展区（相对切片从头顺序读到文件尾）
        x = Cursor(self.data, public_ext_pos, len(self.data), "publicExt", self)
        texture_count = x.i32("textures.count")
        if texture_count < 0:
            raise ProbeError(f"textures.count={texture_count} 为负", x.pos - 4)
        tex_names_raw = self.utf(x, "textures.names")
        tex_names = tex_names_raw.split("\n")
        if len(tex_names) < texture_count * 2:
            raise ProbeError(f"纹理名数组长度 {len(tex_names)} < 2*{texture_count}", x.pos)
        textures = []
        for i in range(texture_count):
            vals = [x.f32(f"textures[{i}].rect{j}") for j in range(8)]
            textures.append({"sourceTexture": tex_names[2 * i], "subTexture": tex_names[2 * i + 1], "rectAndFrame": vals})

        section_count = x.u16("aniSections.count")
        ani_sections = []
        for i in range(section_count):
            vals = [x.u16(f"aniSections[{i}].section{j}") for j in range(4)]
            ani_sections.append(vals)
            if vals[0] + vals[1] + vals[2] + vals[3] != animations[i]["boneCountNodes"] if i < len(animations) else True:
                self.warnings.append(f"aniSection[{i}] 四段和 {vals} 与动画 node 数不一致")

        bone_count = x.i16("bones.count")
        if bone_count < 0:
            raise ProbeError(f"bones.count={bone_count} 为负", x.pos - 2)
        bones = []
        bone_dic: dict[str, int] = {}
        for i in range(bone_count):
            bpre = f"bones[{i}]"
            name = self.utf(x, bpre + ".name")
            parent_name = self.utf(x, bpre + ".parentName")
            length = x.f32(bpre + ".length")
            no_inherit_rot = x.u8(bpre + ".disableInheritRotation")
            no_inherit_scale = x.u8(bpre + ".disableInheritScale")
            if name in bone_dic:
                raise ProbeError(f"骨骼重名 {name}", x.pos)
            if parent_name and parent_name != "null" and parent_name not in bone_dic:
                self.warnings.append(f"bone {name} 的父名 {parent_name} 尚未在先前骨骼中建立（源码会退为 mRootBone）")
            parent_index = bone_dic.get(parent_name, -1) if parent_name not in ("", "null") else -1
            bone_dic[name] = i
            bones.append({"index": i, "name": name, "parentName": parent_name, "parentIndex": parent_index,
                          "length": length, "disableInheritRotation": no_inherit_rot, "disableInheritScale": no_inherit_scale})

        matrix_data_len = x.u16("srcTransforms.matrixDataLen")
        matrix_data_byte_len = x.u16("srcTransforms.byteLengthField")
        if matrix_data_len not in (6, 8):
            raise ProbeError(f"tMatrixDataLen={matrix_data_len} 非 6 或 8", x.pos - 4)
        transform_count = matrix_data_byte_len // matrix_data_len
        if matrix_data_byte_len % matrix_data_len != 0:
            raise ProbeError("srcTransforms 长度字段不能被 matrixDataLen 整除", x.pos - 2)
        src_transforms = []
        for i in range(transform_count):
            vals = [x.f32(f"srcTransforms[{i}].v{j}") for j in range(matrix_data_len)]
            src_transforms.append(vals)
        if transform_count != bone_count:
            self.warnings.append(f"初始 Transform 数 {transform_count} != 骨骼数 {bone_count}")

        # IK 约束
        ik_count = x.u16("ik.count")
        for i in range(ik_count):
            p = f"ik[{i}]"
            for j in range(x.u16(p + ".boneCount")):
                self.utf(x, f"{p}.boneNames[{j}]")
                x.i16(f"{p}.boneIndexs[{j}]")
            self.utf(x, p + ".name")
            self.utf(x, p + ".targetBoneName")
            x.i16(p + ".targetBoneIndex")
            x.f32(p + ".bendDirection")
            x.f32(p + ".mix")

        # Transform 约束
        tf_count = x.u16("tf.count")
        for i in range(tf_count):
            p = f"tf[{i}]"
            for j in range(x.u16(p + ".boneCount")):
                x.i16(f"{p}.boneIndexs[{j}]")
            self.utf(x, p + ".name")
            x.i16(p + ".targetIndex")
            for f in ["rotateMix", "translateMix", "scaleMix", "shearMix", "offsetRotation",
                      "offsetX", "offsetY", "offsetScaleX", "offsetScaleY", "offsetShearY"]:
                x.f32(f"{p}.{f}")

        # Path 约束
        path_count = x.u16("path.count")
        for i in range(path_count):
            p = f"path[{i}]"
            self.utf(x, p + ".name")
            for j in range(x.u16(p + ".boneCount")):
                x.i16(f"{p}.bones[{j}]")
            for f in ["target", "positionMode", "spacingMode", "rotateMode"]:
                self.utf(x, f"{p}.{f}")
            for f in ["offsetRotation", "position", "spacing", "rotateMix", "translateMix"]:
                x.f32(f"{p}.{f}")

        # Deform 顶点动画
        deform_ani_len = x.i16("deform.count")
        if deform_ani_len < 0:
            raise ProbeError("deform.count 为负", x.pos - 2)
        for i in range(deform_ani_len):
            p = f"deform[{i}]"
            for j in range(x.u8(p + ".skinCount")):
                sp = f"{p}.skin[{j}]"
                self.utf(x, sp + ".skinName")
                for k in range(x.i16(sp + ".slotCount")):
                    ssp = f"{sp}.slot[{k}]"
                    for m in range(x.i16(ssp + ".displayCount")):
                        dp = f"{ssp}.display[{m}]"
                        x.i16(dp + ".slotIndex")
                        self.utf(x, dp + ".attachment")
                        for n in range(x.i16(dp + ".timeCount")):
                            tp = f"{dp}.time[{n}]"
                            x.u8(tp + ".tween")
                            x.f32(tp + ".time")
                            for q in range(x.i16(tp + ".vertexCount")):
                                x.f32(tp + f".vertices[{q}]")

        # DrawOrder 动画
        draw_order_len = x.i16("drawOrder.count")
        if draw_order_len < 0:
            raise ProbeError("drawOrder.count 为负", x.pos - 2)
        for i in range(draw_order_len):
            p = f"drawOrder[{i}]"
            for j in range(x.i16(p + ".timeCount")):
                tp = f"{p}.time[{j}]"
                x.f32(tp + ".time")
                for k in range(x.i16(tp + ".drawOrderCount")):
                    x.i16(tp + f".drawOrder[{k}]")

        # Event 动画（1.6.0 无 audioValue，仅 1.7.0 _isParseAudio=true）
        event_len = x.i16("events.count")
        if event_len < 0:
            raise ProbeError("events.count 为负", x.pos - 2)
        for i in range(event_len):
            p = f"events[{i}]"
            for j in range(x.i16(p + ".eventCount")):
                ep = f"{p}.event[{j}]"
                self.utf(x, ep + ".name")
                x.i32(ep + ".intValue")
                x.f32(ep + ".floatValue")
                self.utf(x, ep + ".stringValue")
                x.f32(ep + ".time")

        attachment_len = x.i16("attachmentNames.count")
        if attachment_len < 0:
            raise ProbeError("attachmentNames.count 为负", x.pos - 2)
        attachments = [self.utf(x, f"attachmentNames[{i}]") for i in range(attachment_len)]

        slot_count = x.i16("slots.count")
        if slot_count < 0:
            raise ProbeError("slots.count 为负", x.pos - 2)
        slots = []
        for i in range(slot_count):
            sp = f"slots[{i}]"
            name = self.utf(x, sp + ".name")
            parent = self.utf(x, sp + ".parent")
            attachment_name = self.utf(x, sp + ".attachmentName")
            display_index = x.i16(sp + ".displayIndex")
            blend_type = 1 if ("_bl_add" in parent or "_bl_add" in name) else 0
            if "_blend_" in name:
                try: blend_type = int(name.split("_blend_", 1)[1])
                except ValueError: pass
            slots.append({"index": i, "name": name, "parent": parent, "attachmentName": attachment_name,
                          "displayIndex": display_index, "blendTypeByRuntimeRule": blend_type})

        name_table_str = self.utf(x, "skinNameTable")
        name_table = name_table_str.split("\n") if name_table_str else []
        name_cursor = 0

        def take_name() -> str:
            nonlocal name_cursor
            if name_cursor >= len(name_table):
                raise ProbeError("skinNameTable 下标越界", x.pos)
            v = name_table[name_cursor]
            name_cursor += 1
            return v

        skin_count = x.u8("skins.count")
        skins = []
        display_count_total = 0
        for i in range(skin_count):
            sp = f"skins[{i}]"
            skin_name = take_name()
            slot_items = []
            for j in range(x.u8(sp + ".slotCount")):
                slp = f"{sp}.slot[{j}]"
                slot_name = take_name()
                displays = []
                for k in range(x.u8(slp + ".displayCount")):
                    dp = f"{slp}.display[{k}]"
                    disp_name = take_name()
                    att_name = take_name()
                    transform = [x.f32(dp + f".transform[{t}]") for t in range(6)]
                    width = x.f32(dp + ".width")
                    height = x.f32(dp + ".height")
                    dtype = x.u8(dp + ".type")
                    ver_len = x.u16(dp + ".verLen")
                    bone_ids = [x.u16(dp + f".bones[{q}]") for q in range(x.u16(dp + ".bonesCount"))]
                    uvs = [x.f32(dp + f".uvs[{q}]") for q in range(x.u16(dp + ".uvCount"))]
                    weights = [x.f32(dp + f".weights[{q}]") for q in range(x.u16(dp + ".weightCount"))]
                    triangles = [x.u16(dp + f".triangles[{q}]") for q in range(x.u16(dp + ".triangleCount"))]
                    vertices = [x.f32(dp + f".vertices[{q}]") for q in range(x.u16(dp + ".vertexCount"))]
                    lengths = [x.f32(dp + f".lengths[{q}]") for q in range(x.u16(dp + ".lengthsCount"))]
                    displays.append({"name": disp_name, "attachmentName": att_name, "transform": transform,
                                     "width": width, "height": height, "type": dtype, "verLen": ver_len,
                                     "bonesCount": len(bone_ids), "uvCount": len(uvs), "weightCount": len(weights),
                                     "triangleCount": len(triangles), "vertexCount": len(vertices),
                                     "lengthsCount": len(lengths)})
                    display_count_total += 1
                slot_items.append({"name": slot_name, "displayCount": len(displays)})
            skins.append({"name": skin_name, "slotCount": len(slot_items)})

        y_reverse = x.u8("yReverse")
        remaining = x.remaining
        if remaining != 0:
            raise ProbeError(f"公共扩展区读完后仍有 {remaining} 字节未解释", x.pos)
        if x.pos != len(self.data):
            raise ProbeError(f"未精确读到文件尾：pos={x.pos}, size={len(self.data)}", x.pos)

        # 外部贴图映射检查（区分 APK entries.tsv 与网页资源清单）
        src_names = sorted({t["sourceTexture"] for t in textures})
        resource_base = "res/assets/animate/fuqinyizhou/"
        full_png_paths = [posixpath.normpath(resource_base + s) for s in src_names]
        entries_hits = []
        web_hits = []
        entries_file = Path("/workspace/data/entries.tsv")
        web_file = Path("/workspace/data/web_assets.tsv")
        if entries_file.exists():
            lines = entries_file.read_text(encoding="utf-8", errors="replace").splitlines()
            for p in full_png_paths:
                if any(p in line for line in lines):
                    entries_hits.append(p)
        if web_file.exists():
            lines = set(web_file.read_text(encoding="utf-8", errors="replace").splitlines())
            web_hits = [p for p in full_png_paths if p in lines]
        local_png = Path("/workspace/assets/web/animate/fuqinyizhou/SF_fuqin_kaishi.png")
        png_crc = f"{zlib.crc32(local_png.read_bytes()) & 0xffffffff:08x}" if local_png.exists() else None
        version_hash = None
        vj = Path("/workspace/work/m0/version.json")
        if vj.exists():
            version_hash = json.loads(vj.read_text()).get(full_png_paths[0]) if full_png_paths else None

        # 参数区覆盖检查（描述子可能被不同节点共享，故按区间并集而不是读取次数计）
        p_ints = sorted(self.param_ranges)
        merged_p: list[list[int]] = []
        for a0, b0 in p_ints:
            if merged_p and a0 <= merged_p[-1][1]:
                merged_p[-1][1] = max(merged_p[-1][1], b0)
            else:
                merged_p.append([a0, b0])
        param_covered_bytes = sum(b0 - a0 for a0, b0 in merged_p)
        cov200, merged_cov200 = self.nonoverlap_coverage(200)

        self.summary = {
            "ok": True,
            "fileBytes": len(self.data), "crc32": f"{zlib.crc32(self.data) & 0xffffffff:08x}",
            "header": header_summary,
            "animations": [{
                "name": a0["name"], "playTimeMs": a0["playTimeMs"], "nodeCount": a0["boneCountNodes"],
                "keyframeCountSum": a0["keyframesTotal"], "lerpTypeNodes": a0["lerpTypeNodes"], "endOffset": a0["endOffset"],
            } for a0 in animations],
            "animationTableEnd": a.pos, "publicDataSize": public_ext_pos - public_pos,
            "publicParamReferencedUniqueBytes": param_covered_bytes,
            "publicParamUnreferencedBytes": (public_ext_pos - public_pos) - param_covered_bytes,
            "publicParamRangeUnion": merged_p,
            "aniSections": ani_sections,
            "publicExt": {
                "texturePairs": texture_count, "uniqueSourceTextures": src_names,
                "allSourceTextureNames": [t["sourceTexture"] for t in textures],
                "bones": bone_count, "slots": slot_count, "skins": skin_count,
                "displaysTotal": display_count_total, "nameTableStrings": len(name_table),
                "nameTableConsumed": name_cursor, "srcTransformCount": transform_count,
                "ikCount": ik_count, "tfCount": tf_count, "pathCount": path_count,
                "deformCount": deform_ani_len, "drawOrderCount": draw_order_len,
                "eventCount": event_len, "attachmentNameCount": attachment_len,
                "yReverse": y_reverse, "endOffset": x.pos, "remainingBytes": remaining,
            },
            "textureMapping": {
                "fullPngPaths": full_png_paths, "entriesTsvHits": entries_hits,
                "webAssetsTsvHits": web_hits, "localPngCrc32": png_crc, "versionJsonHash": version_hash,
            },
            "first200NonoverlapCoveredBytes": cov200,
            "first200NonoverlapIntervals": merged_cov200,
            "lerpTypeNodeTotals": all_lerp_types,
            "warnings": self.warnings,
            "traceRows": len(self.trace),
            "note": "frameRate 不作为序列化字段出现在 1.6.0 parse；Templet.parseData 的 playbackRate 参数默认 30。",
        }
        return self.summary

    def write_trace(self, path: Path) -> None:
        path.parent.mkdir(parents=True, exist_ok=True)
        with path.open("w", encoding="utf-8") as f:
            f.write("seq\tsection\tfield\tmode\toffset\tsize\thex\tvalue\n")
            for seq, (sec, field, mode, off, size, hx, value) in enumerate(self.trace):
                val_s = value if isinstance(value, str) and mode == "field" and len(value) <= 200 else json.dumps(value, ensure_ascii=False)
                if isinstance(value, str) and mode == "field" and len(value) <= 200:
                    val_s = value
                val_s = str(val_s).replace("\t", "\\t").replace("\n", "\\n").replace("\r", "\\r")
                f.write(f"{seq}\t{sec}\t{field}\t{mode}\t{off}\t{size}\t{hx}\t{val_s}\n")

    def context(self, center: int) -> dict[str, Any]:
        lo, hi = max(0, center - 64), min(len(self.data), center + 64)
        hx = self.data[lo:hi].hex(" ")
        # 每行 16 字节，标记中心偏移位置
        lines = []
        for row in range(lo - lo % 16, hi, 16):
            prefix = ">>" if row <= center < row + 16 else "  "
            lines.append(f"{prefix} {row:08d} (0x{row:06x}): {self.data[row:row + 16].hex(' ')}")
        return {"centerOffset": center, "start": lo, "end": hi, "hex": hx, "hexDump": "\n".join(lines)}


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("input", nargs="?", type=Path, default=DEFAULT_SK)
    ap.add_argument("--trace", type=Path, default=DEFAULT_TRACE, help="逐字段打点 TSV 输出路径")
    ap.add_argument("--skip-crc-check", action="store_true", help="仅用于损坏副本止损测试；跳过文件大小和 CRC32 预检")
    args = ap.parse_args()
    data = args.input.read_bytes()
    probe = Probe(data)
    try:
        if not args.skip_crc_check:
            if len(data) != EXPECTED_SIZE:
                raise ProbeError(f"文件大小 {len(data)} != 预期 {EXPECTED_SIZE}", min(len(data), EXPECTED_SIZE))
            crc = f"{zlib.crc32(data) & 0xffffffff:08x}"
            if crc != EXPECTED_CRC32:
                raise ProbeError(f"CRC32 {crc} != {EXPECTED_CRC32}", 0)
        summary = probe.run()
    except ProbeError as exc:
        probe.write_trace(args.trace)
        ctx = probe.context(exc.offset)
        print(f"[DESYNC] STOP: {exc}", file=sys.stderr)
        print(f"[DESYNC] 卡点偏移={exc.offset} (0x{exc.offset:x})，上下文范围 [{ctx['start']},{ctx['end']})", file=sys.stderr)
        print(ctx["hexDump"], file=sys.stderr)
        print(f"[DESYNC] 已写入中断前打点 {len(probe.trace)} 行到 {args.trace}", file=sys.stderr)
        return 2
    probe.write_trace(args.trace)
    print(json.dumps(summary, ensure_ascii=False, indent=2))
    print(f"[OK] 打点 {len(probe.trace)} 行写入 {args.trace}", file=sys.stderr)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
