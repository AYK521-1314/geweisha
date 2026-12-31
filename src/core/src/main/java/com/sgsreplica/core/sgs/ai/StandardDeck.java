package com.sgsreplica.core.sgs.ai;

import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Suit;

import java.util.ArrayList;
import java.util.List;

/**
 * 自对局内置牌堆模板：杀闪桃酒、指定锦囊、武器、防具、±1马与少量延时锦囊。
 *
 * <p>花色严格用固定花色数组按序分配（显式 Suit），绝不读取 datapack 的 Color 字段；
 * 牌名与 SpellId/TypeID 对照 app.config.cards.json 与 app.enum.SkillId.lua。
 */
public final class StandardDeck {
    private static final Suit[] SUITS = {Suit.HEART, Suit.DIAMOND, Suit.SPADE, Suit.CLUB};

    private StandardDeck() {
    }

    /** 生成一副全新未洗牌的牌（uid 固定从 10001 递增，供 GameEngine 用种子洗牌）。 */
    public static List<Card> build() {
        List<Card> out = new ArrayList<>();
        // 基本牌：普通杀/雷杀/火杀（SpellId 均为 1）、闪、桃、酒（82）
        addN(out, 30, 1, 0, "杀", 0);
        addN(out, 6, 1, 0, "雷杀", 0);
        addN(out, 6, 1, 0, "火杀", 0);
        addN(out, 26, 2, 0, "闪", 0);
        addN(out, 12, 3, 0, "桃", 0);
        addN(out, 6, Card.SPELL_JIU, 0, "酒", 0);

        // 装备：T2 全部 11 武器 + 4 防具 + 4 匹 -1 马 + 4 匹 +1 马（含 EX/军争；不含木牛流马与火攻）
        addN(out, 2, 23, 3, "诸葛连弩", 23);
        addN(out, 1, 24, 3, "雌雄双股剑", 24);
        addN(out, 2, 25, 3, "青釭剑", 25);
        addN(out, 1, 26, 3, "青龙偃月刀", 26);
        addN(out, 2, 27, 3, "丈八蛇矛", 27);
        addN(out, 2, 28, 3, "贯石斧", 28);
        addN(out, 1, 29, 3, "方天画戟", 29);
        addN(out, 1, 30, 3, "麒麟弓", 30);
        addN(out, 1, 201, 3, "寒冰剑", 201);
        addN(out, 2, 86, 3, "古锭刀", 86);
        addN(out, 1, 87, 3, "朱雀羽扇", 87);
        addN(out, 3, 16, 4, "八卦阵", 16);
        addN(out, 2, 200, 4, "仁王盾", 200);
        addN(out, 2, 88, 4, "藤甲", 88);
        addN(out, 2, 89, 4, "白银狮子", 89);
        addN(out, 2, 17, 5, "赤兔", 17);
        addN(out, 1, 19, 5, "大宛", 19);
        addN(out, 2, 18, 5, "紫骍", 18);
        addN(out, 2, 21, 6, "的卢", 21);
        addN(out, 1, 20, 6, "绝影", 20);
        addN(out, 1, 22, 6, "爪黄飞电", 22);
        addN(out, 1, 90, 6, "骅骝", 90);

        // 锦囊（SkillId 与 SpellId 同值，见 app.enum.SkillId.lua:5-16,85-86）
        addN(out, 8, Card.SPELL_JUEDOU, 1, "决斗", 0);
        addN(out, 10, Card.SPELL_GUOHE, 1, "过河拆桥", 0);
        addN(out, 8, Card.SPELL_SHUNSHOU, 1, "顺手牵羊", 0);
        addN(out, 8, Card.SPELL_WUZHONG, 1, "无中生有", 0);
        addN(out, 4, Card.SPELL_NANMAN, 1, "南蛮入侵", 0);
        addN(out, 4, Card.SPELL_WANJIAN, 1, "万箭齐发", 0);
        addN(out, 3, Card.SPELL_TAOYUAN, 1, "桃园结义", 0);
        addN(out, 3, Card.SPELL_WUGU, 1, "五谷丰登", 0);
        addN(out, 3, Card.SPELL_JIEDAO, 1, "借刀杀人", 0);
        addN(out, 12, Card.SPELL_WUXIE, 1, "无懈可击", 0);
        addN(out, 4, Card.SPELL_LEBU, 1, "乐不思蜀", 0);
        addN(out, 4, Card.SPELL_BINGLIANG, 1, "兵粮寸断", 0);
        addN(out, 6, Card.SPELL_TIESUO, 1, "铁索连环", 0);
        addN(out, 2, Card.SPELL_LIGHTNING, 1, "闪电", 0);
        return out;
    }

    /**
     * B1-1 官方军争配比牌堆（拍板②）：按 datapack cards.json 精确构建 160 张 = CETNormal 104 + CETExCard 4 + CETJunZheng 52。
     * 每行元数据字段为 cardId,spellId,typeId,花色码(1♥2♦3♠4♣ CardFlower.lua:3-6),点数(1..13),规范牌名，逐行顺序与分组行一致。
     * 牌名规范化（如 cards.json “借刀/爪黄+1/紫騂-1”）只改显示标准名，SpellId/typeId/花色/点数/CardId 严格照抄 datapack。
     * 旧 StandardDeck.build()（200 张混合堆）保持不变供既有测试与默认 headless 基线使用。
     */
    public static List<Card> buildWithJunZheng() {
        String raw = String.join(";",
            java.util.Arrays.asList(
                "1,8,1,2,1,决斗;2,2,0,2,2,闪;3,4,1,2,3,顺手牵羊;4,4,1,2,4,顺手牵羊;5,28,3,2,5,贯石斧",
                "6,1,0,2,6,杀;7,1,0,2,7,杀;8,1,0,2,8,杀;9,1,0,2,9,杀;10,1,0,2,10,杀",
                "11,2,0,2,11,闪;12,29,3,2,12,方天画戟;13,18,5,2,13,紫骍;14,23,3,2,1,诸葛连弩;15,2,0,2,2,闪",
                "16,2,0,2,3,闪;17,2,0,2,4,闪;18,2,0,2,5,闪;19,2,0,2,6,闪;20,2,0,2,7,闪",
                "21,2,0,2,8,闪;22,2,0,2,9,闪;23,2,0,2,10,闪;24,2,0,2,11,闪;25,3,0,2,12,桃",
                "26,1,0,2,13,杀;27,10,1,1,1,万箭齐发;28,2,0,1,2,闪;29,6,1,1,3,五谷丰登;30,6,1,1,4,五谷丰登",
                "31,17,5,1,5,赤兔;32,15,1,1,6,乐不思蜀;33,7,1,1,7,无中生有;34,7,1,1,8,无中生有;35,7,1,1,9,无中生有",
                "36,1,0,1,10,杀;37,7,1,1,11,无中生有;38,5,1,1,12,过河拆桥;39,2,0,1,13,闪;40,12,1,1,1,桃园结义",
                "41,2,0,1,2,闪;42,3,0,1,3,桃;43,3,0,1,4,桃;44,30,3,1,5,麒麟弓;45,3,0,1,6,桃",
                "46,3,0,1,7,桃;47,3,0,1,8,桃;48,3,0,1,9,桃;49,1,0,1,10,杀;50,1,0,1,11,杀",
                "51,3,0,1,12,桃;52,22,6,1,13,爪黄飞电;53,8,1,4,1,决斗;54,1,0,4,2,杀;55,1,0,4,3,杀",
                "56,1,0,4,4,杀;57,1,0,4,5,杀;58,1,0,4,6,杀;59,1,0,4,7,杀;60,1,0,4,8,杀",
                "61,1,0,4,9,杀;62,1,0,4,10,杀;63,1,0,4,11,杀;64,13,1,4,12,无懈可击;65,13,1,4,13,无懈可击",
                "66,23,3,4,1,诸葛连弩;67,16,4,4,2,八卦阵;68,5,1,4,3,过河拆桥;69,5,1,4,4,过河拆桥;70,21,6,4,5,的卢",
                "71,15,1,4,6,乐不思蜀;72,9,1,4,7,南蛮入侵;73,1,0,4,8,杀;74,1,0,4,9,杀;75,1,0,4,10,杀",
                "76,1,0,4,11,杀;77,14,1,4,12,借刀杀人;78,14,1,4,13,借刀杀人;79,8,1,3,1,决斗;80,24,3,3,2,雌雄双股剑",
                "81,4,1,3,3,顺手牵羊;82,4,1,3,4,顺手牵羊;83,20,6,3,5,绝影;84,25,3,3,6,青釭剑;85,1,0,3,7,杀",
                "86,1,0,3,8,杀;87,1,0,3,9,杀;88,1,0,3,10,杀;89,4,1,3,11,顺手牵羊;90,5,1,3,12,过河拆桥",
                "91,9,1,3,13,南蛮入侵;92,11,1,3,1,闪电;93,16,4,3,2,八卦阵;94,5,1,3,3,过河拆桥;95,5,1,3,4,过河拆桥",
                "96,26,3,3,5,青龙偃月刀;97,15,1,3,6,乐不思蜀;98,9,1,3,7,南蛮入侵;99,1,0,3,8,杀;100,1,0,3,9,杀",
                "101,1,0,3,10,杀;102,13,1,3,11,无懈可击;103,27,3,3,12,丈八蛇矛;104,19,5,3,13,大宛;105,11,1,1,12,闪电",
                "106,13,1,2,12,无懈可击;107,200,4,4,2,仁王盾;108,201,3,3,2,寒冰剑;109,13,1,1,1,无懈可击;110,83,1,1,2,火攻",
                "111,83,1,1,3,火攻;112,1,0,1,4,火杀;113,3,0,1,5,桃;114,3,0,1,6,桃;115,1,0,1,7,火杀",
                "116,2,0,1,8,闪;117,2,0,1,9,闪;118,1,0,1,10,火杀;119,2,0,1,11,闪;120,2,0,1,12,闪",
                "121,13,1,1,13,无懈可击;122,87,3,2,1,朱雀羽扇;123,3,0,2,2,桃;124,3,0,2,3,桃;125,1,0,2,4,火杀",
                "126,1,0,2,5,火杀;127,2,0,2,6,闪;128,2,0,2,7,闪;129,2,0,2,8,闪;130,82,0,2,9,酒",
                "131,2,0,2,10,闪;132,2,0,2,11,闪;133,83,1,2,12,火攻;134,90,6,2,13,骅骝;135,86,3,3,1,古锭刀",
                "136,88,4,3,2,藤甲;137,82,0,3,3,酒;138,1,0,3,4,雷杀;139,1,0,3,5,雷杀;140,1,0,3,6,雷杀",
                "141,1,0,3,7,雷杀;142,1,0,3,8,雷杀;143,82,0,3,9,酒;144,84,1,3,10,兵粮寸断;145,85,1,3,11,铁索连环",
                "146,85,1,3,12,铁索连环;147,13,1,3,13,无懈可击;148,89,4,4,1,白银狮子;149,88,4,4,2,藤甲;150,82,0,4,3,酒",
                "151,84,1,4,4,兵粮寸断;152,1,0,4,5,雷杀;153,1,0,4,6,雷杀;154,1,0,4,7,雷杀;155,1,0,4,8,雷杀",
                "156,82,0,4,9,酒;157,85,1,4,10,铁索连环;158,85,1,4,11,铁索连环;159,85,1,4,12,铁索连环;160,85,1,4,13,铁索连环"
            ));
        String[] rows = raw.split(";");
        List<Card> out = new ArrayList<>(rows.length);
        int uid = 20001;
        for (String row : rows) {
            String[] parts = row.split(",");
            int cardId = Integer.parseInt(parts[0]);
            int spellId = Integer.parseInt(parts[1]);
            int typeId = Integer.parseInt(parts[2]);
            Suit suit = Suit.fromCode(Integer.parseInt(parts[3]));
            int number = Integer.parseInt(parts[4]);
            out.add(new Card(uid++, cardId, spellId, parts[5], suit, number, typeId, 0, false, null));
        }
        return out;
    }

    private static void addN(List<Card> out, int n, int spellId, int typeId, String name, int cardIdSeed) {
        for (int i = 0; i < n; i++) {
            int idx = out.size();
            int uid = 10001 + idx;
            Suit suit = SUITS[idx % SUITS.length];
            int number = (idx % 13) + 1;
            int cardId = cardIdSeed > 0 ? cardIdSeed : uid;
            out.add(new Card(uid, cardId, spellId, name, suit, number, typeId, 0, false, null));
        }
    }
}
