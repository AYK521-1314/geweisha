#!/usr/bin/env python3
# 用法：python3 tools/js_index.py --help（参数与默认值详见脚本 argparse/顶部常量；资源下载须带 Referer 并校验 CRC32）
"""M0-2: 从 main.min.js / main.pretty.js 提取 class 名、行号、所在函数及 Scene 列表。

输出（均无表头，沿用项目 TSV 约定）：
data/web_js_index.tsv: class_name \t line(pretty) \t enclosing_function \t extends \t orig_line \t orig_char_offset
data/web_scenes.tsv:   class_name \t extends \t line(pretty) \t resNames \t enclosing_function
"""
import csv
import os
import re

M0_DIR = "/workspace/work/m0"
RAW_JS = os.path.join(M0_DIR, "sgsGame.sgs_zip/main.min.js")
PRETTY_JS = os.path.join(M0_DIR, "main.pretty.js")
OUT_INDEX = "/workspace/data/web_js_index.tsv"
OUT_SCENES = "/workspace/data/web_scenes.tsv"

CLASS_LINE_RE = re.compile(r"^\s*class\s+([A-Za-z0-9_$]+)(?:\s+extends\s+([A-Za-z0-9_.$]+))?")
RAW_CLASS_RE = re.compile(r"\bclass\s+([A-Za-z0-9_$]+)(?:\s+extends\s+([A-Za-z0-9_.$]+))?")


def mask_strings_and_comments(line, state):
    """屏蔽单行字符串/注释内容，避免括号与关键字干扰；state 记录跨行块注释/模板串。"""
    out = []
    i, n = 0, len(line)
    mode = state.get("mode")  # None, 'block', 'tmpl'
    while i < n:
        ch = line[i]
        nxt = line[i + 1] if i + 1 < n else ""
        if mode == "block":
            if ch == "*" and nxt == "/":
                mode = None
                i += 2
            else:
                i += 1
            continue
        if mode == "tmpl":
            if ch == "\\":
                i += 2
                continue
            if ch == "`":
                mode = None
            i += 1
            continue
        if ch == "/" and nxt == "*":
            mode = "block"
            i += 2
            continue
        if ch == "/" and nxt == "/":
            break
        if ch in ("'", '"'):
            q = ch
            i += 1
            while i < n:
                if line[i] == "\\":
                    i += 2
                    continue
                if line[i] == q:
                    i += 1
                    break
                i += 1
            out.append(" ")
            continue
        if ch == "`":
            mode = "tmpl"
            i += 1
            continue
        out.append(ch)
        i += 1
    state["mode"] = mode
    return "".join(out)


FUNC_NAME_PATTERNS = [
    (re.compile(r"\b(?:var|let|const)\s+([A-Za-z0-9_$]+)\s*=\s*(?:async\s+)?function\s*\b"), 1),
    (re.compile(r"\bfunction\s+([A-Za-z0-9_$]+)\s*\("), 1),
    (re.compile(r"^\s*(?:static\s+|async\s+|get\s+|set\s+)*([A-Za-z0-9_$]+)\s*\([^;]*?\)\s*(?:\{\s*$)"), 1),
]


def line_function_open_braces(masked):
    """返回该行开启函数作用域的 '{' 列位置及函数名列表。"""
    res = []
    for rx, gi in FUNC_NAME_PATTERNS:
        for m in rx.finditer(masked):
            name = m.group(gi)
            # 找到该函数头之后对应的第一个 '{'（方法匹配已含在末尾，function 正则向后找 {）
            bpos = masked.find("{", m.end() - 1)
            if bpos != -1:
                res.append((bpos, name))
    # 箭头函数带块体
    for m in re.finditer(r"(?:\([^)]*\)|[A-Za-z0-9_$]+)\s*=>\s*\{", masked):
        res.append((m.end() - 1, "<arrow>"))
    # 去重同一列
    d = {}
    for pos, name in res:
        d.setdefault(pos, name)
    return sorted(d.items())


def main():
    raw = open(RAW_JS, encoding="utf-8").read()
    raw_classes = list(RAW_CLASS_RE.finditer(raw))
    raw_res_names = []
    for i, m in enumerate(raw_classes):
        end = raw_classes[i + 1].start() if i + 1 < len(raw_classes) else min(len(raw), m.end() + 200000)
        body = raw[m.start():end]
        rn = re.search(r"this\.resNames\s*=\s*(\[[^\]]*\])", body)
        raw_res_names.append(rn.group(1) if rn else "")

    lines = open(PRETTY_JS, encoding="utf-8").read().split("\n")
    pretty_classes = []
    for ln_no, line in enumerate(lines, 1):
        m = CLASS_LINE_RE.match(line)
        if m:
            pretty_classes.append((ln_no, m.group(1), m.group(2) or "", line.index("class")))

    print("raw class count:", len(raw_classes), "pretty line-start class count:", len(pretty_classes))
    assert len(raw_classes) == len(pretty_classes) == 11758, (len(raw_classes), len(pretty_classes))
    for (ln, name, ext, _), rm in zip(pretty_classes, raw_classes):
        assert name == rm.group(1), ("order mismatch", name, rm.group(1))

    # 逐行维护花括号深度与函数栈，计算每个 class 所在函数
    depth = 0
    func_stack = []  # (open_depth, name)
    enclosing_by_line = {}
    state = {"mode": None}
    for ln_no, line in enumerate(lines, 1):
        masked = mask_strings_and_comments(line, state)
        events = []
        for cpos, fname in line_function_open_braces(masked):
            events.append((cpos, "func", fname))
        for ci, ch in enumerate(masked):
            if ch == "{":
                events.append((ci, "open", None))
            elif ch == "}":
                events.append((ci, "close", None))
        events.sort(key=lambda x: (x[0], 0 if x[1] == "close" else 1))
        func_at_pos = {pos: name for pos, name in line_function_open_braces(masked)}
        for pos, kind, name in events:
            if kind == "close":
                depth -= 1
                while func_stack and func_stack[-1][0] > depth:
                    func_stack.pop()
            elif kind == "open":
                depth += 1
                if pos in func_at_pos:
                    func_stack.append((depth, func_at_pos[pos]))
        if CLASS_LINE_RE.match(line):
            # class 自身 '{' 已在上面推入 depth；其父函数作用域是栈中最近的不属于 class 的函数
            enclosing_by_line[ln_no] = func_stack[-1][1] if func_stack else "<top-level>"
        # 注：若类定义在类方法内，func_stack 栈顶即该方法

    rows = []
    scene_rows = []
    for idx, (ln, name, ext, _) in enumerate(pretty_classes):
        enc_fn = enclosing_by_line.get(ln, "Sgs")
        rm = raw_classes[idx]
        rows.append((name, ln, enc_fn, ext, 1, rm.start()))
        if name.endswith("Scene"):
            scene_rows.append((name, ext, ln, raw_res_names[idx], enc_fn))

    with open(OUT_INDEX, "w", encoding="utf-8", newline="") as f:
        csv.writer(f, delimiter="\t", lineterminator="\n").writerows(rows)
    with open(OUT_SCENES, "w", encoding="utf-8", newline="") as f:
        csv.writer(f, delimiter="\t", lineterminator="\n").writerows(scene_rows)
    print("wrote", OUT_INDEX, len(rows), "and", OUT_SCENES, len(scene_rows))
    from collections import Counter
    print("top enclosing functions:", Counter(r[2] for r in rows).most_common(8))


if __name__ == "__main__":
    main()
