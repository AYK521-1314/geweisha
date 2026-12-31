#!/usr/bin/env python3
"""BWIKI 纯文本元数据：57 将灵名单与其皮肤页「皮肤名*武将名」清单，不下载任何图片/音频/骨骼。"""
import concurrent.futures, json, re, urllib.parse, urllib.request
from pathlib import Path
ROOT=Path('/workspace')
SERVANTS=['猪猪侠','神吕蒙','司马一一','赵襄','神陆逊','小闪','周夷','曹纯','张琪瑛','神关羽','关索','花鬘','伍六七','小杀','神曹操','曹婴','诸葛果','年兽','神赵云','灵雎','神周瑜','超人强','郭小野','张飞','鸡大保','孙策','孙尚香','吕布','周妃','孟获','小乔','戏志才','祝融','诸葛亮','大乔','姜维','郭嘉','陆逊','关羽','貂蝉','荀攸','关银屏','曹叡','郭皇后','孙登','华雄','袁绍','张嶷','马忠','郭淮','孙鲁班','徐盛','蹋顿','文聘','祖茂','张梁','公孙瓒']
def get(params, timeout=20):
    u='https://wiki.biligame.com/sgs/api.php?'+urllib.parse.urlencode(params)
    try:
        return json.loads(urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':'Mozilla/5.0'}),timeout=timeout).read().decode('utf-8'))
    except Exception:
        return {}
def probe(name):
    d=get({'action':'query','list':'search','srsearch':'intitle:'+name,'srlimit':50,'format':'json'})
    titles=[x['title'] for x in d.get('query',{}).get('search',[])]
    skins=[t.split('*',1)[0] for t in titles if '*' in t and t.split('*',1)[1]==name]
    return name, sorted(set(skins))
with concurrent.futures.ThreadPoolExecutor(max_workers=10) as ex:
    res=dict(ex.map(probe,SERVANTS))
out={'source':'https://wiki.biligame.com/sgs/将灵图鉴','servant_total':len(SERVANTS),
     'metadata_only':True,'servants':{k:v for k,v in res.items()}}
(ROOT/'docs/servant_skin_catalog_bwiki.json').write_text(json.dumps(out,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
with (ROOT/'docs/servant_skin_catalog_bwiki.tsv').open('w',encoding='utf-8',newline='') as f:
    f.write('servant_name\tskin_name\tskin_page\tis_servant_reference\n')
    for k,v in res.items():
        for s in v:
            f.write('%s\t%s\t%s*%s\t1\n'%(k,s,s,k))
print('servants',len(SERVANTS),'with_skin_pages',sum(1 for v in res.values() if v),'total_skin_pages',sum(len(v) for v in res.values()))
for k in SERVANTS[:15]: print(' ',k,res[k][:6])
