package com.sgsreplica.core.sgs.ai;

import com.sgsreplica.core.sgs.model.Hero;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** B2 第 8 包（天相/七杀/线上/逐鹿天下/风等 31 将）构建与 348 池；字段取自 datapack character/dianjiang。 */
public final class B2Pack8Heroes {
    private record Row(int id, String name, int hp, int country, int gender, int... skills) { }

    private static final List<Row> ROWS = List.of(
            new Row(432, "李严", 3, 2, 1, 2703,765),
            new Row(433, "糜竺", 3, 2, 1, 291,292),
            new Row(434, "马忠", 4, 2, 1, 360),
            new Row(435, "周鲂", 3, 3, 1, 812,488),
            new Row(436, "贺齐", 4, 3, 1, 356,357),
            new Row(437, "文聘", 4, 1, 1, 248),
            new Row(438, "吕岱", 4, 3, 1, 813),
            new Row(439, "刘繇", 4, 4, 1, 814),
            new Row(440, "马云騄", 4, 2, 2, 2707,70),
            new Row(441, "关银屏", 3, 2, 2, 215,216,217),
            new Row(442, "祖茂", 4, 3, 1, 228,229),
            new Row(443, "徐氏", 3, 3, 2, 780,781),
            new Row(444, "吕虔", 4, 1, 1, 815,816),

            new Row(445, "张梁", 4, 4, 1, 817,818),
            new Row(446, "蹋顿", 4, 4, 1, 275),
            new Row(447, "公孙瓒", 4, 4, 1, 204,729),
            new Row(500, "关索", 4, 2, 1, 278,279),
            new Row(501, "赵襄", 4, 2, 2, 298,299),
            new Row(515, "鲍三娘", 3, 2, 2, 383,384),
            new Row(516, "徐荣", 4, 4, 1, 826,827),
            new Row(518, "曹婴", 4, 1, 2, 392,393),
            new Row(520, "曹纯", 4, 1, 1, 394),
            new Row(704, "张琪瑛", 3, 4, 2, 3503,3504,3505),
            new Row(705, "张琪瑛一号", 3, 4, 2, 3500,3501,3502),
            new Row(706, "张琪瑛二号", 3, 4, 2, 3503,3504,3505),
            new Row(1253, "鲍三娘", 4, 2, 2, 3975,3976),
            new Row(1742, "体验二号", 4, 4, 1, 3834,3835),
            new Row(2239, "体验三号", 5, 4, 2, 3966,3967,3968),
            new Row(2561, "体验一号", 5, 4, 1, 2883,2884,2885),
            new Row(50201, "体验二号", 5, 4, 1, 3979,3980,3981),
            new Row(50601, "体验四号", 8, 4, 1, 4101,4102,4103)
    );

    private B2Pack8Heroes() {
    }

    public static List<Hero> pack8All() {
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

    public static List<Hero> mixedPool348() {
        List<Hero> out = new ArrayList<>(B2Pack7Heroes.mixedPool317());
        out.addAll(pack8All());
        return Collections.unmodifiableList(out);
    }
}
