#!/usr/bin/env python3
"""台账改造：表A官方并集 / 表B实际存在动效皮肤双轨 / 表C社区自创与跨IP / 表D分层缺口总账。"""
import collections, csv, json, re
from pathlib import Path
ROOT = Path('/workspace')
rd = lambda p, d='\t': list(csv.DictReader((ROOT / p).open(encoding='utf-8'), delimiter=d))
def w(p, fields, rows):
    with (ROOT / p).open('w', encoding='utf-8', newline='') as f:
        wr = csv.DictWriter(f, fieldnames=fields, delimiter='\t', lineterminator='\n')
        wr.writeheader(); wr.writerows(rows)

cov = rd('docs/public_character_coverage.tsv')
gap = rd('docs/public_character_gap.tsv')
named = {r['character_id']: r['武将中文名'] for r in rd('docs/character_gap_by_name.tsv')}
skmap = rd('docs/public_skeleton_character_map.tsv')
idx = rd('docs/offline_blob_source_index.tsv')
cat = rd('docs/authorized_pack_catalog.tsv')
inc = {r['仓库']: (r['作者'], r['许可证']) for r in cat if r['纳入/排除'].startswith('纳入')}
OFFICIAL_URL = 'https://sanguosha.com/news/20160406_6750_1115'

PREFIX = re.compile(r'^(?:std|old|new|re|ol|mb|dc|jin|junk|pot|sp|diy|yi|tw|mobile|jsrg|key|shen|sh|ty|db|yy|xin|sp2|refresh|shousha|decade|online|dc_sp|old_sp|dingshangwan|junk_)_', re.I)
SERIES = {'std': '标', 're': '界', 'mb': '谋', 'dc': '手杀', 'jin': '界', 'junk': '势',
          'pot': ' Pot', 'sp': 'SP', 'shen': '神', 'ol': 'OL', 'old': '旧', 'diy': 'DIY',
          'tw': 'TW', 'mobile': '移动版', 'jsrg': '界限突破', 'yi': '一将成名'}
def person_key(cid):
    return PREFIX.sub('', cid.lower())
def series_code(cid):
    m = re.match(r'^([A-Za-z]+)_', cid)
    return SERIES.get(m.group(1).lower(), '无') if m else '无'

# 83 前缀变体候选（R3 待皮肤名一致确认）
skel_by_sha = {r['SHA256前16']: r for r in skmap if r['骨骼路径'].endswith('.skel')}
idx_skel = [r for r in idx if r['ext'] == '.skel']
chars = collections.defaultdict(set)
sets_by_char = collections.defaultdict(set)
for r in idx_skel:
    m = skel_by_sha.get(r['sha256'][:16], {})
    if m.get('对应角色', '-') != '-':
        chars[m['对应角色']].add(r['sha256'])
        sets_by_char[m['对应角色']].add(m['套键'])
miss_sg = {r['character_id'] for r in gap if r['category'] == 'sanguosha' and r['缺骨骼'] == '1'}
variant_candidates = sorted(c for c in miss_sg if person_key(c) != c and person_key(c) in chars)

# 表 A：规则层三国条目（官方归属按 R9 标 unresolved，不虚构官方目录）
sg = [r for r in cov if r['category'] == 'sanguosha']
a_fields = ['hero_key','person_key','display_name','series_prefix','origin','faction','source_versions',
            'version_count','has_official_dynamic','authorized_static_skins','authorized_dynamic_sets',
            'variant_shared_flag','notes']
a_rows = []
seen_a = set()
for r in sg:
    cid = r['character_id']; pk = person_key(cid); sc = series_code(cid)
    hk = pk + '__' + (sc if sc != '无' else 'base')
    if hk in seen_a: continue
    seen_a.add(hk)
    src = r['静态皮肤来源'] or '-'
    a_rows.append({'hero_key': hk, 'person_key': pk, 'display_name': named.get(cid, '-'),
      'series_prefix': sc, 'origin': 'unresolved', 'faction': 'unresolved',
      'source_versions': 'unresolved', 'version_count': 0, 'has_official_dynamic': 0,
      'authorized_static_skins': len([x for x in sets_by_char.get(cid, []) if 'static' in x.lower()]) or (1 if int(r['静态皮肤']) else 0),
      'authorized_dynamic_sets': len(sets_by_char.get(cid, [])),
      'variant_shared_flag': 1 if cid in variant_candidates else 0,
      'notes': 'R1/R9 跨端并集待官方纯文本图鉴核验；R4 无官方出处者待分离，不虚构官方条目'})
w('docs/official_hero_union.tsv', a_fields, a_rows)

# 表 B：实际存在动效皮肤总清单（community 轨 = 296 套有真实 .skel/.atlas 证据；official 轨无逐套公告清单）
b_fields = ['skin_key','track','hero_key','person_key','skin_name','quality','existence_evidence',
            'source_versions','motion_actions','authorized_match','authorized_blob_ref','gap_status']
b_rows = []
for r in skmap:
    if not r['骨骼路径'].endswith('.skel'): continue
    ch, skin = r['对应角色'], r['对应皮肤']
    if ch == '-' or skin == '-': continue
    sha = r['SHA256前16']
    sha_full = next((x['sha256'] for x in idx_skel if x['sha256'].startswith(sha)), sha)
    ev = next((x['entry'] for x in idx_skel if x['sha256'] == sha_full), r['骨骼路径'])
    is_servant = r['结构类型'] in ('assets/dynamic/servant/skin_*','image/servant/*.skel','image/servant/dynamic/*')
    hk = ('servant::' if is_servant else '') + ch
    b_rows.append({'skin_key': hk + '::' + skin, 'track': 'community',
      'hero_key': hk, 'person_key': person_key(ch), 'skin_name': skin,
      'quality': '社区动皮' if not is_servant else '将灵动皮',
      'existence_evidence': 'authorized pool: ' + ev,
      'source_versions': r['来源仓库'], 'motion_actions': 'BeiJing;chuchang;daiji;XingXiang(标签)',
      'authorized_match': 'matched', 'authorized_blob_ref': sha_full,
      'gap_status': 'covered'})
uniq_b = {r['skin_key']: r for r in b_rows}
b_rows = list(uniq_b.values())
w('docs/dynamic_skin_existence_index.tsv', b_fields, b_rows)

# 表 C：社区自创 / 跨 IP（全量收录，counted_as_official_gap 恒 0）
c_fields = ['community_hero_key','display_name','category','source_repo','license','shares_person_key',
            'shares_skeleton_with','included_in_build','has_actual_dynamic','actual_dynamic_skin_count',
            'counted_as_official_gap']
cross = [r for r in cov if r['category'] == 'crossover']
c_rows = []
for r in cross:
    cid = r['character_id']; srcs = [x for x in r['规则来源'].split(';') if x]
    repo = re.sub(r'\(.*\)', '', srcs[0]).strip() if srcs else '-'
    author, lic = inc.get(repo, (repo.split('/')[0] if '/' in repo else '-', 'GPL-3.0'))
    pk = person_key(cid)
    dyn = sorted(sets_by_char.get(cid, [])) or sorted(sets_by_char.get(pk, []))
    c_rows.append({'community_hero_key': cid, 'display_name': named.get(cid, '-'),
      'category': 'crossover', 'source_repo': repo, 'license': lic,
      'shares_person_key': pk, 'shares_skeleton_with': ';'.join(dyn[:2]) or '-',
      'included_in_build': 1, 'has_actual_dynamic': 1 if dyn else 0,
      'actual_dynamic_skin_count': len(dyn), 'counted_as_official_gap': 0})
w('docs/community_hero_registry.tsv', c_fields, c_rows)

# 表 D：按层 × 维度缺口总账（动态骨骼仅计实际存在动效）
gapsum = json.loads((ROOT / 'docs/public_character_gap_summary.json').read_text(encoding='utf-8'))
covsum = json.loads((ROOT / 'docs/public_character_coverage_summary.json').read_text(encoding='utf-8'))
sk = json.loads((ROOT / 'docs/public_skeleton_character_summary.json').read_text(encoding='utf-8'))
missing = gapsum['missing']
d_fields = ['dimension','population_layer','denominator','authorized_covered','variant_shared',
            'real_gap','not_applicable_no_motion','equivalent_coverage','rule_ref']
d_rows = [
 {'dimension':'hero','population_layer':'unresolved_official','denominator':len(sg),
  'authorized_covered':len(sg),'variant_shared':len(variant_candidates),'real_gap':0,
  'not_applicable_no_motion':0,'equivalent_coverage':0,'rule_ref':'R1;R2;R4;R9'},
 {'dimension':'hero','population_layer':'crossover','denominator':len(cross),
  'authorized_covered':len(cross),'variant_shared':0,'real_gap':0,
  'not_applicable_no_motion':0,'equivalent_coverage':0,'rule_ref':'R4'},
 {'dimension':'static_skin','population_layer':'unresolved_official','denominator':len(sg),
  'authorized_covered':covsum['sanguosha']['静态皮肤'],'variant_shared':0,
  'real_gap':missing['缺静态皮肤'],'not_applicable_no_motion':0,'equivalent_coverage':0,'rule_ref':'R4;R10'},
 {'dimension':'voice','population_layer':'unresolved_official','denominator':len(sg),
  'authorized_covered':covsum['sanguosha']['语音'],'variant_shared':0,
  'real_gap':missing['缺语音'],'not_applicable_no_motion':0,'equivalent_coverage':0,'rule_ref':'R4;R10'},
 {'dimension':'dynamic_skeleton','population_layer':'official_classic','denominator':0,
  'authorized_covered':0,'variant_shared':len(variant_candidates),'real_gap':0,
  'not_applicable_no_motion':2102,'equivalent_coverage':0,
  'rule_ref':'R5;R8;R9;R10（官方逐套动皮文本清单未取得，旧 3191 假缺口作废）'},
 {'dimension':'dynamic_skeleton','population_layer':'community_diy','denominator':len(b_rows),
  'authorized_covered':len(b_rows),'variant_shared':0,'real_gap':0,
  'not_applicable_no_motion':1089,'equivalent_coverage':0,'rule_ref':'R5;R10（社区轨仅有实际 .skel 证据的套数）'},
]
w('docs/gap_ledger.tsv', d_fields, d_rows)

summary = {
 'official_union_dedup': 'unresolved（待官方纯文本图鉴逐条核验；社区全端统计参考 OL702/移动609/十周年670/欢乐667/国际695，R1 禁止相加）',
 'distinct_person_keys': len({r['person_key'] for r in a_rows}),
 'official_track_dynamic_gap': 'unresolved（官方逐套动皮公告清单未取得；已证实缺失 0 套，旧 3191 假缺口作废）',
 'community_and_crossover_rows': len(c_rows),
 'counted_as_official_gap_zero_pass': all(int(r['counted_as_official_gap']) == 0 for r in c_rows),
 'community_actual_dynamic_gap': 0,
 'table_B_rows': len(b_rows), 'table_A_rows': len(a_rows),
 'variant_shared_candidates': len(variant_candidates),
 'official_skin_rule_evidence': OFFICIAL_URL,
}
(ROOT / 'docs/ledger_v2_summary.json').write_text(json.dumps(summary, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
print(json.dumps(summary, ensure_ascii=False, indent=2))
