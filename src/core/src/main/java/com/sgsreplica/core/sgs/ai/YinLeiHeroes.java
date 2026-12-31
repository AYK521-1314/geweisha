package com.sgsreplica.core.sgs.ai;

import com.sgsreplica.core.sgs.model.Hero;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** B1-2b 阴包 8 将（cid 90-97）+ 雷包 8 将（cid 98-105）：字段逐行照抄 datapack character.json。 */
public final class YinLeiHeroes {
    private record Row(int id, String name, int hp, int country, int gender, Integer... skills) { }

    private static final List<Row> ROWS = List.of(
            new Row(90, "严颜", 4, 2, 1, 141),
            new Row(91, "王平", 4, 2, 1, 142, 143),
            new Row(92, "陆绩", 3, 3, 1, 144, 145, 146),
            new Row(93, "孙亮", 3, 3, 1, 147, 148, 149),
            new Row(94, "王基", 3, 1, 1, 273, 274),
            new Row(95, "蒯良蒯越", 3, 1, 1, 150, 151),
            new Row(96, "许攸", 3, 4, 1, 152, 153, 154),
            new Row(97, "卢植", 3, 4, 1, 155, 156),
            new Row(98, "陈到", 4, 2, 1, 2702),
            new Row(99, "诸葛瞻", 3, 2, 1, 158, 159),
            new Row(100, "周妃", 3, 3, 2, 160, 161),
            new Row(101, "陆抗", 4, 3, 1, 162, 163, 164),
            new Row(102, "郝昭", 4, 1, 1, 166),
            new Row(103, "毌丘俭", 4, 1, 1, 167, 168),
            new Row(104, "袁术", 4, 4, 1, 202, 203),
            new Row(105, "张绣", 4, 4, 1, 170, 171)
    );

    private YinLeiHeroes() {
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

    /** 58 将 + 阴雷 16 将 = 74 将混合池（不动 B1-2a 的 mixedPool58 旧基线）。 */
    public static List<Hero> mixedPool74() {
        List<Hero> out = new ArrayList<>(LinShanHeroes.mixedPool58());
        out.addAll(all());
        return Collections.unmodifiableList(out);
    }

    public static Hero findPoolHeroById(int generalId) {
        for (Hero h : mixedPool74()) {
            if (h.getGeneralId() == generalId) {
                return h;
            }
        }
        return null;
    }
}
