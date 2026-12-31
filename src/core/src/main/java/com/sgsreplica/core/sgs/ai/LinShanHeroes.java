package com.sgsreplica.core.sgs.ai;

import com.sgsreplica.core.sgs.model.Hero;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** B1-2a 林包 8 将（cid 43-50）+ 山包 8 将（cid 51-58）：字段逐行照抄 datapack character.json。 */
public final class LinShanHeroes {
    private record Row(int id, String name, int hp, int country, int gender, Integer... skills) { }

    private static final List<Row> ROWS = List.of(
            new Row(43, "徐晃", 4, 1, 1, 380, 381),
            new Row(44, "曹丕", 3, 1, 1, 105, 106, 107),
            new Row(45, "孙坚", 4, 3, 1, 108),
            new Row(46, "董卓", 8, 4, 1, 109, 110, 111, 112),
            new Row(47, "祝融", 4, 2, 2, 113, 114),
            new Row(48, "孟获", 4, 2, 1, 115, 116),
            new Row(49, "贾诩", 3, 4, 1, 117, 118, 119),
            new Row(50, "鲁肃", 3, 3, 1, 120, 121),
            new Row(51, "张郃", 4, 1, 1, 122),
            new Row(52, "邓艾", 4, 1, 1, 123, 124),
            new Row(53, "姜维", 4, 2, 1, 125, 126),
            new Row(54, "刘禅", 3, 2, 1, 127, 128, 129),
            new Row(55, "孙策", 4, 3, 1, 130, 131, 132),
            new Row(56, "张昭张纮", 3, 3, 1, 133, 134),
            new Row(57, "左慈", 3, 4, 1, 135, 136),
            new Row(58, "蔡文姬", 3, 4, 2, 137, 138)
    );

    private LinShanHeroes() {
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

    /** 标准 26 + 风火 16 + 林山 16 = 58 将混合池（不改 B1-1 的 42 将池以便复现旧基线）。 */
    public static List<Hero> mixedPool58() {
        List<Hero> out = new ArrayList<>(StandardHeroes.all());
        out.addAll(FengHuoHeroes.all());
        out.addAll(all());
        return Collections.unmodifiableList(out);
    }

    /** 左慈化身候选武将池：58 将中排除左慈自身（cid 57），精确 57 名武将。 */
    public static List<Hero> avatarCandidatePool() {
        List<Hero> out = new ArrayList<>();
        for (Hero h : mixedPool58()) {
            if (h.getGeneralId() != 57) {
                out.add(h);
            }
        }
        return Collections.unmodifiableList(out);
    }

    public static Hero findPoolHeroById(int generalId) {
        for (Hero h : mixedPool58()) {
            if (h.getGeneralId() == generalId) {
                return h;
            }
        }
        return null;
    }
}
