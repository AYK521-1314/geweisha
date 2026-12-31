package com.sgsreplica.core.sgs.ai;

import com.sgsreplica.core.sgs.model.Hero;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * B1-3a 经典神将 12 将（cid 201-212）：字段逐项照抄 datapack app.config.character.json，
 * 与 2026-12-29 基准日官网及 7/2、9/10 官方公告对齐（212 神甘宁 hp=6 / InitHP=3 唯一非满血开局）。
 */
public final class ShenHeroes {
    private record Row(int id, String name, int hp, int initialHp, Integer... skills) { }

    private static final List<Row> ROWS = List.of(
            new Row(201, "神关羽", 5, 0, 3645, 3646),
            new Row(202, "神吕蒙", 3, 0, 303, 304),
            new Row(203, "神周瑜", 4, 0, 305, 306),
            new Row(204, "神诸葛亮", 3, 0, 307, 308, 309),
            new Row(205, "神曹操", 3, 0, 310, 311),
            new Row(206, "神吕布", 5, 0, 312, 313, 314, 315),
            new Row(207, "神赵云", 2, 0, 316, 317),
            new Row(208, "神司马懿", 4, 0, 318, 319, 320),
            new Row(209, "神刘备", 6, 0, 3647, 3648),
            new Row(210, "神陆逊", 4, 0, 174, 175, 176),
            new Row(211, "神张辽", 5, 0, 177, 178, 3932),
            new Row(212, "神甘宁", 6, 3, 179, 180)
    );

    private ShenHeroes() {
    }

    public static List<Hero> all() {
        List<Hero> out = new ArrayList<>();
        for (Row r : ROWS) {
            // datapack 12 将统一 country=5(神)、gender=1(男)
            out.add(new Hero(r.id, r.name, r.hp, List.of(r.skills), 1, 5, r.initialHp));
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

    /** 74 将 + 经典神将 12 将 = 86 将混合池（不动旧 74 池基线）。 */
    public static List<Hero> mixedPool86() {
        List<Hero> out = new ArrayList<>(YinLeiHeroes.mixedPool74());
        out.addAll(all());
        return Collections.unmodifiableList(out);
    }

    /** B1-3b 线上神武 13 将（cid 213–224、226）：字段照抄 datapack 并与 2026 官方公告对齐；
     * 224 神孙权势力按 2026-01-08 新品公告「吴」取 country=3（datapack country=5 差异只读披露）。 */
    public static List<Hero> shenWu13() {
        List<Hero> out = new ArrayList<>();
        out.add(new Hero(213, "神姜维", 4, List.of(322, 323, 324), 1, 5, 0));
        out.add(new Hero(214, "神马超", 4, List.of(325, 326), 1, 5, 0));
        out.add(new Hero(215, "神张飞", 4, List.of(327, 328), 1, 5, 0));
        out.add(new Hero(216, "神张角", 4, List.of(329, 330, 331, 332), 1, 5, 0));
        out.add(new Hero(217, "神邓艾", 4, List.of(333, 334, 335), 1, 5, 0));
        out.add(new Hero(218, "神典韦", 4, List.of(337, 338, 339), 1, 5, 0));
        out.add(new Hero(219, "神许褚", 5, List.of(340, 341), 1, 5, 0));
        out.add(new Hero(220, "神华佗", 3, List.of(342, 343, 344), 1, 5, 0));
        out.add(new Hero(221, "神黄忠", 4, List.of(345, 346), 1, 5, 0));
        out.add(new Hero(222, "神庞统", 1, List.of(347, 348, 349), 1, 5, 0));
        out.add(new Hero(223, "神钟会", 4, List.of(508, 509, 510), 1, 5, 0));
        out.add(new Hero(224, "神孙权", 4, List.of(3764, 3765, 3766), 1, 3, 0));
        out.add(new Hero(226, "神曹丕", 4, List.of(3864, 3865), 1, 5, 0));
        return Collections.unmodifiableList(out);
    }

    /** 86 池 + 线上神武 13 将 = 99 池（旧 mixedPool86 原样保留）。 */
    public static List<Hero> mixedPool99() {
        List<Hero> out = new ArrayList<>(mixedPool86());
        out.addAll(shenWu13());
        return Collections.unmodifiableList(out);
    }

    public static Hero findPoolHeroById(int generalId) {
        for (Hero h : mixedPool86()) {
            if (h.getGeneralId() == generalId) {
                return h;
            }
        }
        return null;
    }
}
