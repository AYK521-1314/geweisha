package com.sgsreplica.core.sgs.ai;

import com.sgsreplica.core.sgs.model.Hero;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** B2 第 7 包（天赋/天梁/天机/天同 共 33 将）构建与 317 池；字段取自 datapack character/dianjiang。 */
public final class B2Pack7Heroes {
    private record Row(int id, String name, int hp, int country, int gender, int... skills) { }

    private static final List<Row> ROWS = List.of(
            new Row(400, "张星彩", 3, 2, 2, 226,227),
            new Row(401, "吴苋", 3, 2, 2, 778,779),
            new Row(402, "孙登", 4, 3, 1, 766),
            new Row(403, "步骘", 3, 3, 1, 288,289),
            new Row(404, "曹昂", 4, 1, 1, 225),
            new Row(405, "诸葛诞", 4, 1, 1, 232,233),
            new Row(406, "刘协", 3, 4, 1, 604,605),
            new Row(407, "曹节", 3, 4, 2, 782,783),
            new Row(408, "董允", 3, 2, 1, 358,359),
            new Row(409, "诸葛瑾", 3, 3, 1, 501,502,503),
            new Row(410, "严畯", 3, 3, 1, 797,2706),
            new Row(411, "李典", 3, 1, 1, 725,2704),
            new Row(412, "司马朗", 3, 1, 1, 269,270),
            new Row(413, "杜畿", 3, 1, 1, 799,800),
            new Row(414, "刘焉", 3, 4, 1, 801,802),
            new Row(415, "张鲁", 3, 4, 1, 259,260,261),
            new Row(416, "孙乾", 3, 2, 1, 378,379),
            new Row(417, "秦宓", 3, 2, 1, 790,791,792),
            new Row(418, "薛综", 3, 3, 1, 793,794),
            new Row(419, "潘濬", 3, 3, 1, 803,804),
            new Row(420, "戏志才", 3, 1, 1, 51,376,377),
            new Row(421, "郭皇后", 3, 1, 2, 763,762),
            new Row(422, "王粲", 3, 4, 1, 805,806,807),
            new Row(423, "蔡邕", 3, 4, 1, 795,796),
            new Row(424, "SP孙尚香", 3, 2, 2, 250,251),
            new Row(425, "SP徐庶", 3, 2, 1, 462,463),
            new Row(426, "SP庞统", 3, 3, 1, 808,809),
            new Row(427, "SP庞德", 4, 1, 1, 282,70),
            new Row(428, "SP蔡文姬", 3, 1, 2, 264,265),
            new Row(429, "SP姜维", 4, 1, 1, 255,257),
            new Row(430, "SP黄月英", 3, 4, 2, 271,272),
            new Row(431, "SP太史慈", 4, 4, 1, 811),
            new Row(1994, "步骘", 3, 3, 1, 288,2536)
    );

    private B2Pack7Heroes() {
    }

    public static List<Hero> pack7All() {
        List<Hero> out = new ArrayList<>(ROWS.size());
        for (Row r : ROWS) {
            List<Integer> sk = new ArrayList<>();
            for (int s : r.skills()) {
                sk.add(s);
            }
            out.add(new Hero(r.id(), r.name(), r.hp(), sk, r.gender(), r.country(), 0));
        }
        return Collections.unmodifiableList(out);
    }

    public static List<Hero> mixedPool317() {
        List<Hero> out = new ArrayList<>(B2Pack6Heroes.mixedPool284());
        out.addAll(pack7All());
        return Collections.unmodifiableList(out);
    }
}
