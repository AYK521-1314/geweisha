package com.sgsreplica.core.sgs.ai;

import com.sgsreplica.core.sgs.model.Hero;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** B1-1 真风包 8 将（cid 27-34）+ 真火包 8 将（cid 35-42）：字段逐行照抄 datapack character.json（exType 非混入行）。 */
public final class FengHuoHeroes {
    private record Row(int id, String name, int hp, int country, int gender, Integer... skills) {
    }

    private static final List<Row> ROWS = List.of(
            new Row(27, "黄忠", 4, 2, 1, 297),
            new Row(28, "魏延", 4, 2, 1, 295, 296),
            new Row(29, "夏侯渊", 4, 1, 1, 363),
            new Row(30, "曹仁", 4, 1, 1, 370, 371),
            new Row(31, "小乔", 3, 3, 2, 382, 76),
            new Row(32, "周泰", 4, 3, 1, 466, 467),
            new Row(33, "张角", 3, 4, 1, 755, 79, 80),
            new Row(34, "于吉", 3, 4, 1, 469),
            new Row(35, "典韦", 4, 1, 1, 91),
            new Row(36, "荀彧", 3, 1, 1, 92, 93),
            new Row(37, "庞统", 3, 2, 1, 94, 95),
            new Row(38, "卧龙诸葛亮", 3, 2, 1, 96, 97, 98),
            new Row(39, "太史慈", 4, 3, 1, 99),
            new Row(40, "庞德", 4, 4, 1, 70, 364),
            new Row(41, "颜良文丑", 4, 4, 1, 101),
            new Row(42, "袁绍", 4, 4, 1, 102, 103)
    );

    private FengHuoHeroes() {
    }

    public static List<Hero> all() {
        List<Hero> out = new ArrayList<>();
        for (Row r : ROWS) {
            out.add(new Hero(r.id, r.name, r.hp, List.of(r.skills), r.gender, r.country));
        }
        return Collections.unmodifiableList(out);
    }

    public static Hero byId(int generalId) {
        for (Hero h : all()) {
            if (h.getGeneralId() == generalId) {
                return h;
            }
        }
        return null;
    }

    /** 标准 26 + 风火 16 共 42 将混合池（供 B1-1 军争牌堆自对局验收随机发将，同种子洗牌确定）。 */
    public static List<Hero> mixedPool() {
        List<Hero> out = new ArrayList<>(StandardHeroes.all());
        out.addAll(all());
        return out;
    }
}
