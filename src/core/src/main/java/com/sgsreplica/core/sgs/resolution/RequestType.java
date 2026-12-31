package com.sgsreplica.core.sgs.resolution;

/** 响应请求类型：由 PlayerController 统一应答，UI 控制器后续只需实现同一接口。 */
public enum RequestType {
    /** 出牌阶段主动选择打出的牌或结束出牌（pass 即结束出牌）。 */
    PLAY,
    /** 出闪（响应杀、万箭齐发等）。 */
    SHAN,
    /** 出杀（响应南蛮入侵、决斗、借刀杀人等）。 */
    SHA,
    /** 濒死求桃（被救者本人也可选酒自救）。 */
    PEACH,
    /** 无懈可击（对锦囊或无懈链顶端无懈）。 */
    NULLIFICATION,
    /** 从候选牌中选 N 张（五谷、顺手、过河、弃牌）。 */
    CHOOSE_CARDS,
    /** 是否发动某能力（预留武将技能/将灵钩子）。 */
    CONFIRM
}
