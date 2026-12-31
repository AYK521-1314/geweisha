package com.sgsreplica.core.sgs.ai;

import com.sgsreplica.core.sgs.model.Hero;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** B2 第 4 包（36 将）构建与 218 池；字段来自 datapack character/dianjiang，保旧池方法不变。 */
public final class B2Pack4Heroes {
    private record Row(int id, String name, int hp, int country, int gender, int... skills) { }

    private static final List<Row> ROWS = List.of(
            new Row(288, "法正", 3, 2, 1, 460,461),
            new Row(289, "马谡", 3, 2, 1, 236,237),
            new Row(290, "徐庶", 4, 2, 1, 705,706),
            new Row(291, "吴国太", 3, 3, 2, 412,413),
            new Row(292, "凌统", 4, 3, 1, 409),
            new Row(293, "徐盛", 4, 3, 1, 414),
            new Row(294, "曹植", 3, 1, 1, 401,402),
            new Row(295, "张春华", 3, 1, 2, 418,419),
            new Row(296, "于禁", 4, 1, 1, 238),
            new Row(297, "陈宫", 3, 4, 1, 405,406),
            new Row(298, "高顺", 4, 4, 1, 403,404),
            new Row(299, "关兴张苞", 4, 2, 1, 473),
            new Row(300, "廖化", 4, 2, 1, 426,427),
            new Row(301, "马岱", 4, 2, 1, 70,474),
            new Row(302, "步练师", 3, 3, 2, 429,430),
            new Row(303, "程普", 4, 3, 1, 431,432),
            new Row(304, "韩当", 4, 3, 1, 433,434),
            new Row(305, "荀攸", 3, 1, 1, 423,424),
            new Row(306, "王异", 3, 1, 2, 471,472),
            new Row(307, "曹彰", 4, 1, 1, 420),
            new Row(308, "钟会", 4, 1, 1, 438,439),
            new Row(309, "刘表", 3, 4, 1, 436,437),
            new Row(1405, "界SP黄月英", 3, 4, 2, 1486,1487),
            new Row(1406, "界曹植", 3, 1, 1, 401,1488),
            new Row(1407, "界陈群", 3, 1, 1, 1489,481),
            new Row(1408, "界关兴张苞", 4, 2, 1, 473,1490),
            new Row(1409, "界文聘", 5, 1, 1, 1491),
            new Row(1410, "界张梁", 4, 4, 1, 2709,2710),
            new Row(1411, "界朱治", 4, 3, 1, 2711),
            new Row(1412, "界张松", 3, 2, 1, 484,2712),
            new Row(1413, "界诸葛诞", 4, 1, 1, 2713,2714),
            new Row(1414, "界曹冲", 3, 1, 1, 2716,442),
            new Row(1415, "界曹叡", 3, 1, 1, 730,2720,732),
            new Row(1416, "界钟繇", 3, 1, 1, 2718,735),
            new Row(1417, "界满宠", 3, 1, 1, 2719,445),
            new Row(1418, "界曹节", 4, 4, 2, 1492,1493));

    private B2Pack4Heroes() {
    }

    public static List<Hero> pack4All() {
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

    /** 当前 B2 联调池：182 池 + P04 36 将 = 218 池。 */
    public static List<Hero> mixedPool218() {
        List<Hero> out = new ArrayList<>(B2Pack3Heroes.mixedPool182());
        out.addAll(pack4All());
        return Collections.unmodifiableList(out);
    }
}
