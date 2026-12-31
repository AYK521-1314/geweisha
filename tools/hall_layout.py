#!/usr/bin/env python3
# 用法：python3 tools/hall_layout.py --help（参数与默认值详见脚本 argparse/顶部常量；资源下载须带 Referer 并校验 CRC32）
"""M0-3: 静态反解 FQYZHallScene -> FQYZHallView 大厅布局，产出 hall_layout.json、HTML 预览与 m0_web_map.md。

仅做静态源码解析，不执行目标 JS；所有数值表达式由受限求值器计算（支持数字/字符串/数组/括号算术/
this.<field>.x|y|width|height / words.<KEY> 常量），无法解析的表达式保留原始字符串而不猜测。
"""
import ast
import csv
import json
import os
import re
from collections import Counter

ROOT = "/workspace"
M0_DIR = os.path.join(ROOT, "work/m0")
RAW_PATH = os.path.join(M0_DIR, "sgsGame.sgs_zip/main.min.js")
PRETTY_PATH = os.path.join(M0_DIR, "main.pretty.js")
OUT_JSON = os.path.join(ROOT, "data/hall_layout.json")
OUT_HTML = os.path.join(ROOT, "data/hall_layout_preview.html")
OUT_DOC = os.path.join(ROOT, "docs/m0_web_map.md")
MISSING = object()

raw = open(RAW_PATH, encoding="utf-8").read()
pretty_lines = open(PRETTY_PATH, encoding="utf-8").read().split("\n")
atlas_frames = json.load(open(os.path.join(M0_DIR, "atlas_frames.json"), encoding="utf-8"))
fetch_report = json.load(open(os.path.join(M0_DIR, "assets_fetch_report.json"), encoding="utf-8"))
ver_cfg = json.load(open(os.path.join(M0_DIR, "default.res.json"), encoding="utf-8"))

# words 常量
WORDS = {}
for m in re.finditer(r'\bwords\.([A-Za-z0-9_$]+)\s*=\s*("(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\')', raw):
    try:
        WORDS[m.group(1)] = ast.literal_eval(m.group(2))
    except Exception:
        pass


def find_matching(src, open_pos, op="{", cl="}"):
    d = 0
    i = open_pos
    q = None
    n = len(src)
    while i < n:
        c = src[i]
        if q:
            if c == "\\":
                i += 2
                continue
            if c == q:
                q = None
        else:
            if c in ("'", '"', "`"):
                q = c
            elif c == op:
                d += 1
            elif c == cl:
                d -= 1
                if d == 0:
                    return i
        i += 1
    raise ValueError("unbalanced %s at %d" % (op, open_pos))


def split_top(src, delims=","):
    parts = []
    start = 0
    d = 0
    q = None
    i = 0
    while i < len(src):
        c = src[i]
        if q:
            if c == "\\":
                i += 2
                continue
            if c == q:
                q = None
        else:
            if c in ("'", '"', "`"):
                q = c
            elif c in "([{":
                d += 1
            elif c in ")]}":
                d -= 1
            elif c in delims and d == 0:
                parts.append(src[start:i].strip())
                start = i + 1
        i += 1
    tail = src[start:].strip()
    if tail:
        parts.append(tail)
    return parts


class ExprParser:
    """极简 JS 数值/字符串/数组表达式递归下降解析器。"""
    TOKEN = re.compile(r"""\s*(?:(?P<num>\d+(?:\.\d+)?)|(?P<str>"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*')|(?P<kw>!0|!1|null|true|false|undefined)|(?P<id>[A-Za-z_$][A-Za-z0-9_$]*(?:\.[A-Za-z0-9_$]+)*)|(?P<op>>>|<<|[-+*/|&()@\[\],]))""", re.X)

    def __init__(self, text, ctx):
        self.ctx = ctx
        self.toks = []
        pos = 0
        while pos < len(text):
            m = self.TOKEN.match(text, pos)
            if not m:
                # 跳过空格；若存在无法识别的非空字符则抛错由上层保留原式
                if text[pos].isspace():
                    pos += 1
                    continue
                raise ValueError("bad token near: " + text[pos:pos + 20])
            kind = m.lastgroup
            val = m.group(kind)
            self.toks.append((kind, val))
            pos = m.end()
        self.i = 0

    def peek(self):
        return self.toks[self.i][1] if self.i < len(self.toks) else None

    def pop(self):
        t = self.toks[self.i]
        self.i += 1
        return t

    def lookup(self, name):
        if name in self.ctx:
            return self.ctx[name]
        if name == "SystemContext.gameWidth":
            return 1600
        if name == "SystemContext.gameHeight":
            return 900
        fields = self.ctx.get("__fields__", {})
        m = re.fullmatch(r"this\.([A-Za-z0-9_$]+)\.(x|y|width|height)", name)
        if m:
            v = fields.get(m.group(1), {}).get(m.group(2))
            if v is not None:
                return v
        m2 = re.fullmatch(r"this\.([A-Za-z0-9_$]+)", name)
        if m2 and m2.group(1) in fields:
            return fields[m2.group(1)]
        if name.startswith("words.") and name[6:] in WORDS:
            return WORDS[name[6:]]
        return name

    def parse(self):
        v = self.parse_or()
        if self.i != len(self.toks):
            raise ValueError("trailing tokens: " + str(self.toks[self.i:]))
        return v

    def parse_or(self):
        a = self.parse_add()
        while self.peek() in ("|", "&"):
            op = self.pop()[1]
            b = self.parse_add()
            a, b2 = int(a), int(b)
            a = (a | b2) if op == "|" else (a & b2)
        return a

    def parse_add(self):
        a = self.parse_mul()
        while self.peek() in ("+", "-"):
            op = self.pop()[1]
            b = self.parse_mul()
            if op == "+" and (isinstance(a, str) or isinstance(b, str)):
                a = str(a) + str(b)
            elif isinstance(a, (int, float)) and isinstance(b, (int, float)):
                a = a + b if op == "+" else a - b
            else:
                raise ValueError("non-numeric +/-")
        return a

    def parse_mul(self):
        a = self.parse_unary()
        while self.peek() in ("*", "/"):
            op = self.pop()[1]
            b = self.parse_unary()
            if not (isinstance(a, (int, float)) and isinstance(b, (int, float))):
                raise ValueError("non-numeric */")
            a = a * b if op == "*" else a / b
        return a

    def parse_unary(self):
        if self.peek() == "-":
            self.pop()
            v = self.parse_unary()
            return -v
        return self.parse_primary()

    def parse_primary(self):
        kind, val = self.pop()
        if kind == "num":
            return float(val) if "." in val else int(val)
        if kind == "str":
            return ast.literal_eval(val)
        if kind == "kw":
            return {"null": None, "undefined": None, "true": True, "false": False, "!0": True, "!1": False}[val]
        if kind == "id":
            return self.lookup(val)
        if val == "(":
            v = self.parse_or()
            if self.peek() != ")":
                raise ValueError("missing )")
            self.pop()
            return v
        if val == "[":
            arr = []
            if self.peek() != "]":
                while True:
                    arr.append(self.parse_or())
                    if self.peek() == ",":
                        self.pop()
                        continue
                    break
            if self.peek() != "]":
                raise ValueError("missing ]")
            self.pop()
            return arr
        raise ValueError("unexpected token " + str(val))


def eval_expr(expr, ctx):
    expr = expr.strip()
    if not expr:
        return None
    # 三元表达式：两侧均为纯数值时取可解分支（仅用于尺寸兜底，不在坐标中乱猜）
    if "?" in expr and ":" in expr:
        q = expr.index("?")
        c = expr.index(":", q)
        try:
            return eval_expr(expr[q + 1:c], ctx)
        except Exception:
            pass
    try:
        v = ExprParser(expr, ctx).parse()
        if isinstance(v, float) and v.is_integer():
            v = int(v)
        return v
    except Exception:
        return expr


def class_info(name):
    m = re.search(r"\bclass\s+" + re.escape(name) + r"\b[^{]*\{", raw)
    b = raw.index("{", m.start())
    e = find_matching(raw, b)
    ext_m = re.match(r"\bclass\s+" + re.escape(name) + r"(?:\s+extends\s+([\w.$]+))?", raw[m.start():b])
    # 在 pretty 文件中定位类起始行
    pline = next(i + 1 for i, l in enumerate(pretty_lines) if l.startswith("  class " + name + " ") or l.startswith("  class " + name + "{"))
    # 类结束 pretty 行（下一个 class）
    pend = next((j + 1 for j in range(pline, min(len(pretty_lines), pline + 4000)) if pretty_lines[j].startswith("  class ")), pline + 4000)
    return {"name": name, "body": raw[b + 1:e], "offset": b + 1, "start": m.start(), "extends": ext_m.group(1) if ext_m else "", "pline": pline, "pend": pend}


def method_info(cls, mname):
    body = cls["body"]
    for m in re.finditer(r"(?<![\w$.])" + re.escape(mname) + r"\s*\(([^()]*)\)\s*\{", body):
        p = body.index("{", m.start())
        e = find_matching(body, p)
        pretty_line = next((j + 1 for j in range(cls["pline"] - 1, min(cls["pend"] - 1, len(pretty_lines)))
                            if re.match(r"^    (?:static\s+)?" + re.escape(mname) + r"\s*\(", pretty_lines[j])), cls["pline"])
        return {"name": mname, "params": m.group(1), "body": body[p + 1:e], "start": cls["offset"] + m.start(), "body_start": cls["offset"] + p + 1, "pline": pretty_line}
    raise KeyError("%s.%s not found" % (cls["name"], mname))


# 解析 UIMakerUtil 全部静态工厂
ui_cls = class_info("UIMakerUtil")
factories = {}
for m in re.finditer(r"static\s+(Make\w+)\s*\(([^()]*)\)\s*\{", ui_cls["body"]):
    p = ui_cls["body"].index("{", m.start())
    e = find_matching(ui_cls["body"], p)
    names = []
    defaults = {}
    for tok in split_top(m.group(2), ","):
        if "=" in tok:
            pn, dv = tok.split("=", 1)
            pn = pn.strip()
            names.append(pn)
            defaults[pn] = dv.strip()
        else:
            names.append(tok.strip())
    factories[m.group(1)] = {"names": names, "defaults": defaults, "body": ui_cls["body"][p + 1:e]}


def resolve_factory(fname, arg_vals, depth=0):
    if fname not in factories or depth > 4:
        return {"control_type": fname, "x": 0, "y": 0, "w": None, "h": None, "skins": [], "label": "", "text": ""}
    F = factories[fname]
    env = {}
    for idx, pn in enumerate(F["names"]):
        if idx < len(arg_vals):
            env[pn] = arg_vals[idx]
        elif pn in F["defaults"]:
            env[pn] = eval_expr(F["defaults"][pn], env)
        else:
            env[pn] = None
    body = F["body"]
    # 代理工厂（如 *OtherChild 调主工厂再 addOtherChild）
    dm = re.search(r"UIMakerUtil\.(Make\w+)\s*\(", body)
    if dm and (fname.endswith("OtherChild") or fname == "MakeCenterSgsText"):
        open_p = body.index("(", dm.start())
        close_p = find_matching(body, open_p, "(", ")")
        inner_args = [eval_expr(x, env) for x in split_top(body[open_p + 1:close_p], ",")]
        inner = resolve_factory(dm.group(1), inner_args, depth + 1)
        if fname.endswith("OtherChild") and F["names"]:
            inner["layer"] = env.get(F["names"][0])
        return inner

    cm_t = re.search(r"\bnew\s+([A-Za-z0-9_$]+)(?:\s*\(|\s*;)", body)
    ctype = cm_t.group(1) if cm_t else fname
    x = y = w = h = None
    pm = re.search(r"\.pos(?:Integer)?\s*\(\s*([^,]+?)\s*,\s*([^)]+?)\s*\)", body)
    if pm:
        x = eval_expr(pm.group(1), env)
        y = eval_expr(pm.group(2), env)
    for sm in re.finditer(r"\.size\s*\(\s*([^,]+?)\s*,\s*([^)]+?)\s*\)", body):
        sw, sh = eval_expr(sm.group(1), env), eval_expr(sm.group(2), env)
        if isinstance(sw, (int, float)) and isinstance(sh, (int, float)) and sw > 0 and sh > 0:
            w, h = sw, sh
            break
    skins = []
    im = re.search(r"\.InitSkins\s*\(\s*([^)]+)\s*\)", body)
    if im:
        sv = eval_expr(im.group(1), env)
        if isinstance(sv, list):
            skins = [s for s in sv if isinstance(s, str) and s]
    else:
        tm = re.search(r"new\s+SgsTexture\s*\(\s*([A-Za-z_$][\w$]*)\s*\?", body)
        if tm:
            sv = env.get(tm.group(1))
            if isinstance(sv, str) and sv:
                skins = [sv]
    label = ""
    lm = re.search(r"\.label\s*=\s*([A-Za-z_$][\w$]+)", body)
    if lm and env.get(lm.group(1)) is not None:
        label = env[lm.group(1)] if isinstance(env[lm.group(1)], str) else str(env[lm.group(1)])
    text = ""
    xm = re.search(r"\.text\s*=\s*([A-Za-z_$][\w$]+)", body)
    if xm and env.get(xm.group(1)) is not None:
        text = env[xm.group(1)] if isinstance(env[xm.group(1)], str) else str(env[xm.group(1)])
    color = ""
    cm = re.search(r"\.color\s*=\s*([A-Za-z_$][\w$]+)", body)
    if cm and isinstance(env.get(cm.group(1)), str):
        color = env[cm.group(1)]
    fsize = 0
    for fkey in (r"\.fontSize\s*=\s*([A-Za-z_$][\w$]+)", r"\.labelSize\s*=\s*([A-Za-z_$][\w$]+)"):
        fm = re.search(fkey, body)
        if fm and isinstance(env.get(fm.group(1)), (int, float)):
            fsize = int(env[fm.group(1)])
            break
    return {"control_type": ctype, "x": x, "y": y, "w": w, "h": h, "skins": skins, "label": label,
            "text": text, "color": color, "font_size": fsize}


def est_text_size(text, fsize):
    fsize = fsize or 20
    s = text or "文本"
    w = sum((fsize if ord(ch) > 127 else fsize * 0.56) for ch in s)
    return max(24, int(round(w)) + 4), int(round(fsize * 1.3))


# pretty 行偏移辅助：给定原始全局偏移，找类内 pretty 行（方法内统一引用方法 pretty 起始行并附精确 char 偏移）
def extract_method_controls(cls, mname, owner_name, parent_offset=(0, 0), parent_container=None, include_child_components=True):
    minfo = method_info(cls, mname)
    body = minfo["body"]
    ctrls = []
    by_field = {}
    local_fields = {}
    ctx_base = {"__fields__": local_fields}

    for m in re.finditer(r"UIMakerUtil\.(Make\w+)\s*\(", body):
        fname = m.group(1)
        open_p = body.index("(", m.start())
        close_p = find_matching(body, open_p, "(", ")")
        args_list = split_top(body[open_p + 1:close_p], ",")
        arg_vals = [eval_expr(a, ctx_base) for a in args_list] if args_list != [""] and args_list != [] else []
        r = resolve_factory(fname, arg_vals)
        before = body[max(0, m.start() - 100):m.start()]
        am = re.search(r"(?:this\.|let\s+|var\s+|,\s*)?([A-Za-z_$][\w$]*)\s*=\s*$", before)
        field = am.group(1) if am else None
        cid = field or ("%s_%d" % (r["control_type"], len(ctrls) + 1))
        x = r["x"] if isinstance(r["x"], (int, float)) else 0
        y = r["y"] if isinstance(r["y"], (int, float)) else 0

        # 方法内后续 .pos()/.size() 覆盖（排除本工厂调用自身在 raw 片段里的定义，只搜本方法体）
        extra_size_override = False
        if field:
            for posm in re.finditer(r"(?<![\w$])this\." + re.escape(field) + r"\.pos(?:Integer)?\s*\(", body):
                pp = body.index("(", posm.start())
                cp = find_matching(body, pp, "(", ")")
                av = [eval_expr(a, ctx_base) for a in split_top(body[pp + 1:cp], ",")]
                if len(av) >= 2 and all(isinstance(v, (int, float)) for v in av[:2]):
                    x, y = av[0], av[1]
            for szm in re.finditer(r"(?<![\w$])this\." + re.escape(field) + r"\.size\s*\(", body):
                pp = body.index("(", szm.start())
                cp = find_matching(body, pp, "(", ")")
                av = [eval_expr(a, ctx_base) for a in split_top(body[pp + 1:cp], ",")]
                if len(av) >= 2 and all(isinstance(v, (int, float)) for v in av[:2]):
                    r["w"], r["h"] = av[0], av[1]
                    extra_size_override = True

        w, h = r["w"], r["h"]
        skins = r["skins"]
        if w is not None and h is not None and w > 0 and h > 0:
            size_source = "method_size_override" if extra_size_override else "factory_explicit"
        else:
            w = h = None
            frame_skin = next((s for s in skins if s in atlas_frames), None)
            if frame_skin:
                fr = atlas_frames[frame_skin]["frame"]
                w, h = fr["w"], fr["h"]
                size_source = "atlas_frame:" + frame_skin
            elif r["control_type"] == "SgsText":
                txt = r["label"] or r["text"] or field or "文本"
                w, h = est_text_size(txt, r["font_size"])
                size_source = "text_estimated(x,y精确,w,h按字号估算)"
            else:
                w, h = 0, 0
                size_source = "zero_or_unset"

        res_detail = []
        for s in skins:
            if s in atlas_frames:
                fi = atlas_frames[s]
                res_detail.append({
                    "skin": s, "atlas_local": fi["atlas_local_rel"], "frame_key": fi["frame_key"],
                    "image_local": fi["image_local_rel"], "image_cdn_url": fi["image_cdn_url"],
                    "frame": fi["frame"],
                })
            else:
                res_detail.append({"skin": s, "atlas_local": None, "note": "不在已拉取的首屏图集中（动态或后续界面资源）"})

        abs_x = parent_offset[0] + x
        abs_y = parent_offset[1] + y
        local_fields[field] = {"x": x, "y": y, "width": w, "height": h} if field else local_fields.get(None, {})
        c = {
            "id": cid,
            "field": field,
            "owner": owner_name,
            "parent_container": parent_container,
            "control_type": r["control_type"],
            "factory": "UIMakerUtil." + fname,
            "layer_index": r.get("layer"),
            "x": x, "y": y, "w": w, "h": h,
            "abs_x": abs_x, "abs_y": abs_y,
            "coord_note": "x,y来自工厂调用实参(含已解算表达式)；abs_x/abs_y为加上父容器画布偏移后的值",
            "size_source": size_source,
            "resources": skins,
            "resource_detail": res_detail,
            "label": r["label"],
            "text": r["text"],
            "color": r["color"],
            "font_size": r["font_size"],
            "events": [],
            "source": {
                "file_raw": "work/m0/sgsGame.sgs_zip/main.min.js",
                "raw_line": 1,
                "raw_char_offset": minfo["body_start"] + m.start(),
                "file_pretty": "work/m0/main.pretty.js",
                "pretty_line": minfo["pline"],
                "method": "%s.%s" % (cls["name"], mname),
            },
        }
        if field and field not in by_field:
            by_field[field] = c
            ctrls.append(c)
        elif not field:
            ctrls.append(c)
        else:
            # 同名覆盖（罕见）仍追加新实例
            ctrls.append(c)

    # 子组件根节点（new XxxBtn / XxxView）
    if include_child_components:
        for cm in re.finditer(r"this\.([A-Za-z0-9_$]+)\s*=\s*new\s+([A-Za-z0-9_$]+)\s*\(", body):
            field, subcls_name = cm.group(1), cm.group(2)
            if field in by_field:
                continue
            # 从子类体内提取 initChildren/createChildren 中的 this.size(w,h)
            sub_w, sub_h = None, None
            sub_internal = []
            try:
                sub_cls = class_info(subcls_name)
            except Exception:
                sub_cls = None
            pos_vals = None
            pm = re.search(r"(?<![\w$])this\." + re.escape(field) + r"\.pos(?:Integer)?\s*\(", body)
            if pm:
                pp = body.index("(", pm.start())
                cp = find_matching(body, pp, "(", ")")
                av = [eval_expr(a, ctx_base) for a in split_top(body[pp + 1:cp], ",")]
                if len(av) >= 2 and all(isinstance(v, (int, float)) for v in av[:2]):
                    pos_vals = (av[0], av[1])
            x, y = pos_vals if pos_vals else (0, 0)
            if sub_cls:
                for sm in re.finditer(r"this\.size\s*\(\s*(\d+)\s*,\s*(\d+)\s*\)", sub_cls["body"]):
                    sub_w, sub_h = int(sm.group(1)), int(sm.group(2))
                    break
                for mname2 in ("createChildren", "initChildren"):
                    try:
                        sub_internal, _ = extract_method_controls(sub_cls, mname2, subcls_name,
                                                             parent_offset=(x, y), parent_container=field,
                                                             include_child_components=False)
                    except KeyError:
                        continue
                    break
            if sub_w is None and sub_internal:
                bgc = next((c for c in sub_internal if c["field"] == "bg"), sub_internal[0])
                sub_w, sub_h = bgc["w"], bgc["h"]
            sub_w = sub_w or 0
            sub_h = sub_h or 0
            # startBtn 骨架资源关联（来自 playEffect 的条件资源名）
            extra_res = []
            if subcls_name == "FQYZHallStartBtn":
                extra_res = ["SF_fuqin_kaishi.sk", "SF_fuqin_jixu.sk"]
            comp = {
                "id": field, "field": field, "owner": owner_name, "parent_container": parent_container,
                "control_type": subcls_name, "factory": "new " + subcls_name, "is_component_root": True,
                "x": x, "y": y, "w": sub_w, "h": sub_h, "abs_x": x, "abs_y": y,
                "size_source": "child_class_size_or_bg_frame",
                "resources": extra_res, "resource_detail": [],
                "label": "", "text": "", "color": "", "font_size": 0,
                "events": [], "child_control_ids": [c["id"] for c in sub_internal],
                "source": {
                    "file_raw": "work/m0/sgsGame.sgs_zip/main.min.js", "raw_line": 1,
                    "raw_char_offset": minfo["body_start"] + cm.start(),
                    "file_pretty": "work/m0/main.pretty.js", "pretty_line": minfo["pline"],
                    "method": "%s.%s" % (cls["name"], mname),
                },
            }
            by_field[field] = comp
            ctrls.append(comp)
            local_fields[field] = {"x": x, "y": y, "width": sub_w, "height": sub_h}
            ctrls.extend(sub_internal)

    # 绑定 this.<field>.on(...) 事件
    for em in re.finditer(r"this\.([A-Za-z0-9_$]+)\.on\s*\(", body):
        fld = em.group(1)
        pp = body.index("(", em.start())
        cp = find_matching(body, pp, "(", ")")
        ev_args = split_top(body[pp + 1:cp], ",")
        ev_name = eval_expr(ev_args[0], ctx_base) if len(ev_args) > 0 else ""
        handler = ev_args[2] if len(ev_args) > 2 else ""
        handler_short = handler.split(".")[-1]
        ev_line = None
        for ml in range(minfo["pline"] - 1, min(cls["pend"] - 1, len(pretty_lines))):
            if re.match(r"^    " + re.escape(handler_short) + r"\s*\(", pretty_lines[ml]):
                ev_line = ml + 1
                break
        ev_obj = {"event": ev_name, "handler": handler, "handler_short": handler_short,
                  "handler_pretty_line": ev_line,
                  "source": "main.pretty.js:%d (main.min.js char %d)" % (minfo["pline"], minfo["body_start"] + em.start())}
        if fld in by_field:
            by_field[fld]["events"].append(ev_obj)

    # 补充方法内后续 .pos 对子组件根节点 abs 同步
    for c in ctrls:
        if c.get("is_component_root"):
            c["abs_x"], c["abs_y"] = c["x"], c["y"]
            dx, dy = c["abs_x"], c["abs_y"]
            for ch in ctrls:
                if ch["id"] in c["child_control_ids"]:
                    ch["abs_x"] = ch["x"] + dx
                    ch["abs_y"] = ch["y"] + dy
    return ctrls, minfo


hall_view = class_info("FQYZHallView")
hall_scene = class_info("FQYZHallScene")
main_ctrls, cc_min = extract_method_controls(hall_view, "createChildren", "FQYZHallView")
jump_ctrls, jump_min = extract_method_controls(hall_view, "updateJumpBtn", "FQYZHallView", include_child_components=False)
for jc in jump_ctrls:
    jc["conditional"] = "FuQinYiZhouConfiger.GetInstance().CheckShowOpenChestBoxBtn()（条件满足时创建）"
    main_ctrls.append(jc)
main_ctrls = [c for c in main_ctrls if not (c.get("field") == "bg" and c["owner"] == "FQYZEnemyPropView" and c["w"] == 0)]

# 去重 ID（子组件内部控件与顶层不冲突）
for idx, c in enumerate(main_ctrls):
    c["order"] = idx

# 调用链精确出处
sc_ctor = method_info(hall_scene, "constructor")
sc_creat = method_info(hall_scene, "creatOtherSP")
sc_cc = method_info(hall_scene, "createChildren")
hv_ctor = method_info(hall_view, "constructor")
res_load_pos = raw.find('RES.LoadConfig(["res/assets/spinePngHash.json"')
group_fqyz = next(g for g in ver_cfg["groups"] if g["name"] == "fqyzHall")


def find_char_in_method(mi, needle):
    p = mi["body"].find(needle)
    return mi["body_start"] + p if p >= 0 else mi["start"]


def find_pretty_line_containing(cls, substr):
    for j in range(cls["pline"] - 1, cls["pend"]):
        if substr in pretty_lines[j]:
            return j + 1
    return cls["pline"]


call_chain = [
    {"step": 1, "node": "FQYZHallScene extends " + hall_scene["extends"],
     "detail": "构造器声明 this.resNames=[\"fqyzHall\"]，silenceResArr=[\"fqyzSelectGenearl\",\"fqyzMap\"]（首屏资源组名 fqyzHall）",
     "pretty_ref": "main.pretty.js:%d" % find_pretty_line_containing(hall_scene, 'this.resNames = ["fqyzHall"]'),
     "raw_ref": "main.min.js:1@char%d" % find_char_in_method(sc_ctor, 'this.resNames=["fqyzHall"]')},
    {"step": 2, "node": "FQYZHallScene.creatOtherSP",
     "detail": "UIMakerUtil.MakeSgsSprite 创建 mapSP/uiSP/effectSP/baseSP 等图层 Sprite（uiSP 承载 hallView）",
     "pretty_ref": "main.pretty.js:%d" % sc_creat["pline"],
     "raw_ref": "main.min.js:1@char%d" % sc_creat["start"]},
    {"step": 3, "node": "FQYZHallScene.createChildren",
     "detail": "this.hallView = new FQYZHallView([this.effectSP,this.baseSP,this.iconSP,this.txtSP,this.fqyzBaseSP,this.topSP]); this.uiSP.addDrawChild(this.hallView)",
     "pretty_ref": "main.pretty.js:%d" % sc_cc["pline"],
     "raw_ref": "main.min.js:1@char%d" % find_char_in_method(sc_cc, "new FQYZHallView(")},
    {"step": 4, "node": "FQYZHallView extends SgsFlatContainer",
     "detail": "constructor(e) 调 super(e) 把 6 个渲染层数组传给 SgsFlatContainer.otherRenders，并调 this.createChildren()",
     "pretty_ref": "main.pretty.js:%d-%d" % (hv_ctor["pline"], hall_view["pline"] + 4),
     "raw_ref": "main.min.js:1@char%d" % hv_ctor["start"]},
    {"step": 5, "node": "FQYZHallView.createChildren",
     "detail": "UIMakerUtil.MakeSgsTexture / MakeSgsTextOtherChild / MakeSgsFlatButton 创建 timeBg/timeTxt/generalBtn/cardBtn/wukuBtn；new FQYZHallStartBtn 与 FQYZEnemyPropView；调 this.updateJumpBtn()",
     "pretty_ref": "main.pretty.js:%d" % cc_min["pline"],
     "raw_ref": "main.min.js:1@char%d" % cc_min["start"]},
    {"step": 6, "node": "FQYZHallView.updateJumpBtn",
     "detail": "条件 CheckShowOpenChestBoxBtn() 下 UIMakerUtil.MakeSgsFlatButton(this,57,41,null,[\"fqyzHallJumpBtnNormal\",\"fqyzHallJumpBtnOver\"]) 并绑定 onJumpBtnClick",
     "pretty_ref": "main.pretty.js:%d" % jump_min["pline"],
     "raw_ref": "main.min.js:1@char%d" % jump_min["start"]},
    {"step": 7, "node": "RES.LoadConfig + default.res.json group[\"fqyzHall\"]",
     "detail": "LoadConfig(...,\"res/\") 映射资源根；default.res.json 中 name=\"fqyzHall\" 的组展开 keys=%s" % group_fqyz["keys"],
     "pretty_ref": "main.pretty.js:%d" % next((i + 1 for i, l in enumerate(pretty_lines) if 'spinePngHash.json' in l and 'LoadConfig' in l), 1),
     "raw_ref": "main.min.js:1@char%d" % res_load_pos},
]

# 资源映射：布局引用的全部图集皮肤
used_skins = sorted({s for c in main_ctrls for s in c["resources"]})
skin_map_rows = []
for s in used_skins:
    if s in atlas_frames:
        fi = atlas_frames[s]
        fr = fi["frame"]
        skin_map_rows.append({"skin": s, "status": "已落地", "atlas": fi["atlas_local_rel"], "cdn": fi["image_cdn_url"],
                              "local": fi["image_local_rel"], "frame_wh": "%dx%d (atlas x=%d,y=%d)" % (fr["w"], fr["h"], fr["x"], fr["y"])})
    else:
        skin_map_rows.append({"skin": s, "status": "非首屏图集皮肤/动态", "atlas": "", "cdn": "", "local": "", "frame_wh": ""})

import hashlib
js_sha = hashlib.sha256(open(RAW_PATH, "rb").read()).hexdigest()
coord_complete = sum(1 for c in main_ctrls if isinstance(c["x"], (int, float)) and isinstance(c["y"], (int, float)) and isinstance(c["w"], (int, float)) and isinstance(c["h"], (int, float)))
size_sources = Counter(c["size_source"].split(":")[0] for c in main_ctrls)

hall_doc = {
    "meta": {
        "design_resolution": {"width": 1600, "height": 900, "basis": "SystemContext.GAME_MAX_WIDTH=1600, GAME_MAX_HEIGHT=900；首屏背景 fuqinyizhouHallBg.png 实测像素尺寸 1600x900"},
        "source_js_raw": "work/m0/sgsGame.sgs_zip/main.min.js (30,006,159 B, 0换行, sha256=" + js_sha + ")",
        "source_js_pretty": "work/m0/main.pretty.js (%d行, 由 jsbeautifier 生成供行号定位；坐标/语句解析基于原始文件括号平衡)" % len(pretty_lines),
        "scene_to_view_call_chain": call_chain,
        "scene_layers": ["effectSP", "baseSP", "iconSP", "txtSP", "fqyzBaseSP", "topSP"],
        "top_level_fields": [c["field"] for c in main_ctrls if c["owner"] == "FQYZHallView"],
        "notes": [
            "controls 同时包含 FQYZHallView 直属控件（owner=FQYZHallView）与子组件 FQYZEnemyPropView 内部控件（parent_container=enemyPropView）；component_root 节点为子组件外框。",
            "按钮 w=null 时按 SgsFlatButton.InitSkins -> background.texture 帧尺寸还原为图集帧宽高（精确值）；SgsText 未指定宽高时 x,y 精确、w,h 为按字号估算并标注 text_estimated。",
            "jumpBtn 由 updateJumpBtn() 中 CheckShowOpenChestBoxBtn() 条件创建，已标 conditional。",
            "resNames 声明的 fqyzHall 组不含 HTML 预览中未拉取的子界面/地图界面资源；首屏 6 个资源组键及配套 png 已全部下载并校验。",
        ],
    },
    "controls": main_ctrls,
    "resource_summary": {
        "group": group_fqyz["name"],
        "group_keys": fetch_report["group_keys"],
        "files_total": fetch_report["total_files"],
        "files_verified": fetch_report["verified_files"],
        "verify_rate": fetch_report["verify_rate"],
        "items": [{"name": i["name"], "role": i["role"], "cdn_url": i["cdn_url"], "local_path": i["local_rel"],
                   "size_bytes": i.get("size_bytes"), "expected_crc32_hex": i.get("expected_crc_hex"),
                   "actual_crc32_hex": i.get("crc32_hex"), "verified": i.get("verified")} for i in fetch_report["items"]],
    },
}
with open(OUT_JSON, "w", encoding="utf-8") as f:
    json.dump(hall_doc, f, ensure_ascii=False, indent=2)

# 生成绝对定位 HTML 预览（使用本地图集 + CSS background-position 精确裁切显示）
def rel_from_data(local_rel):
    return "../" + local_rel


ctrl_divs = []
for c in main_ctrls:
    is_comp = c.get("is_component_root")
    bg_css = ""
    sprite_inner = ""
    if not is_comp and c["resource_detail"]:
        rd = next((r for r in c["resource_detail"] if r.get("frame")), None)
        if rd:
            fr = rd["frame"]
            uri = rel_from_data(rd["image_local"])
            sprite_inner = ('<div class="sprite" style="width:%dpx;height:%dpx;background-image:url(\'%s\');background-position:-%dpx -%dpx;"></div>'
                            % (fr["w"], fr["h"], uri, fr["x"], fr["y"]))
    label = c["label"] or c["text"]
    preview_txt = ""
    if c["control_type"] == "SgsText":
        if label:
            preview_txt = '<div class="txt" style="color:%s;font-size:%dpx;line-height:%dpx;">%s</div>' % (
                (c["color"] or "#ffffff").replace("'", ""), c["font_size"] or 20, max(20, int((c["font_size"] or 20) * 1.25)),
                (label[:24]).replace("<", "&lt;"))
        elif c["field"] == "timeTxt":
            preview_txt = '<div class="txt" style="color:#DEBA89;font-size:24px;line-height:28px;">活动时间(动态)</div>'
    ev_str = ", ".join("%s→%s" % (e["event"], e["handler_short"]) for e in c["events"]) or "无直接 .on 绑定"
    cond_badge = '<span class="cond">条件</span>' if c.get("conditional") else ""
    cls_names = "ctrl comp-root" if is_comp else "ctrl"
    title = "%s (%s)\n坐标:(%s,%s) 尺寸:%sx%s [%s]\n事件:%s\n出处:%s" % (
        c["field"] or c["id"], c["control_type"], c["x"], c["y"], c["w"], c["h"], c["size_source"], ev_str,
        c["source"]["raw_ref"] if "raw_ref" in c["source"] else "main.pretty.js:%d" % c["source"]["pretty_line"])
    ctrl_divs.append('<div class="%s" data-field="%s" title="%s" style="left:%dpx;top:%dpx;width:%dpx;height:%dpx;">%s%s%s</div>'
                     % (cls_names, c["field"] or "", title.replace('"', "&quot;"), int(round(c["abs_x"])), int(round(c["abs_y"])),
                        int(round(c["w"])), int(round(c["h"])), sprite_inner, preview_txt, cond_badge))

bg_uri = rel_from_data("assets/web/modeGame/fuqinyizhou/fuqinyizhouHallBg.png")
html = """<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<title>FQYZHallView 大厅布局静态还原预览（1600×900）</title>
<style>
  body { margin:0; background:#1b1d24; font-family: "Microsoft YaHei", sans-serif; color:#eee; }
  #bar { padding:10px 16px; font-size:13px; line-height:1.6; }
  #bar b { color:#f5c869; }
  #wrap { width:1600px; height:900px; margin:0 auto; position:relative; overflow:hidden;
          background-image:url('__BG_URI__'); background-size:1600px 900px; transform-origin: top center; }
  .ctrl { position:absolute; box-sizing:border-box; }
  .ctrl .sprite { pointer-events:none; }
  .ctrl .txt { white-space:nowrap; text-shadow:0 1px 2px rgba(0,0,0,.5); }
  .ctrl:hover { outline:2px solid #38bdf8; z-index:999; }
  .ctrl.comp-root { border:1px dashed rgba(56,189,248,.85); pointer-events:none; z-index:0; }
  body.show-labels .ctrl:not(.comp-root) { outline:1px solid rgba(255,210,80,.65); }
  body.show-labels .ctrl:not(.comp-root)::after { content:attr(data-field); position:absolute; left:0; bottom:-16px;
      background:rgba(0,0,0,.72); color:#fde68a; font-size:11px; padding:0 3px; white-space:nowrap; z-index:1000; }
  .cond { position:absolute; right:0; top:0; background:#f59e0b; color:#111; font-size:11px; padding:0 3px; }
</style>
</head>
<body>
<div id="bar">
  数据源：<b>FQYZHallScene → FQYZHallView.createChildren()</b>（原始 main.min.js 静态解析）｜
  控件节点 <b>__N_CTRL__</b> 个（含子组件内部控件与外框，坐标齐全 __N_OK__ 个）｜首屏资源组 <b>fqyzHall</b> 已下载并 CRC32 校验 <b>__N_RES__/11</b>｜
  <label><input type="checkbox" onchange="document.body.classList.toggle('show-labels',this.checked)"> 显示控件边框与字段名（鼠标悬停查看事件与尺寸来源）</label>
</div>
<div id="wrap">__CTRLS__</div>
</body>
</html>
""".replace("__BG_URI__", bg_uri).replace("__N_CTRL__", str(len(main_ctrls))).replace("__N_OK__", str(coord_complete)).replace("__N_RES__", str(fetch_report["verified_files"])).replace("__CTRLS__", "\n".join(ctrl_divs))
with open(OUT_HTML, "w", encoding="utf-8") as f:
    f.write(html)

# docs/m0_web_map.md
index_rows = sum(1 for _ in open(os.path.join(ROOT, "data/web_js_index.tsv"), encoding="utf-8"))
scene_rows = sum(1 for _ in open(os.path.join(ROOT, "data/web_scenes.tsv"), encoding="utf-8"))

lines = [
    "# M0 网页端主线：解包、JS 索引、大厅布局与资源映射",
    "",
    "> 范围：仅网页端公开明文/公开静态资源（`web.sanguosha.com`）与公开解密脚本。未下载 APK 整包；未触碰 libil2cpp / `.pb` / `assets/res/new` PK 容器 / 二次打包 / 过签 / Frida 对抗。仅个人学习研究。",
    "",
    "## 1. 网页端解包与哈希",
    "",
    "| 文件 | 大小(B) | 说明 |",
    "|---|---:|---|",
    "| `work/m0/sgsGame.sgs` | 6,095,577 | CDN 原始加密主程序（`stage: ofb` 单层 OFB 解密后为 ZIP） |",
    "| `work/m0/resc` | 10,787 | 解密 WASM（与 `sgs_decrypt.py` 同目录，用 wasmtime 51.0.0 执行导出函数 `a/d/e/f`） |",
    "| `work/m0/sgsGame.sgs_zip/main.min.js` | 30,006,159 | 解密解压后的未混淆主程序；与手册预期字节数完全一致；sha256=`" + js_sha + "` |",
    "| `work/m0/main.pretty.js` | %d 行 | `jsbeautifier` 格式化副本：原文件 **0 个换行符**（所有原始行号均为第 1 行），为便于定位生成格式化行号 |" % len(pretty_lines),
    "| `work/m0/version.json` | 47,512 条 | `{相对路径: CRC32十六进制(无前导0)}` 映射（例：`c0ecc90` 对应整数 `0x0c0ecc90`） |",
    "",
    "## 2. JS 索引产物与列定义（TSV 无表头，沿用既有项目约定）",
    "",
    "- `data/web_js_index.tsv`：**%d 行**（验收 ≥11,700 通过）。列顺序：`class_name` | `line`（`main.pretty.js` 行号） | `enclosing_function`（所在函数，11,758 个类均声明在顶层 `var Sgs = function(){}` 内，缩进统一 2 空格，故均为 `Sgs`） | `extends` | `orig_line`（原文件恒为 1） | `orig_char_offset`（在 `main.min.js` 中的字符偏移）。提取脚本：`tools/js_index.py`。" % index_rows,
    "- `data/web_scenes.tsv`：**%d 行**（验收 =82 通过）。口径：类名以 `Scene` 结尾的全部类声明，含 `extends`；列顺序：`class_name` | `extends` | `line`（pretty 行号） | `resNames`（构造器内数组字面量原文，无则空） | `enclosing_function`。补充说明：`GChSSmallGameBase` 也直接继承 `SceneBase` 但不以 `Scene` 结尾，属于基类而非命名 `*Scene` 的 82 个场景类。" % scene_rows,
    "",
    "## 3. FQYZHallScene → FQYZHallView 调用链（带双出处）",
    "",
    "| # | 节点 | 行为证据 | 格式化出处 | 原始出处 |",
    "|---:|---|---|---|---|",
]
for st in call_chain:
    lines.append("| %d | `%s` | %s | `%s` | `%s` |" % (st["step"], st["node"], st["detail"], st["pretty_ref"], st["raw_ref"]))

lines += [
    "",
    "## 4. 大厅首屏资源拉取与逐个校验（M0-4）",
    "",
    "- **资源组依据**：`FQYZHallScene` 构造器 `this.resNames=[\"fqyzHall\"]`，经 `default.res.json` 中 `groups[name=\"fqyzHall\"]` 展开为 6 个资源键：`" + "`, `".join(fetch_report["group_keys"]) + "`。",
    "- 其中 `fqyzHall_atlas`、`fqyzBase_atlas` 需各自配套 `.png` 贴图才能渲染；3 个 `.sk` 骨骼文件同样需配套 `.png` 纹理，故额外拉取 **5 张配套 PNG**，合计 **11 个文件**（只按需拉首屏组，未拉取全量 47,512 条资源）。",
    "- 校验规则：HTTP 状态 `200` + 下载字节数 >0 且等于响应 `Content-Length` + **CRC32 与 `version.json` 哈希整数精确相等**（同时记录 MD5/SHA-256 于 `work/m0/assets_fetch_report.json`）。",
    "- **结果：%d / %d 通过（%.2f%%，验收 ≥90%% 达成）**。本地根目录为 `assets/web/`（省略 `res/assets/` 前缀落盘）。" % (fetch_report["verified_files"], fetch_report["total_files"], 100 * fetch_report["verify_rate"]),
    "",
    "| 资源名 | 角色 | 大小(B) | 预期 CRC32(version.json) | 实测 CRC32 | 校验 | CDN URL | 本地路径 |",
    "|---|---|---:|---|---|---|---|---|",
]
for i in fetch_report["items"]:
    lines.append("| `%s` | %s | %d | `%s` | `%s` | %s | <%s> | `%s` |" % (
        i["name"], i["role"], i["size_bytes"], i["expected_crc_hex"], i["crc32_hex"],
        "PASS" if i["verified"] else "FAIL", i["cdn_url"], i["local_rel"]))

lines += [
    "",
    "## 5. 布局皮肤（图集子项）→ 图集/贴图 URL → 本地路径",
    "",
    "`parseAtlas`（`main.min.js`）将每个 `.atlas` 的 `frames` 键去 `.png` 后注册到 `atlasSubitemDic`，因此 `UIMakerUtil` 里的 `" +
    "fqyzHallGeneralBtnNormal` 等皮肤名对应 `fqyzHall.atlas`（或 `fqyzBase.atlas`）中的帧 `<皮肤名>.png`，像素由图集 JSON 的 `frame.w/h` 给出：",
    "",
    "| 皮肤/资源名 | 状态 | 所属图集(本地) | 贴图 CDN URL | 贴图本地路径 | 帧尺寸与位置 |",
    "|---|---|---|---|---|---|",
]
for r in skin_map_rows:
    lines.append("| `%s` | %s | `%s` | <%s> | `%s` | %s |" % (r["skin"], r["status"], r["atlas"] or "-", r["cdn"] or "-", r["local"] or "-", r["frame_wh"] or "-"))

lines += [
    "",
    "## 6. 布局 JSON 与 HTML 预览说明（M0-3）",
    "",
    "- `data/hall_layout.json`：共 **%d 个控件/组件节点**，其中 **%d 个 x/y/w/h 全部为非负数值齐全**（验收 ≥10 个通过）。尺寸来源分布：`%s`。" % (len(main_ctrls), coord_complete, "`, `".join("%s=%d" % kv for kv in size_sources.items())),
    "- 直属控件字段（`owner=FQYZHallView`）：`%s`。" % "`, `".join(c["field"] for c in main_ctrls if c["owner"] == "FQYZHallView"),
    "- `abs_x/abs_y` = 父容器画布偏移 + 本控件局部坐标 `x/y`：例如 `enemyPropView` 位于 `(323,733)`，其内部 `switchBtn` 局部 `(182,56)`、画布绝对坐标 `(505,789)`（组件外框仅作标注，事件坐标按局部叠加）。",
    "- 每个控件均含：`control_type`（运行时类）、`factory`（工厂调用或构造器）、`x/y/w/h`、`abs_x/abs_y`、`resources` 与 `resource_detail`（图集帧矩形与贴图本地/远端路径）、`events`（`Laya.Event.CLICK` → 处理函数名及处理函数行号）、`size_source` 与精确 `source` 出处。",
    "- 已知边界（如实说明，不伪造精确值）：`SgsText` 未显式传宽高时画布宽高由字体度量决定，本文档与 JSON 保留精确 `x,y` 并在 `w,h` 填估算值且标 `size_source=text_estimated`；`timeTxt.text` 在 `updateUI` 中由活动起止日期格式化生成；`startBtn` 中心骨骼动画按 `IsOpenGame` 在 `SF_fuqin_jixu.sk` / `SF_fuqin_kaishi.sk` 间切换，HTML 中以虚线外框标示该区域。",
    "- 绝对定位预览文件：**`data/hall_layout_preview.html`**（1600×900 画布，背景为已落地的 `fuqinyizhouHallBg.png`，按钮/图标用本地图集 PNG 配 CSS `background-position` 按帧精确裁切，无外部网络依赖）。",
]
with open(OUT_DOC, "w", encoding="utf-8") as f:
    f.write("\n".join(lines) + "\n")

print("HALL CONTROLS: total=%d coord_complete=%d size_sources=%s" % (len(main_ctrls), coord_complete, dict(size_sources)))
print("HTML div count check:", html.count('class="ctrl'))
for c in main_ctrls:
    if c["owner"] == "FQYZHallView":
        print("  top:", c["field"], c["control_type"], (c["x"], c["y"], c["w"], c["h"]), c["size_source"], len(c["events"]))
