package com.sgsreplica.core.sgs.ai;

import com.sgsreplica.core.sgs.model.Hero;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** B2 第 9 包（武庙/隐山之夜/文和乱武/逐鹿天下 31 将）构建与 379 池；字段取自 datapack character/dianjiang。 */
public final class B2Pack9Heroes {
    private record Row(int id, String name, int hp, int country, int gender, int... skills) { }

    private static final List<Row> ROWS = List.of(
            new Row(230, "武诸葛亮", 7, 2, 1, 520,521,522),
            new Row(231, "武陆逊", 3, 3, 1, 523,524,525),
            new Row(232, "武关羽", 5, 2, 1, 526,527,528),
            new Row(233, "武皇甫嵩", 4, 4, 1, 529,530,531),
            new Row(234, "武陆抗", 4, 3, 1, 535,536,537),
            new Row(235, "武张飞", 4, 2, 1, 538,539,540),
            new Row(550, "周夷", 3, 3, 2, 1830,1831),
            new Row(566, "卢弈", 3, 4, 2, 2005,2002),
            new Row(567, "孙翎鸾", 3, 3, 2, 2480,2481),
            new Row(568, "曹轶", 4, 1, 2, 2561,2562),
            new Row(581, "庞凤衣", 3, 2, 2, 2756,2757),
            new Row(582, "郭缇萦", 3, 1, 2, 3740,3741),
            new Row(583, "刘盼兮", 4, 2, 2, 3943,3944),
            new Row(600, "李傕", 6, 4, 1, 819,820),
            new Row(601, "郭汜", 4, 4, 1, 821,822),
            new Row(602, "樊稠", 4, 4, 1, 823),
            new Row(603, "张济", 4, 4, 1, 824,825),
            new Row(604, "梁兴", 4, 4, 1, 834,835),
            new Row(605, "唐姬", 3, 4, 2, 836,837),
            new Row(607, "段煨", 4, 4, 1, 840),
            new Row(608, "张横", 8, 4, 1, 841,842),
            new Row(610, "牛辅", 7, 4, 1, 1957,1958),
            new Row(611, "董翓", 4, 4, 2, 2454,2455),
            new Row(700, "张恭", 3, 1, 1, 2881,2882),
            new Row(701, "吕凯", 3, 2, 1, 1314,2705),
            new Row(702, "卫温诸葛直", 4, 3, 1, 1316),
            new Row(703, "卑弥呼", 3, 4, 2, 1317,1318,1319),
            new Row(707, "张恭一号", 3, 1, 1, 2879,2880),
            new Row(708, "张恭二号", 3, 1, 1, 2881,2882),
            new Row(1986, "李傕郭汜", 4, 4, 1, 2625),
            new Row(53001, "周夷", 4, 3, 2, 1830,4100,1832)
    );

    private B2Pack9Heroes() {
    }

    public static List<Hero> pack9All() {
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

    public static List<Hero> mixedPool379() {
        List<Hero> out = new ArrayList<>(B2Pack8Heroes.mixedPool348());
        out.addAll(pack9All());
        return Collections.unmodifiableList(out);
    }
}
