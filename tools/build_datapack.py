#!/usr/bin/env python3
# 用法：python3 tools/build_datapack.py --help（参数与默认值详见脚本 argparse/顶部常量；资源下载须带 Referer 并校验 CRC32）
"""P3-1/P3-2: 配置 Lua -> datapack JSON + config_manifest.tsv；skill_index + Lua 源码 -> skills.tsv。"""
import csv
import glob
import json
import os
import re
import subprocess
from collections import defaultdict
from concurrent.futures import ThreadPoolExecutor

ROOT = "/workspace"
SRC_DIR = os.path.join(ROOT, "work/p1/lua_config")
LUA_ROOT = os.path.join(ROOT, "work/p1/lua")
OUT_DIR = os.path.join(ROOT, "data/datapack/config")
TABLES_DIR = os.path.join(ROOT, "data/datapack/config_tables")
MANIFEST = os.path.join(ROOT, "data/datapack/config_manifest.tsv")
SKILLS_OUT = os.path.join(ROOT, "data/datapack/skills.tsv")

LUA_WORKER = r'''
local function qstr(s)
  local out = {'"'}
  for i = 1, #s do
    local b = string.byte(s, i)
    if b == 34 then out[#out+1] = '\\"'
    elseif b == 92 then out[#out+1] = '\\\\'
    elseif b == 8 then out[#out+1] = '\\b'
    elseif b == 12 then out[#out+1] = '\\f'
    elseif b == 10 then out[#out+1] = '\\n'
    elseif b == 13 then out[#out+1] = '\\r'
    elseif b == 9 then out[#out+1] = '\\t'
    elseif b < 32 or b == 127 then out[#out+1] = string.format('\\u%04x', b)
    else out[#out+1] = string.char(b) end
  end
  out[#out+1] = '"'
  return table.concat(out)
end
local path = arg[1]
local f, lerr = loadfile(path)
if not f then io.write('{"error":' .. qstr(lerr) .. '}'); return end
local env = {pairs=pairs, ipairs=ipairs, next=next, type=type, tostring=tostring, tonumber=tonumber,
  math=math, string=string, table=table, unpack=unpack, select=select,
  rawget=rawget, rawset=rawset, setmetatable=setmetatable, getmetatable=getmetatable}
setfenv(f, env)
local ok, r = pcall(f)
if not ok then io.write('{"error":' .. qstr(tostring(r)) .. '}'); return end
if type(r) ~= 'table' then io.write('{"error":' .. qstr('return type=' .. type(r)) .. '}'); return end
local nondata = 0
local seen = {}
local function enc(v)
  local tv = type(v)
  if tv == 'nil' then return 'null'
  elseif tv == 'boolean' then return v and 'true' or 'false'
  elseif tv == 'number' then
    if v ~= v or v == math.huge or v == -math.huge then return 'null' end
    if v == math.floor(v) and math.abs(v) < 1e15 then return string.format('%d', v) end
    return string.format('%.14g', v)
  elseif tv == 'string' then return qstr(v)
  elseif tv == 'table' then
    if seen[v] then nondata = nondata + 1; return 'null' end
    seen[v] = true
    local cnt, maxi, badkey = 0, 0, 0
    for k in pairs(v) do
      cnt = cnt + 1
      if type(k) == 'number' and k >= 1 and k == math.floor(k) then
        if k > maxi then maxi = k end
      else badkey = badkey + 1 end
    end
    local buf = {}
    if cnt > 0 and badkey == 0 and maxi == cnt then
      for i = 1, cnt do buf[#buf+1] = enc(v[i]) end
      seen[v] = nil
      return '[' .. table.concat(buf, ',') .. ']'
    else
      local keys = {}
      for k in pairs(v) do keys[#keys+1] = k end
      table.sort(keys, function(a,b) return tostring(a) < tostring(b) end)
      for _, k in ipairs(keys) do
        local ks = (type(k) == 'string') and k or tostring(k)
        buf[#buf+1] = qstr(ks) .. ':' .. enc(v[k])
      end
      seen[v] = nil
      return '{' .. table.concat(buf, ',') .. '}'
    end
  else
    nondata = nondata + 1
    return 'null'
  end
end
io.write('{"nondata":' .. nondata .. ',"data":' .. enc(r) .. '}')
'''


def is_meta_key(k):
    return k == "Enum" or k.startswith("DoNotUseThis")


def is_index_key(k, d):
    """识别生成器产出的 <Base>By<Field> 索引副本（存在同名 Base 且长度一致）。"""
    pos = k.find("By", 1)
    while pos != -1:
        base = k[:pos]
        suffix = k[pos + 2:]
        if base in d and suffix and (suffix[0].isupper() or suffix[0].isdigit()):
            vb, vv = d.get(base), d.get(k)
            if isinstance(vb, list) and isinstance(vv, list) and len(vb) == len(vv):
                return True
            # map 型索引也可能是 dict
            if isinstance(vb, (dict, list)) and type(vb) is type(vv) and len(vb) == len(vv) and base + "By" in k[:pos + 2]:
                return True
        pos = k.find("By", pos + 2)
    return False


def is_rec_list(v):
    if not isinstance(v, list) or not v:
        return False
    nd = sum(1 for x in v if isinstance(x, dict))
    return nd >= 0.8 * len(v)


def field_union(recs):
    keys = set()
    for r in recs:
        if isinstance(r, dict):
            keys.update(r.keys())
    return len(keys)


def run_one(fp):
    mod = os.path.basename(fp)[:-4]
    try:
        p = subprocess.run(["lua5.1", "-", fp], input=LUA_WORKER.encode(),
                           capture_output=True, timeout=120)
        if p.returncode != 0:
            return mod, None, 0, "lua_rc=%d:%s" % (p.returncode, p.stderr.decode("utf-8", "replace")[:180])
        env = json.loads(p.stdout.decode("utf-8", "replace"))
        if "error" in env:
            msg = env["error"]
            msg = re.sub(r"^.*?:\d+:\s*", "", msg)
            return mod, None, 0, msg[:240]
        return mod, env["data"], env.get("nondata", 0), None
    except Exception as e:
        return mod, None, 0, "%s:%s" % (type(e).__name__, e)


def write_json(path, obj):
    with open(path, "w", encoding="utf-8") as f:
        json.dump(obj, f, ensure_ascii=False, separators=(",", ":"))


def convert_all():
    os.makedirs(OUT_DIR, exist_ok=True)
    os.makedirs(TABLES_DIR, exist_ok=True)
    for old in glob.glob(os.path.join(OUT_DIR, "*.json")):
        os.remove(old)
    for old in glob.glob(os.path.join(TABLES_DIR, "*.json")):
        os.remove(old)
    files = sorted(glob.glob(os.path.join(SRC_DIR, "*.lua")))
    results = ThreadPoolExecutor(max_workers=8).map(run_one, files)

    manifest_rows = []
    rec_records_store = {}  # 供 skills 武将反查：仅保留内存轻量索引
    for mod, data, nondata, err in results:
        jpath = os.path.join(OUT_DIR, mod + ".json")
        tpath = os.path.join(TABLES_DIR, mod + ".json")
        note = []
        if nondata:
            note.append("非纯数据值(函数/循环引用)置null共%d处" % nondata)
        if err:
            manifest_rows.append((mod, "dynamic", 0, 0, ("运行时依赖:%s" % err) + ("；" + "；".join(note) if note else "")))
            continue

        recs = None
        if isinstance(data, list):
            if data:
                recs = data
            else:
                write_json(jpath, [])
                manifest_rows.append((mod, "empty", 0, 0, "根数组为空"))
                continue
        elif isinstance(data, dict):
            nonmeta = {k: v for k, v in data.items() if not is_meta_key(k)}
            nonmeta_nonempty = {k: v for k, v in nonmeta.items() if v not in (None, {}, [], "")}
            if not nonmeta_nonempty:
                write_json(jpath, [])
                manifest_rows.append((mod, "empty", 0, 0, "空表（无业务子表或仅含空占位/Enum/DoNotUseThis）"))
                continue
            # 非空子表列表，剔除 XxxByYyy 索引副本
            cand_lists = {k: v for k, v in nonmeta_nonempty.items()
                          if is_rec_list(v) and not is_index_key(k, data)}
            vals = list(nonmeta_nonempty.values())
            dict_ratio = sum(1 for v in vals if isinstance(v, dict)) / len(vals)
            if dict_ratio >= 0.8 and not cand_lists:
                # 根本身是 map-of-records：按键排序导出值数组
                skeys = sorted(nonmeta_nonempty.keys(), key=lambda x: (0, int(x)) if str(x).lstrip("-").isdigit() else (1, str(x)))
                recs = [nonmeta_nonempty[k] for k in skeys if isinstance(nonmeta_nonempty[k], dict)]
                if len(recs) < len(skeys):
                    note.append("根表剔除%d个非标量记录值" % (len(skeys) - len(recs)))
            elif cand_lists:
                short = mod.split(".")[-1].lower()
                exact = [k for k in cand_lists if k.lower() == short]
                pk = exact[0] if exact else sorted(cand_lists, key=lambda k: (-len(cand_lists[k]), k))[0]
                recs = cand_lists[pk]
                note.append("主表=" + pk)
                if len(cand_lists) > 1:
                    bundle = {k: cand_lists[k] for k in sorted(cand_lists)}
                    write_json(tpath, bundle)
                    note.append("另含%d张并列主表，无损存 data/datapack/config_tables/%s.json" % (len(cand_lists) - 1, mod))
            else:
                # 标量/键值表转 {key,value} 记录数组
                skeys = sorted(nonmeta_nonempty.keys(), key=str)
                recs = [{"key": k, "value": nonmeta_nonempty[k]} for k in skeys]
                note.append("非嵌套记录表，导出为{key,value}记录数组")
        else:
            write_json(jpath, [])
            manifest_rows.append((mod, "empty", 0, 0, "非表返回或空返回"))
            continue

        recs_n = len(recs)
        f_n = field_union(recs)
        write_json(jpath, recs)
        manifest_rows.append((mod, "yes", recs_n, f_n, "；".join(note)))

    # 稳定排序写出
    manifest_rows.sort(key=lambda r: r[0])
    with open(MANIFEST, "w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t", lineterminator="\n")
        w.writerows(manifest_rows)
    cnt = defaultdict(int)
    for r in manifest_rows:
        cnt[r[1]] += 1
    print("CONFIG MANIFEST COUNTS:", dict(cnt), "total=", len(manifest_rows))
    return manifest_rows


def parse_balanced_expr(src, start):
    """从 activeMode = 之后抓取到顶层逗号/大括号闭合前的表达式。"""
    i = start
    depth = 0
    in_str = None
    while i < len(src):
        ch = src[i]
        if in_str:
            if ch == in_str:
                in_str = None
        else:
            if ch in ("'", '"'):
                in_str = ch
            elif ch in "({[":
                depth += 1
            elif ch in ")}]":
                if depth == 0:
                    break
                depth -= 1
            elif ch == "," and depth == 0:
                break
            elif ch == "\n" and depth == 0:
                break
        i += 1
    return src[start:i].strip().rstrip(",").strip()


def build_skills():
    # SkillId 常量表
    sid_text = open(os.path.join(LUA_ROOT, "app.enum.SkillId.lua"), encoding="utf-8").read()
    const2num = {k: int(v) for k, v in re.findall(r"SkillId\.([A-Za-z0-9_]+)\s*=\s*(\d+)", sid_text)}

    # 扫描已生成配置，查找带 GeneralName/GeneralID 与 skill 数字列表字段的记录，建立 skill_num -> generals 反查表
    skill2gens = defaultdict(set)
    scan_files = sorted(glob.glob(os.path.join(OUT_DIR, "*.json"))) + sorted(glob.glob(os.path.join(TABLES_DIR, "*.json")))
    for jf in scan_files:
        tname = os.path.basename(jf)[:-5]
        try:
            arr = json.load(open(jf, encoding="utf-8"))
        except Exception:
            continue
        if not isinstance(arr, list) or not arr or not isinstance(arr[0], dict):
            continue
        sample_keys = set(arr[0].keys())
        gname_key = next((k for k in ("GeneralName", "generalName") if k in sample_keys), None)
        gid_key = next((k for k in ("GeneralID", "GeneralId", "generalId") if k in sample_keys), None)
        if not gname_key and not gid_key:
            continue
        skeys = [k for k in sample_keys if "skill" in k.lower()]
        for rec in arr[:60000]:
            if not isinstance(rec, dict):
                continue
            gname = rec.get(gname_key) if gname_key else None
            gid = rec.get(gid_key) if gid_key else None
            label = str(gname) if gname not in (None, "") else ("GeneralID:%s" % gid)
            for sk in skeys:
                val = rec.get(sk)
                nums = []
                if isinstance(val, list):
                    nums = [x for x in val if isinstance(x, int)]
                elif isinstance(val, int) and not isinstance(val, bool):
                    nums = [val]
                elif isinstance(val, str) and re.fullmatch(r"[\d,\s|]+", val):
                    nums = [int(x) for x in re.split(r"[,\s|]+", val) if x]
                for n in nums:
                    if n > 0:
                        skill2gens[n].add((label, "%s.%s[%s]" % (tname, sk, n)))

    rows = list(csv.reader(open(os.path.join(ROOT, "data/skill_index.tsv"), encoding="utf-8"), delimiter="\t"))
    out_rows = []
    stat_owner = defaultdict(int)
    for r in rows:
        mod = r[0]
        idx_trig = r[2].strip()
        summary = r[3].strip()
        fp = os.path.join(LUA_ROOT, mod + ".lua")
        src = open(fp, encoding="utf-8").read() if os.path.exists(fp) else ""
        trig = None
        m = re.search(r"\bactiveMode\s*=\s*", src)
        if m:
            expr = parse_balanced_expr(src, m.end())
            if expr and "param" not in expr:
                trig = expr
        if not trig:
            mm = re.search(r"activeMode=([^)]+)\)", idx_trig)
            trig = ("继承/参数传入(" + mm.group(1) + ")") if mm else (idx_trig or "未显式声明")

        sid_consts = re.findall(r"SkillId\.([A-Za-z0-9_]+)", src)
        sid_nums = []
        for c in sid_consts:
            if c in const2num and const2num[c] not in sid_nums:
                sid_nums.append(const2num[c])
        skill_ref = "SkillId." + ",".join(dict.fromkeys(sid_consts[:3])) if sid_consts else "SkillId未声明"
        if sid_nums:
            summary = summary + ("；" if summary else "") + "SkillId=" + ",".join(map(str, sid_nums[:3]))

        parts = mod.split(".")
        group = parts[3] if len(parts) >= 4 else (parts[2] if len(parts) >= 3 else "root")
        owners = []
        basis_cfgs = []
        for n in sid_nums[:5]:
            for label, b in sorted(skill2gens.get(n, ())):
                if label not in owners:
                    owners.append(label)
                if b not in basis_cfgs:
                    basis_cfgs.append(b)
        if len(owners) == 1:
            owner_str = "%s（依据: %s；模块 %s）" % (owners[0], basis_cfgs[0][:160], skill_ref)
            stat_owner["unique"] += 1
        elif len(owners) > 1:
            owner_str = "unknown（依据: skillId=%s 对应 %d 个武将共享无法唯一归属，候选=%s；模块 %s）" % (
                sid_nums[0], len(owners), "/".join(owners[:6]), skill_ref)
            stat_owner["shared_multi"] += 1
        else:
            extra = "ctor(skillId)动态传入或未被本配置覆盖" if not sid_nums else "配置表无该 skillId 归属记录"
            owner_str = "unknown（依据: 属 %s 模块包，模块内未声明具体武将名（%s）；模块 %s，路径=%s）" % (
                ".".join(parts[:-1]), extra, skill_ref, mod)
            stat_owner["unknown"] += 1
        out_rows.append((mod, trig, summary, owner_str))

    with open(SKILLS_OUT, "w", encoding="utf-8", newline="") as f:
        csv.writer(f, delimiter="\t", lineterminator="\n").writerows(out_rows)
    print("SKILLS ROWS:", len(out_rows), "owner stats:", dict(stat_owner))


if __name__ == "__main__":
    convert_all()
    build_skills()
