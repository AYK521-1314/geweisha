package com.sgsreplica.core.sgs.ai;

import com.sgsreplica.core.sgs.model.Hero;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** B2 第 2 包界包 40 将构建与 142 池（字段来自 datapack character/dianjiang 与最新公告，保 mixedPool102 原方法不变）。 */
public final class B2Pack2Heroes {
    private record Row(int id, String name, int hp, int country, int gender, int... skills) { }

    private static final List<Row> ROWS = List.of(
            new Row(60, "界刘备", 4, 2, 1, 699,32),
            new Row(61, "界关羽", 4, 2, 1, 685,701),
            new Row(62, "界张飞", 4, 2, 1, 697,702),
            new Row(63, "界诸葛亮", 3, 2, 1, 686,36),
            new Row(64, "界赵云", 4, 2, 1, 37,703),
            new Row(65, "界马超", 4, 2, 1, 70,704),
            new Row(66, "界黄月英", 3, 2, 2, 687,688),
            new Row(67, "界孙权", 4, 3, 1, 689,690),
            new Row(68, "界甘宁", 4, 3, 1, 57,708),
            new Row(69, "界吕蒙", 4, 3, 1, 63,709),
            new Row(70, "界黄盖", 4, 3, 1, 710,711),
            new Row(71, "界周瑜", 3, 3, 1, 712,713),
            new Row(72, "界大乔", 3, 3, 2, 714,61),
            new Row(73, "界陆逊", 3, 3, 1, 715,716),
            new Row(74, "界孙尚香", 3, 3, 2, 691,41),
            new Row(75, "界曹操", 4, 1, 1, 717,43),
            new Row(76, "界司马懿", 3, 1, 1, 718,719),
            new Row(77, "界夏侯惇", 4, 1, 1, 720,753),
            new Row(78, "界张辽", 4, 1, 1, 722),
            new Row(79, "界许褚", 4, 1, 1, 723),
            new Row(80, "界郭嘉", 3, 1, 1, 51,724),
            new Row(81, "界甄姬", 3, 1, 2, 692,46),
            new Row(82, "界华佗", 3, 4, 1, 64,693),
            new Row(83, "界吕布", 5, 4, 1, 66,728),
            new Row(84, "界貂蝉", 3, 4, 2, 68,695),
            new Row(85, "界华雄", 6, 4, 1, 696,2750),
            new Row(901, "界廖化", 4, 2, 1, 1401,1402),
            new Row(902, "界郭淮", 4, 1, 1, 1403),
            new Row(903, "界吴懿", 4, 2, 1, 1404),
            new Row(904, "界全琮", 4, 3, 1, 1405),
            new Row(905, "界于禁", 4, 1, 1, 1406),
            new Row(906, "界朱然", 4, 3, 1, 1407),
            new Row(907, "界高顺", 4, 4, 1, 1408,1461),
            new Row(908, "界曹彰", 4, 1, 1, 1409),
            new Row(909, "界张嶷", 5, 2, 1, 1410,1439),
            new Row(910, "界程普", 4, 3, 1, 839,1411),
            new Row(911, "界马谡", 3, 2, 1, 1412,1413),
            new Row(912, "界孙鲁班", 3, 3, 2, 1414,1415),
            new Row(913, "界徐盛", 4, 3, 1, 1416),
            new Row(914, "界简雍", 3, 2, 1, 1417,448));

    private B2Pack2Heroes() {
    }

    public static List<Hero> pack2All() {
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

    /** 当前 B2 联调池：第 1 包后的 102 池 + 第 2 包 40 界将 = 142 池。 */
    public static List<Hero> mixedPool142() {
        List<Hero> out = new ArrayList<>(B2Pack1Heroes.mixedPool102());
        out.addAll(pack2All());
        return Collections.unmodifiableList(out);
    }
}
