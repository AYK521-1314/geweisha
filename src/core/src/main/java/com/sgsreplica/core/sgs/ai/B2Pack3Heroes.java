package com.sgsreplica.core.sgs.ai;

import com.sgsreplica.core.sgs.model.Hero;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** B2 第 3 包（界包续 40 将）构建与 182 池；字段来自 datapack character/dianjiang，保旧池方法不变。 */
public final class B2Pack3Heroes {
    private record Row(int id, String name, int hp, int country, int gender, int... skills) { }

    private static final List<Row> ROWS = List.of(
            new Row(915, "界潘璋马忠", 4, 3, 1, 1419,1420),
            new Row(916, "界韩浩史涣", 4, 1, 1, 1421,1422),
            new Row(917, "界曹休", 4, 1, 1, 760,1423),
            new Row(918, "界孙休", 3, 3, 1, 1424,1425,744),
            new Row(919, "界刘表", 3, 4, 1, 1426,1427),
            new Row(920, "界凌统", 4, 3, 1, 1428,2154),
            new Row(921, "界伏皇后", 3, 4, 2, 1429,1430),
            new Row(922, "界法正", 3, 2, 1, 1431,1432),
            new Row(923, "界曹真", 4, 1, 1, 1433),
            new Row(924, "界公孙渊", 4, 4, 1, 1434),
            new Row(925, "界张春华", 3, 1, 2, 1435,419),
            new Row(926, "界韩当", 4, 3, 1, 1436,1437),
            new Row(927, "界周仓", 4, 2, 1, 1438),
            new Row(928, "界郭图逢纪", 3, 4, 1, 1440,749),
            new Row(929, "界关平", 4, 2, 1, 1441,1442),
            new Row(930, "界蔡夫人", 3, 4, 2, 1443,1444),
            new Row(931, "界顾雍", 3, 3, 1, 1445,1446),
            new Row(932, "界钟会", 4, 1, 1, 1447,1448),
            new Row(933, "界王异", 4, 1, 2, 471,472),
            new Row(934, "界虞翻", 3, 3, 1, 1450,1451),
            new Row(935, "界夏侯氏", 3, 2, 2, 1452,1453),
            new Row(936, "界郭皇后", 3, 1, 2, 1455,1454),
            new Row(937, "界马岱", 4, 2, 1, 70,1456),
            new Row(938, "界吴国太", 3, 3, 2, 1457,1458),
            new Row(939, "界公孙瓒", 4, 4, 1, 1459,1460),
            new Row(940, "界徐庶", 4, 2, 1, 1462,1463),
            new Row(941, "界步练师", 3, 3, 2, 1465,1466),
            new Row(942, "界沮授", 3, 4, 1, 1467,1468),
            new Row(943, "界杜畿", 3, 1, 1, 1469,1470),
            new Row(944, "界刘谌", 4, 2, 1, 1472,1473),
            new Row(945, "界马忠", 4, 2, 1, 1471),
            new Row(946, "界刘封", 4, 2, 1, 1474),
            new Row(947, "界SP太史慈", 4, 4, 1, 1475),
            new Row(948, "界朱桓", 4, 3, 1, 1476,1477),
            new Row(949, "界孙登", 4, 3, 1, 1478),
            new Row(1400, "界李儒", 3, 4, 1, 1479,1480,751),
            new Row(1401, "界司马朗", 3, 1, 1, 1481,1482),
            new Row(1402, "界陈宫", 3, 4, 1, 1483,406),
            new Row(1403, "界蔡邕", 3, 4, 1, 795,1484),
            new Row(1404, "界荀攸", 3, 1, 1, 423,1485));

    private B2Pack3Heroes() {
    }

    public static List<Hero> pack3All() {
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

    /** 当前 B2 联调池：142 池 + P03 40 界将 = 182 池。 */
    public static List<Hero> mixedPool182() {
        List<Hero> out = new ArrayList<>(B2Pack2Heroes.mixedPool142());
        out.addAll(pack3All());
        return Collections.unmodifiableList(out);
    }
}
