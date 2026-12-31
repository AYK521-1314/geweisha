package com.sgsreplica.core.sgs.ai;

import com.sgsreplica.core.sgs.model.Hero;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** B2 第 6 包（一将 2022/2023/2025 共 33 将）构建与 284 池；字段取自 datapack character/dianjiang。 */
public final class B2Pack6Heroes {
    private record Row(int id, String name, int hp, int country, int gender, int... skills) { }

    private static final List<Row> ROWS = List.of(
            new Row(1150, "陆凯", 4, 3, 1, 1942, 1943),
            new Row(1151, "李婉", 3, 1, 2, 1944, 1945),
            new Row(1152, "轲比能", 4, 4, 1, 1961),
            new Row(1153, "诸葛尚", 3, 2, 1, 1976, 1977),
            new Row(1154, "武安国", 4, 4, 1, 2384, 2385),
            new Row(1155, "韩龙", 4, 1, 1, 2386, 2387),
            new Row(1156, "苏飞", 4, 3, 1, 2541),
            new Row(1157, "谯周", 3, 2, 1, 2546, 2547),
            new Row(1158, "孙礼", 4, 1, 1, 2553),
            new Row(1159, "陈式", 4, 2, 1, 2552),
            new Row(1171, "费曜", 4, 1, 1, 2554),
            new Row(1172, "夏侯楙", 4, 1, 1, 2550, 2551),
            new Row(1690, "徐琨", 4, 3, 1, 2673),
            new Row(1691, "司马孚", 3, 1, 1, 2681, 2682),
            new Row(1692, "令狐愚", 4, 1, 1, 2691),
            new Row(1693, "宣公主", 4, 1, 2, 2742, 2743),
            new Row(1694, "奇巧马钧", 3, 1, 1, 2762, 2763, 2764),
            new Row(1695, "传械马钧", 3, 1, 1, 2765, 2766),
            new Row(1696, "马钧", 3, 1, 1, 2767, 2768),
            new Row(1697, "修爵裴秀", 3, 4, 1, 2791, 2792),
            new Row(1698, "裴秀", 3, 4, 1, 2793, 2794),
            new Row(1721, "怀刃伍孚", 3, 4, 1, 2862, 2863),
            new Row(1722, "张燕", 4, 4, 1, 2871, 2872),
            new Row(1724, "伍孚", 3, 4, 1, 2864, 2865),
            new Row(1725, "张奂", 4, 4, 1, 3708, 3709),
            new Row(1726, "SP蒲元", 4, 2, 1, 3508, 3509, 3510),
            new Row(1727, "SP蒲元", 3, 2, 1, 3511, 3512),
            new Row(1729, "荀勖", 3, 1, 1, 3600, 3601),
            new Row(1730, "勘律荀勖", 3, 1, 1, 3602, 3603),
            new Row(1732, "于毒", 5, 4, 1, 3950, 3951),
            new Row(1733, "于毒二号", 4, 4, 1, 3952, 3953),
            new Row(1734, "舒劭一号", 4, 4, 1, 3984, 3985),
            new Row(1735, "舒劭二号", 4, 4, 1, 3986, 3987));

    private B2Pack6Heroes() {
    }

    public static List<Hero> pack6All() {
        List<Hero> out = new ArrayList<>();
        for (Row r : ROWS) {
            List<Integer> sk = new ArrayList<>();
            for (int s : r.skills()) {
                sk.add(s);
            }
            out.add(new Hero(r.id(), r.name(), r.hp(), sk, r.gender(), r.country(), 0));
        }
        return out;
    }

    /** 当前 B2 联调池：251 池 + P06 33 将 = 284 池。 */
    public static List<Hero> mixedPool284() {
        List<Hero> out = new ArrayList<>(B2Pack5Heroes.mixedPool251());
        out.addAll(pack6All());
        return Collections.unmodifiableList(out);
    }
}
