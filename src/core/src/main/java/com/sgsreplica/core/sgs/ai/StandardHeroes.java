package com.sgsreplica.core.sgs.ai;

import com.sgsreplica.core.sgs.model.Hero;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** 标准包正式 26 将静态表（字段来自 datapack character.json，排除 1742 体验占位将；不内嵌绝对路径）。 */
public final class StandardHeroes {
    private record Row(int id, String name, int hp, int country, int gender, int... skills) { }

    private static final List<Row> ROWS = List.of(
            new Row(1, "刘备", 4, 2, 1, 31, 32),
            new Row(2, "关羽", 4, 2, 1, 33),
            new Row(3, "张飞", 4, 2, 1, 34),
            new Row(4, "诸葛亮", 3, 2, 1, 35, 36),
            new Row(5, "赵云", 4, 2, 1, 37),
            new Row(6, "马超", 4, 2, 1, 70, 38),
            new Row(7, "黄月英", 3, 2, 2, 39, 40),
            new Row(8, "孙权", 4, 3, 1, 53, 54),
            new Row(9, "甘宁", 4, 3, 1, 57),
            new Row(10, "吕蒙", 4, 3, 1, 63),
            new Row(11, "黄盖", 4, 3, 1, 62),
            new Row(12, "周瑜", 3, 3, 1, 55, 56),
            new Row(13, "大乔", 3, 3, 2, 60, 61),
            new Row(14, "陆逊", 3, 3, 1, 58, 59),
            new Row(15, "孙尚香", 3, 3, 2, 41, 69),
            new Row(16, "曹操", 4, 1, 1, 42, 43),
            new Row(17, "司马懿", 3, 1, 1, 47, 48),
            new Row(18, "夏侯惇", 4, 1, 1, 49),
            new Row(19, "张辽", 4, 1, 1, 44),
            new Row(20, "许褚", 4, 1, 1, 50),
            new Row(21, "郭嘉", 3, 1, 1, 51, 52),
            new Row(22, "甄姬", 3, 1, 2, 45, 46),
            new Row(23, "华佗", 3, 4, 1, 64, 65),
            new Row(24, "吕布", 4, 4, 1, 66),
            new Row(25, "貂蝉", 3, 4, 2, 67, 68),
            new Row(26, "华雄", 6, 4, 1, 495)
    );

    private StandardHeroes() {
    }

    private static Hero toHero(Row r) {
        List<Integer> sk = new ArrayList<>();
        for (int s : r.skills()) {
            sk.add(s);
        }
        return new Hero(r.id(), r.name(), r.hp(), sk, r.gender(), r.country());
    }

    /** 全量 26 将副本（按 CharacterId 升序）。 */
    public static List<Hero> all() {
        List<Hero> out = new ArrayList<>();
        for (Row r : ROWS) {
            out.add(toHero(r));
        }
        return out;
    }

    /** 按种子确定性从标准 26 将中抽取 playerCount 名（独立 Random，不消耗引擎洗牌随机流）。 */
    public static List<Hero> deal(int playerCount, long seed) {
        List<Hero> pool = all();
        Collections.shuffle(pool, new Random(seed ^ 0x5DEECE66DL));
        return new ArrayList<>(pool.subList(0, Math.min(playerCount, pool.size())));
    }
}
