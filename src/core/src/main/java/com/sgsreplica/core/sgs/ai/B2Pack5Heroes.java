package com.sgsreplica.core.sgs.ai;

import com.sgsreplica.core.sgs.model.Hero;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** B2 第 5 包（一将 2013/2014/2015 共 33 将）构建与 251 池；字段取自 datapack character/dianjiang。 */
public final class B2Pack5Heroes {
    private record Row(int id, String name, int hp, int country, int gender, int... skills) { }

    private static final List<Row> ROWS = List.of(
            new Row(310, "曹冲", 3, 1, 1, 441, 442),
            new Row(311, "郭淮", 4, 1, 1, 443),
            new Row(312, "满宠", 3, 1, 1, 444, 445),
            new Row(313, "关平", 4, 2, 1, 446),
            new Row(314, "简雍", 3, 2, 1, 447, 448),
            new Row(315, "刘封", 4, 2, 1, 449),
            new Row(316, "潘璋马忠", 4, 3, 1, 450, 451),
            new Row(317, "虞翻", 3, 3, 1, 452, 453),
            new Row(318, "朱然", 4, 3, 1, 454),
            new Row(319, "伏皇后", 3, 4, 2, 455, 456),
            new Row(320, "李儒", 3, 4, 1, 750, 751, 752),
            new Row(321, "曹真", 4, 1, 1, 477),
            new Row(322, "韩浩史涣", 4, 1, 1, 478, 479),
            new Row(323, "陈群", 3, 1, 1, 480, 481),
            new Row(324, "吴懿", 4, 2, 1, 482),
            new Row(325, "周仓", 4, 2, 1, 483),
            new Row(326, "张松", 3, 2, 1, 484, 485),
            new Row(327, "孙鲁班", 3, 3, 2, 486, 487),
            new Row(328, "朱桓", 4, 3, 1, 396, 397),
            new Row(329, "顾雍", 3, 3, 1, 489, 490),
            new Row(330, "沮授", 3, 4, 1, 491, 492),
            new Row(331, "蔡夫人", 3, 4, 2, 493, 494),
            new Row(332, "曹叡", 3, 1, 1, 730, 731, 732),
            new Row(333, "曹休", 4, 1, 1, 760, 761),
            new Row(334, "钟繇", 3, 1, 1, 734, 735),
            new Row(335, "刘谌", 4, 2, 1, 736, 737),
            new Row(336, "夏侯氏", 3, 2, 2, 738, 739),
            new Row(337, "张嶷", 4, 2, 1, 740, 741),
            new Row(338, "孙休", 3, 3, 1, 742, 743, 744),
            new Row(339, "朱治", 4, 3, 1, 745),
            new Row(340, "全琮", 4, 3, 1, 759),
            new Row(341, "公孙渊", 4, 4, 1, 747),
            new Row(342, "郭图逄纪", 3, 4, 1, 748, 749));

    private B2Pack5Heroes() {
    }

    public static List<Hero> pack5All() {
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

    /** 当前 B2 联调池：218 池 + P05 33 将 = 251 池。 */
    public static List<Hero> mixedPool251() {
        List<Hero> out = new ArrayList<>(B2Pack4Heroes.mixedPool218());
        out.addAll(pack5All());
        return Collections.unmodifiableList(out);
    }
}
