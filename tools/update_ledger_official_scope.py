#!/usr/bin/env python3
"""纠正 official 轨口径为 unresolved，并写入已核验公告范围内的 official 轨动皮实数。"""
import collections, csv, json, re
from pathlib import Path
ROOT = Path('/workspace')
rd = lambda p: list(csv.DictReader((ROOT / p).open(encoding='utf-8'), delimiter='\t'))
def wr(p, fields, rows):
    with (ROOT / p).open('w', encoding='utf-8', newline='') as f:
        w = csv.DictWriter(f, fieldnames=fields, delimiter='\t', lineterminator='\n')
        w.writeheader(); w.writerows(rows)

PREFIX = re.compile(r'^(?:std|old|new|re|ol|mb|dc|jin|junk|pot|sp|diy|yi|tw|mobile|jsrg|key|shen|sh|ty|db|yy|xin|sp2|refresh|shousha|decade|online|dc_sp|old_sp|dingshangwan|junk_)_', re.I)
def pk(cid): return PREFIX.sub('', cid.lower())

named = rd('docs/character_gap_by_name.tsv')
cn2pk = {}
for r in named:
    nm = r['武将中文名']
    if nm and nm != '-':
        cn2pk.setdefault(nm, pk(r['character_id']))
        short = re.sub(r'^(?:界|神|谋|势|SP|星|乐|威|族|手杀|新杀|旧|移动版|一将成名)', '', nm)
        if short and short != nm: cn2pk.setdefault(short, pk(r['character_id']))

skmap = [r for r in rd('docs/public_skeleton_character_map.tsv') if r['骨骼路径'].endswith('.skel')]
sets_by_pk = collections.defaultdict(set)
for r in skmap:
    if r['对应角色'] != '-' and r['对应皮肤'] != '-':
        sets_by_pk[pk(r['对应角色'])].add(r['对应皮肤'])

ext = json.loads((ROOT / 'docs/official_dynamic_extract.json').read_text(encoding='utf-8'))
NOISE = re.compile(r'(下架|上架|返场|限时|活动|公告|特惠|自选|兑换|购买|获得|获取|打开|商城|签到|宝箱|概率|说明|详情|皮肤包|动态碎片|水晶)')
seen = set(); official = []
for r in ext['rows']:
    skin, hero = r['skin_name'].split('*', 1)
    if NOISE.search(skin) or NOISE.search(hero): continue
    hpk = cn2pk.get(hero) or cn2pk.get(re.sub(r'^(?:界|神|谋|势|SP|星|乐|威|族)', '', hero))
    key = skin + '*' + hero
    if key in seen: continue
    seen.add(key)
    authorized = sets_by_pk.get(hpk, set()) if hpk else set()
    exact = any(skin == s or skin.lower() == s.lower() for s in authorized)
    match = 'matched' if exact else ('variant_shared' if authorized and hpk else 'missing_authorized')
    official.append({'skin_key': 'official::' + (hpk or hero) + '::' + skin,
      'track': 'official', 'hero_key': hpk or hero, 'person_key': hpk or 'unresolved',
      'skin_name': skin, 'quality': r['quality'],
      'existence_evidence': 'official announcement text: ' + r['evidence_url'],
      'source_versions': 'OL/移动版/一将成名/欢乐杀/国际服(按公告对应端)',
      'motion_actions': '动态(公告文本标注，未下载素材)',
      'authorized_match': match,
      'authorized_blob_ref': ';'.join(sorted(authorized)[:2]) if authorized else '-',
      'gap_status': 'covered' if exact else ('variant_shared' if match == 'variant_shared' else 'missing_authorized')})

# 表 B：保留 295 社区轨 + 追加已核验公告范围内 official 轨
bf = ['skin_key','track','hero_key','person_key','skin_name','quality','existence_evidence',
      'source_versions','motion_actions','authorized_match','authorized_blob_ref','gap_status',
      'scope_marker','announcement_year','category']
b = rd('docs/dynamic_skin_existence_index.tsv')
comm = [r for r in b if r['track'] == 'community']
keep = [r for r in b if r['track'] in ('community', 'servant')]
for r in comm:
    r['scope_marker'] = '授权池实有'
    r['announcement_year'] = '-'
    r['category'] = 'hero'
for r in official:
    yr = re.search(r'/(\d{4})\d{4}_', r['existence_evidence'])
    r['scope_marker'] = '已核验下界(11篇公告)'
    r['announcement_year'] = yr.group(1) if yr else '未标注年份'
    r['category'] = 'hero'
wr('docs/dynamic_skin_existence_index.tsv', bf, keep + official)

VERIFIED_SCOPE = '11 篇官方公告纯文本（年份 2016:1 / 2025:1 / 2026:8 / 未标年份:1，URL 见 docs/official_verified_announcement_scope.json）'
UNCOVERED_SCOPE = '2016–2025 其余历史公告、官网/社区逐将图鉴 JS 渲染数据、各端动效标注清单未穷尽；official 轨分母整体 unresolved'
RECON_295 = '295 vs 296：原 296 含 1 个分类回退误计的 -/- 空键（已修 tools/build_skeleton_character_map.py），真实 295=270 武将+25 将灵；无真实皮肤因缺存在性证据被移出，将灵口径仍 25 未调整'
RECON_110 = '110 vs 83：83 用 17 个前缀，110 按 R3 扩展至 24 个前缀（增 new/tw/mobile/jsrg/yi/sp2/refresh/shousha/decade/online/dc_sp/old_sp/dingshangwan），全部保持 variant_shared 候选、不计覆盖'
RECON_2102 = '2,102 拆分：verified_no_motion=0、pending_unresolved=2102，不得全标 not_applicable_no_motion'

# 表 D：纠正 1&2，增加 verified_no_motion / pending_unresolved 两栏与下界标记、回填说明
df = ['dimension','population_layer','denominator','authorized_covered','variant_shared',
      'real_gap','verified_no_motion','pending_unresolved','not_applicable_no_motion',
      'equivalent_coverage','rule_ref','scope_marker','verified_announcement_scope',
      'uncovered_scope','reconciliation_note',
      'servant_total_reference','authorized_servant_dynamic','unresolved_or_no_motion']
n_off = len(official)
m_off = sum(1 for r in official if r['authorized_match'] == 'matched')
v_off = sum(1 for r in official if r['authorized_match'] == 'variant_shared')
miss_off = sum(1 for r in official if r['authorized_match'] == 'missing_authorized')
heroes_off = len({r['hero_key'] for r in official})
heroes_miss = len({r['hero_key'] for r in official if r['authorized_match'] == 'missing_authorized'})
rows = [
 {'dimension':'hero','population_layer':'unresolved_official','denominator':2207,
  'authorized_covered':2207,'variant_shared':110,'real_gap':0,
  'verified_no_motion':0,'pending_unresolved':2207,'not_applicable_no_motion':0,
  'equivalent_coverage':0,'rule_ref':'R1;R2;R4;R9（官方并集逐条核验未完成）'},
 {'dimension':'hero','population_layer':'crossover','denominator':1089,
  'authorized_covered':1089,'variant_shared':0,'real_gap':0,
  'verified_no_motion':0,'pending_unresolved':0,'not_applicable_no_motion':0,
  'equivalent_coverage':0,'rule_ref':'R4'},
 {'dimension':'static_skin','population_layer':'unresolved_official','denominator':2282,
  'authorized_covered':996,'variant_shared':0,'real_gap':1286,
  'verified_no_motion':0,'pending_unresolved':1286,'not_applicable_no_motion':0,
  'equivalent_coverage':0,'rule_ref':'R4;R10'},
 {'dimension':'voice','population_layer':'unresolved_official','denominator':2282,
  'authorized_covered':1557,'variant_shared':0,'real_gap':725,
  'verified_no_motion':0,'pending_unresolved':725,'not_applicable_no_motion':0,
  'equivalent_coverage':0,'rule_ref':'R4;R10'},
 {'dimension':'dynamic_skeleton','population_layer':'official_classic','denominator':'unresolved',
  'authorized_covered':m_off,'variant_shared':v_off+110,'real_gap':'unresolved',
  'verified_no_motion':0,'pending_unresolved':2102,'not_applicable_no_motion':'unresolved',
  'equivalent_coverage':0,
  'rule_ref':'R5;R8;R9;R10（分母未落地，禁止写已证实0套；原2102条统一待核实 unresolved）'},
 {'dimension':'dynamic_skeleton','population_layer':'official_verified_scope','denominator':n_off,
  'authorized_covered':m_off,'variant_shared':v_off,'real_gap':miss_off,
  'verified_no_motion':0,'pending_unresolved':'unresolved',
  'not_applicable_no_motion':0,'equivalent_coverage':0,
  'rule_ref':'R10（仅 %d 篇已核验公告纯文本范围内，非全量）'%ext['announcements_fetched']},
 {'dimension':'dynamic_skeleton','population_layer':'community_diy','denominator':len(comm),
  'authorized_covered':len(comm),'variant_shared':0,'real_gap':0,
  'verified_no_motion':0,'pending_unresolved':0,'not_applicable_no_motion':1089,
  'equivalent_coverage':0,'rule_ref':'R5;R10（授权池内真实存在的社区动皮无遗漏，非全网社区动皮收齐）'},
]
for r in rows:
    layer=r['population_layer']; dim=r['dimension']
    if layer == 'official_verified_scope':
        r['scope_marker'] = '已核验下界(154套,非官方全量)'
        r['verified_announcement_scope'] = VERIFIED_SCOPE
        r['uncovered_scope'] = UNCOVERED_SCOPE
        r['reconciliation_note'] = RECON_295 + '；' + RECON_110 + '；' + RECON_2102
    elif layer == 'official_classic':
        r['scope_marker'] = '整体unresolved'
        r['verified_announcement_scope'] = '下界 154 套（11 篇公告）'
        r['uncovered_scope'] = UNCOVERED_SCOPE
        r['reconciliation_note'] = RECON_2102 + '；' + RECON_110
    elif layer == 'community_diy':
        r['scope_marker'] = '授权池实有'
        r['verified_announcement_scope'] = '去重池 295 套实际骨骼存在性证据'
        r['uncovered_scope'] = '仅授权池内真实存在的社区动皮无遗漏，非全网社区动皮收齐'
        r['reconciliation_note'] = RECON_295
    else:
        r['scope_marker'] = '整体unresolved'
        r['verified_announcement_scope'] = '规则层分母（非动效存在性清单）'
        r['uncovered_scope'] = UNCOVERED_SCOPE
        r['reconciliation_note'] = RECON_110 + '；' + RECON_2102
sv = json.loads((ROOT / 'docs/servant_dynamic_summary.json').read_text(encoding='utf-8'))
for r in rows:
    r['servant_total_reference'] = '-'
    r['authorized_servant_dynamic'] = '-'
    r['unresolved_or_no_motion'] = '-'
rows.append({
 'dimension':'dynamic_skeleton','population_layer':'servant_57_reference',
 'denominator':57,
 'authorized_covered':'%d人/%d套'%(sv['authorized_servant_dynamic_people'],sv['authorized_servant_dynamic_sets']),
 'variant_shared':0,'real_gap':sv['real_gap_people'],
 'verified_no_motion':sv['by_status'].get('not_applicable_no_motion',0),
 'pending_unresolved':sv['by_status'].get('unresolved_or_no_motion',0),
 'not_applicable_no_motion':sv['by_status'].get('not_applicable_no_motion',0),
 'equivalent_coverage':0,
 'rule_ref':'R5;R10（BWIKI 将灵图鉴 57 名单；皮肤名+官方动态证据精确对齐，严禁同名武将任意骨骼充数）',
 'scope_marker':'57将灵全量核对',
 'verified_announcement_scope':'BWIKI 将灵图鉴 57 将灵 + 204 个皮肤页动态获取方式文本证据（79 套官方动皮/35 人）',
 'uncovered_scope':'20 人 / 38 套官方动皮在授权池无精确皮肤名命中（real_gap）；22 人无官方动皮文本证据或跨 IP 联动（不摊派缺口）',
 'reconciliation_note':'295 vs 296 差 1 套为分类回退误计的 -/- 空键，不落在将灵分类；原 25 套 image/servant 与 assets/dynamic/servant 专用目录骨骼为 Q 版阿豪/阿乐/鲲鹏等，与 57 官方将灵 0 命中；57 将灵真实命中 15 人/19 套均挂在同名武将+皮肤名路径，已含于 270 武将动皮套内。',
 'servant_total_reference':57,
 'authorized_servant_dynamic':'%d人/%d套'%(sv['authorized_servant_dynamic_people'],sv['authorized_servant_dynamic_sets']),
 'unresolved_or_no_motion':sv['by_status'].get('not_applicable_no_motion',0)+sv['by_status'].get('unresolved_or_no_motion',0),
})
wr('docs/gap_ledger.tsv', df, rows)

# 已核验公告范围清单（纯文本 URL 与年份），供后续增量补测
ann = collections.Counter()
ann_year = collections.Counter()
for r in official:
    u = r['existence_evidence'].replace('official announcement text: ', '')
    ann[u] += 1
    ann_year[r['announcement_year']] += 1
scope = {
  'scope_marker': '已核验下界',
  'official_track_status': 'unresolved',
  'verified_sets': len(official),
  'announcements_fetched': ext['announcements_fetched'],
  'announcements': [{'url': u, 'year': (re.search(r'/(\d{4})\d{4}_', u).group(1)
                     if re.search(r'/(\d{4})\d{4}_', u) else '未标注年份'),
                     'table_B_entries': c} for u, c in sorted(ann.items())],
  'year_distribution': dict(ann_year),
  'uncovered_scope': [
    '2016–2025 其余官方公告内的传说动态/限定动态条目',
    '三国杀 OL / 移动版 / 十周年 / 欢乐杀 / 国际服逐将图鉴 JS 渲染数据（纯文本不可逐条取）',
    '各端逐套皮肤动效标注清单与历史下架/返场公告'],
  'incremental_rule': '下一步仅按官方公告纯文本增量补未覆盖部分，零素材文件；四重零残留 0 命中 PASS 不变',
}
(ROOT / 'docs/official_verified_announcement_scope.json').write_text(
    json.dumps(scope, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')

summary = {
 'official_track_status': 'unresolved',
 'official_verified_announcements': ext['announcements_fetched'],
 'official_verified_scope_sets': n_off,
 'official_verified_scope_heroes': heroes_off,
 'official_verified_scope_matched': m_off,
 'official_verified_scope_variant_shared': v_off,
 'official_verified_scope_missing_authorized': miss_off,
 'official_verified_scope_missing_heroes': heroes_miss,
 'official_dynamic_true_gap': 'unresolved',
 'sanguosha_2102_split': {'verified_no_motion': 0, 'pending_unresolved': 2102},
 'table_B_community_rows': len(comm), 'table_B_official_rows': n_off,
 'variant_shared_candidates': 110,
 'servant_reference': sv,
 'table_B_servant_rows': 57, 'catalog_rows': '147 (88纳入/59排除)',
}
(ROOT / 'docs/ledger_v2_summary.json').write_text(json.dumps(summary, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
print(json.dumps(summary, ensure_ascii=False, indent=2))
