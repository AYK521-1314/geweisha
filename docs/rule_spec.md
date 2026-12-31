# 客户端本地预检规则规格（P3-3）

> 来源：已反编译的客户端 Lua（`work/p1/lua/`，行号以反编译 `.lua` 文本为准）。仅抽取**纯本地规则条件与数值公式**，不含 UI 渲染与网络协议发包。规则权威判定见 `docs/p2_verdict.md`：最终结算在服务端，本规格用于自建规则引擎（M3）的本地预检与判定逻辑参考。

**覆盖情况**：共 **8 条**（验收 ≥6 通过），包含手册指定 3 项（展开为 R01 距离、R02 攻防天气修正、R03 闪电判定、R04 闪电免疫）及**自行扫出的 4 条纯规则**（R05–R08，满足“再扫 3–5 条”要求）。每条均给出 `文件:行号` 出处、可一句话执行的规则、原文片段与经单测验证的纯函数 Python 参考实现；每条详情另存 `docs/rule_spec/Rxx_*.md`。

## 索引与一句话可执行规则

| 编号 | 规则名 | 出处（文件:行号） | 一句话可执行规则 | 详情文件 |
|---|---|---|---|---|
| R01 | 存活座次槽位距离与取环最短修正（getDistance / getFixSeatGap） | `app.manager.game.GameManager.lua:715-720（getDistance）（另见同条多出处）` | 从 seat1 的行动索引 `actionIdex1` 起在长度为 `seatCnt = table.nums(self.seats)` 的座位槽环上顺序扫描至多 `seatCnt` 个槽位，对满足“座位存在且未死亡、非空、未隐藏”的槽位令 `dis += 1`（若该座位 `seatId == seat2.seatId` 则累加后立即 break，目标因死亡/隐藏等被跳过时不会提前 break 而是扫满一圈），随后计算 `dis = min(dis, getAliveCount() - dis)` 并返回全局距离修正钩子 `app.divineBrawlManager:getGlobalEffectBaseDistance(seat1, seat2, dis)` 的结果。 | `rule_spec/R01_getDistance环形距离.md` |
| R02 | 座位攻防距离与浓雾天气修正（PlayerSeat:getSeatDistance） | `app.module.game.seat.PlayerSeat.lua:2738-2754（getSeatDistance）（另见同条多出处）` | 若技能距离忽略查询 `checkSeatDistanceIgnoreOther(seat)` 返回 `state=true` 则直接返回 `(distance, realDis)`，否则按 `dis = gameManager:getDistance(self, seat) - self:getAttackDistance(...) + seat:getDefensiveDistance(...)` 计算基础攻防距离，若当前天气为 `Weather.GWTHeavyFog` 且 `PlayerSeatFigure.isEnemyInActivity(self.figure, seat.figure)` 为真再令 `dis += 1`，记录 `realDis = dis` 后返回 `(max(dis, 0), realDis)`。 | `rule_spec/R02_getSeatDistance攻防天气修正.md` |
| R03 | 闪电判定成功条件（黑桃 2–9 与花色改写链） | `app.skill.normal.jinnang.ShanDian.lua:13-15（isJudgeSuccess）（另见同条多出处）` | 先取牌的有效花色码 `c = card:getColor()`（牌未背面朝上、非视觉虚拟牌且 `self.color>0` 时取该值；若牌挂在座位上则经 `seat:getFlower(getOriColor(), card)` 换算；背面牌或无有效花色的视觉牌返回 0），当 `c` 等于 `CardFlower.Spade (3)` 且 `card:getNumber()` 在闭区间 `[2, 9]` 内时判定成功返回 true，否则返回 false。 | `rule_spec/R03_闪电黑桃2至9判定.md` |
| R04 | 闪电可使用与判定区/帷幕/彩石/酒战免疫条件（ShanDian:canUse） | `app.skill.normal.jinnang.ShanDian.lua:16-42（canUse，核心复合条件在第 24 行）` | 仅当父类 `ShanDian.super.canUse(self)` 通过、判定区尚无 `SkillId.SHANDIAN`、且下列条件均不满足时返回 true：①牌为非武将牌且黑色（`self.skillCard and not isGeneralCard() and isBlack()`）且座位拥有 `WEI_MU` 或 `MIAO_WEI_MU` 或（`TIAN_MU` 且非 `isGDT1()`）或装备技 `YE_XING_YI`；②座位有 `QIAN_JIE`；③`SeatState.DATA_CAISHI` 状态已开启；④`SeatState.DATA_JUZHAN` 状态已开启且 `seat.seatId` 在其 `getTargets()` 列表中。 | `rule_spec/R04_闪电canUse免疫条件.md` |
| R05 | 【自扫 1】非隐藏位置环最短下标距离（getSeatPositionDistance） | `app.manager.game.GameManager.lua:747-773（getSeatPositionDistance）（另见同条多出处）` | 先构造按 `getOrderSeats()` 顺序排列且过滤 `seat:isHide()` 的非隐藏位置环 `ring`，若 `seat1`/`seat2` 为空、二者 `seatId` 相等或 `n = #ring <= 1` 则返回 `0`；若在环中找不到任一 `seatId` 的下标则返回 `n`；否则计算 1-based 下标差 `d = |i1 - i2|` 并返回 `min(d, n - d)`。 | `rule_spec/R05_位置环最短距离.md` |
| R06 | 【自扫 2】兵粮寸断判定与藕香免疫/BOSS 三技反转（isJudgeSuccess） | `app.skill.normal.jinnang.BingLiangCunDuan.lua:20-39（isJudgeSuccess）（另见同条多出处）` | 先按有效花色码计算 `result = (c ∈ {CardFlower.Heart=1, CardFlower.Diamond=2, CardFlower.Spade=3})`；若按 `param.seat` 找到目标座位，且该座位拥有 `SkillId.OU_XIANG_XIAO_LIANG` 则直接返回 false；否则若该座位拥有 `BOSS_YIN_SHOU`、`BOSS_YANG_SHOU`、`BOSS_XIONG_SHOU` 任一 BOSS 技能则返回 `not result`；目标座位不存在或无上述技能时返回 `result`。 | `rule_spec/R06_兵粮寸断判定与反转.md` |
| R07 | 【自扫 3】铁索连环目标上限与座位状态/伏焰封锁（getMaxTargetCnt） | `app.skill.normal.jinnang.TieSuoLianHuan.lua:24-36（getMaxTargetCnt）（另见同条多出处）` | 当 `self:getSeat()` 存在时，若座位对当前技能牌做 `checkCardEnableBySeatState(SkillCardUseType.USE, SeatCardType.NORMAL_JINGNANG, card)` 不通过则最大目标数返回 `0`，否则若座位触发 `SkillId.FU_YAN`（伏焰）则返回 `1`；座位不存在或两项检查均未拦截时返回默认 `self.maxTargetCnt`（构造器默认值为 2）。 | `rule_spec/R07_铁索连环目标上限.md` |
| R08 | 【自扫 4】攻击范围严格小于判定与 SHI_BIAN 扩展检查（isInAttackRange） | `app.module.game.seat.PlayerSeat.lua:2716-2725（isInAttackRange）（另见同条多出处）` | 默认当 `self:getSeatDistance(seat, ignoreTarget, ignoreSelectedEquipCard) < self:getAttackRange(seat, ignoreTarget, ignoreSelectedEquipCard)`（严格 `<`）时目标在攻击范围内；若 `self` 拥有 `SkillId.SHI_BIAN` 技能，还需额外遍历 `gameManager:getCanUseSeats()`，只要存在一个非自己、`v.seatId ~= seat.seatId` 且 `v:containsState(SeatState.BASE_ID + SkillId.SHI_BIAN)` 的座位 `v` 满足 `v:getSeatDistance(...) < v:getAttackRange(...)` 也返回 true；另近战距离判据 `isInAttackDistance` 为 `getSeatDistance(...) <= 0`。 | `rule_spec/R08_攻击范围判定.md` |

---

## R01 存活座次槽位距离与取环最短修正（getDistance / getFixSeatGap）

**一句话可执行规则**：从 seat1 的行动索引 `actionIdex1` 起在长度为 `seatCnt = table.nums(self.seats)` 的座位槽环上顺序扫描至多 `seatCnt` 个槽位，对满足“座位存在且未死亡、非空、未隐藏”的槽位令 `dis += 1`（若该座位 `seatId == seat2.seatId` 则累加后立即 break，目标因死亡/隐藏等被跳过时不会提前 break 而是扫满一圈），随后计算 `dis = min(dis, getAliveCount() - dis)` 并返回全局距离修正钩子 `app.divineBrawlManager:getGlobalEffectBaseDistance(seat1, seat2, dis)` 的结果。

**出处（文件:行号）**：`work/p1/lua/app.manager.game.GameManager.lua:715-720（getDistance）`；`work/p1/lua/app.manager.game.GameManager.lua:721-737（getFixSeatGap）`

**纯函数参考实现**：

```python
def distance_from_slots(slots_from_action_index, seat2_id, alive_count, global_effect=lambda d: d):
    dis = 0
    for st in slots_from_action_index:          # 长度 <= table.nums(self.seats)，按行动索引循环序排列
        if st is not None and not st['dead'] and not st['empty'] and not st['hide']:
            dis += 1
            if st['seatId'] == seat2_id:
                break
    dis = min(dis, alive_count - dis)
    return global_effect(dis)                   # 对应 getGlobalEffectBaseDistance(seat1, seat2, dis)
```

**关键边界**：`seatCnt` 用 `table.nums(self.seats)`（总座位表项数），而取环补边用 `self:getAliveCount()`（存活数），两者口径不同；；槽位 `idx = (i + 1) % seatCnt` 后再经 `getSeatIdByActionIndex` 映射，说明扫描顺序以行动索引为准而非原始 `seatId` 大小；；`min(dis, aliveCount - dis)` 在 `dis > aliveCount` 时可能为负，`getDistance` 本身不夹紧到 0（夹紧在 `getSeatDistance` 末尾）；；目标座位若因 `isDead/isEmpty/isHide` 被过滤，`if seat.seatId == seat2.seatId` 不会执行，循环会扫描完整 `seatCnt` 槽。

详细原文与测试说明见 [`rule_spec/R01_getDistance环形距离.md`](rule_spec/R01_getDistance环形距离.md)。

## R02 座位攻防距离与浓雾天气修正（PlayerSeat:getSeatDistance）

**一句话可执行规则**：若技能距离忽略查询 `checkSeatDistanceIgnoreOther(seat)` 返回 `state=true` 则直接返回 `(distance, realDis)`，否则按 `dis = gameManager:getDistance(self, seat) - self:getAttackDistance(...) + seat:getDefensiveDistance(...)` 计算基础攻防距离，若当前天气为 `Weather.GWTHeavyFog` 且 `PlayerSeatFigure.isEnemyInActivity(self.figure, seat.figure)` 为真再令 `dis += 1`，记录 `realDis = dis` 后返回 `(max(dis, 0), realDis)`。

**出处（文件:行号）**：`work/p1/lua/app.module.game.seat.PlayerSeat.lua:2738-2754（getSeatDistance）`；`work/p1/lua/app.module.game.seat.PlayerSeat.lua:2729-2737（checkSeatDistanceIgnoreOther 前置覆盖）`

**纯函数参考实现**：

```python
def seat_distance(base_dis, attack_dis, defense_dis, heavy_fog, enemy_in_activity,
                  ignore_state=False, ignore_distance=0, ignore_real=0):
    if ignore_state:
        return ignore_distance, ignore_real
    dis = base_dis - attack_dis + defense_dis + (1 if (heavy_fog and enemy_in_activity) else 0)
    real_dis = dis
    return max(dis, 0), real_dis
```

**关键边界**：返回值是双值 `(dis, realDis)`：`dis` 夹紧为非负，`realDis` 保留未夹紧原值（`getRealSeatDistance` 在 `PlayerSeat.lua:2755-2758` 取第二返回值）；；`getAttackDistance` 对应 `countRange(..., type=2)`（`PlayerSeat.lua:2762-2764, 2790-2792`），`getDefensiveDistance` 对应 `type=3`（2765-2767, 2792-2793）；；天气加成的两个条件 `isWeather(Weather.GWTHeavyFog)` 与 `isEnemyInActivity` 是 `and` 关系，缺一不可。

详细原文与测试说明见 [`rule_spec/R02_getSeatDistance攻防天气修正.md`](rule_spec/R02_getSeatDistance攻防天气修正.md)。

## R03 闪电判定成功条件（黑桃 2–9 与花色改写链）

**一句话可执行规则**：先取牌的有效花色码 `c = card:getColor()`（牌未背面朝上、非视觉虚拟牌且 `self.color>0` 时取该值；若牌挂在座位上则经 `seat:getFlower(getOriColor(), card)` 换算；背面牌或无有效花色的视觉牌返回 0），当 `c` 等于 `CardFlower.Spade (3)` 且 `card:getNumber()` 在闭区间 `[2, 9]` 内时判定成功返回 true，否则返回 false。

**出处（文件:行号）**：`work/p1/lua/app.skill.normal.jinnang.ShanDian.lua:13-15（isJudgeSuccess）`；`work/p1/lua/app.skill.normal.jinnang.ShanDian.lua:8-10（judgeSuccessColor={CardFlower.Spade}）`；`work/p1/lua/app.skill.Skill.lua:620-626（Skill:isJudgeColor 成员判定）`；`work/p1/lua/app.module.game.card.Card.lua:170-184（Card:getColor 实际返回花色码）`；`work/p1/lua/app.enum.CardFlower.lua:4-9（CardFlower.Spade = 3）`

**纯函数参考实现**：

```python
def shandian_judge_success(effective_flower_code, number):
    # CardFlower.Heart=1, Diamond=2, Spade=3, Club=4（app.enum.CardFlower.lua:4-8）
    # effective_flower_code 等价于 card:getColor() 的返回值
    return effective_flower_code == 3 and 2 <= number <= 9
```

**关键边界**：经核实 `Card:getColor` 返回的是花色码而非红/黑颜色（`Card:getFlower` 在 `Card.lua:185-187` 直接 `return self:getColor()`），`Skill:isJudgeColor` 只是判断该码是否在 `judgeSuccessColor` 数组内；；若牌在座位上，`seat:getFlower(...)`（定义于 `PlayerSeat.lua:3095`）允许技能改写花色，因此入参应取 `card:getColor()` 的最终结果而非静态牌面花色；；点数边界为闭区间：`>= 2` 且 `<= 9`（A=1、10、J/Q/K 均不满足）。

详细原文与测试说明见 [`rule_spec/R03_闪电黑桃2至9判定.md`](rule_spec/R03_闪电黑桃2至9判定.md)。

## R04 闪电可使用与判定区/帷幕/彩石/酒战免疫条件（ShanDian:canUse）

**一句话可执行规则**：仅当父类 `ShanDian.super.canUse(self)` 通过、判定区尚无 `SkillId.SHANDIAN`、且下列条件均不满足时返回 true：①牌为非武将牌且黑色（`self.skillCard and not isGeneralCard() and isBlack()`）且座位拥有 `WEI_MU` 或 `MIAO_WEI_MU` 或（`TIAN_MU` 且非 `isGDT1()`）或装备技 `YE_XING_YI`；②座位有 `QIAN_JIE`；③`SeatState.DATA_CAISHI` 状态已开启；④`SeatState.DATA_JUZHAN` 状态已开启且 `seat.seatId` 在其 `getTargets()` 列表中。

**出处（文件:行号）**：`work/p1/lua/app.skill.normal.jinnang.ShanDian.lua:16-42（canUse，核心复合条件在第 24 行）`

**纯函数参考实现**：

```python
def shandian_can_use(super_ok, has_sd_in_judge, is_black_non_general_card,
                     wei_mu, miao_wei_mu, tian_mu, is_gdt1, ye_xing_yi,
                     qian_jie, caishi_open, juzhan_open, self_in_juzhan_targets):
    if not super_ok:
        return False
    if has_sd_in_judge:
        return False
    # 严格对应第24行 and 高于 or 的括号结构：只有 TIAN_MU 分支受 not isGDT1() 限制
    immune_by_card = is_black_non_general_card and (wei_mu or miao_wei_mu or (tian_mu and not is_gdt1) or ye_xing_yi)
    if immune_by_card or qian_jie or caishi_open or (juzhan_open and self_in_juzhan_targets):
        return False
    return True
```

**关键边界**：Lua `and` 优先级高于 `or`：第 24 行括号内 `TIAN_MU and not self:isGDT1()` 是一个合取项，而 `WEI_MU`、`MIAO_WEI_MU`、`YE_XING_YI` 独立成项，不受 `isGDT1()` 影响；；帷幕/夜行衣类免疫以“当前使用牌为非武将牌且黑色”为前提（虚拟转化牌须看 `isGeneralCard()` 与 `isBlack()`）；；`DATA_JUZHAN` 还必须检查目标列表包含自身 `seat.seatId`，仅状态开启但不在目标列表中不会禁用。

详细原文与测试说明见 [`rule_spec/R04_闪电canUse免疫条件.md`](rule_spec/R04_闪电canUse免疫条件.md)。

## R05 【自扫 1】非隐藏位置环最短下标距离（getSeatPositionDistance）

**一句话可执行规则**：先构造按 `getOrderSeats()` 顺序排列且过滤 `seat:isHide()` 的非隐藏位置环 `ring`，若 `seat1`/`seat2` 为空、二者 `seatId` 相等或 `n = #ring <= 1` 则返回 `0`；若在环中找不到任一 `seatId` 的下标则返回 `n`；否则计算 1-based 下标差 `d = |i1 - i2|` 并返回 `min(d, n - d)`。

**出处（文件:行号）**：`work/p1/lua/app.manager.game.GameManager.lua:747-773（getSeatPositionDistance）`；`work/p1/lua/app.manager.game.GameManager.lua:738-746（getSeatPositionRing）`

**纯函数参考实现**：

```python
def get_seat_position_distance(ring_seat_ids, seat1_id, seat2_id):
    if seat1_id is None or seat2_id is None or seat1_id == seat2_id:
        return 0
    n = len(ring_seat_ids)
    if n <= 1:
        return 0
    i1 = ring_seat_ids.index(seat1_id) + 1 if seat1_id in ring_seat_ids else None
    i2 = ring_seat_ids.index(seat2_id) + 1 if seat2_id in ring_seat_ids else None
    if i1 is None or i2 is None:
        return n
    d = abs(i1 - i2)
    return min(d, n - d)
```

**关键边界**：该函数只看 `isHide()` 过滤后的位置环，不检查 `isDead()`（与 R01 `getFixSeatGap` 过滤条件不同），适用于纯位置序距离；；任一座位不在环中时返回哨兵值 `n`（环长度），调用方需知该返回值不是常规 1..n/2 距离。

详细原文与测试说明见 [`rule_spec/R05_位置环最短距离.md`](rule_spec/R05_位置环最短距离.md)。

## R06 【自扫 2】兵粮寸断判定与藕香免疫/BOSS 三技反转（isJudgeSuccess）

**一句话可执行规则**：先按有效花色码计算 `result = (c ∈ {CardFlower.Heart=1, CardFlower.Diamond=2, CardFlower.Spade=3})`；若按 `param.seat` 找到目标座位，且该座位拥有 `SkillId.OU_XIANG_XIAO_LIANG` 则直接返回 false；否则若该座位拥有 `BOSS_YIN_SHOU`、`BOSS_YANG_SHOU`、`BOSS_XIONG_SHOU` 任一 BOSS 技能则返回 `not result`；目标座位不存在或无上述技能时返回 `result`。

**出处（文件:行号）**：`work/p1/lua/app.skill.normal.jinnang.BingLiangCunDuan.lua:20-39（isJudgeSuccess）`；`work/p1/lua/app.skill.normal.jinnang.BingLiangCunDuan.lua:13-17（judgeSuccessColor={Heart,Diamond,Spade}）`；`work/p1/lua/app.skill.Skill.lua:620-626（Skill:isJudgeColor）`

**纯函数参考实现**：

```python
def bingliang_is_judge_success(effective_flower_code, seat_exists=True, has_ouxiang=False, has_boss_rev=False):
    base = effective_flower_code in (1, 2, 3)  # Heart, Diamond, Spade（Club=4 不在列表中）
    if seat_exists:
        if has_ouxiang:
            return False
        if has_boss_rev:  # 三个 BOSS 技能满足其一即可
            return not base
    return base
```

**关键边界**：判断顺序严格为：先算花色 `base`，再查 `OU_XIANG_XIAO_LIANG`（优先级最高直接 false），最后查 BOSS 反转技能（即使 `base` 已为真也会被取反）；；若多个 BOSS 反转技能同时存在也只取反一次（循环内首个命中即 `return not result`）。

详细原文与测试说明见 [`rule_spec/R06_兵粮寸断判定与反转.md`](rule_spec/R06_兵粮寸断判定与反转.md)。

## R07 【自扫 3】铁索连环目标上限与座位状态/伏焰封锁（getMaxTargetCnt）

**一句话可执行规则**：当 `self:getSeat()` 存在时，若座位对当前技能牌做 `checkCardEnableBySeatState(SkillCardUseType.USE, SeatCardType.NORMAL_JINGNANG, card)` 不通过则最大目标数返回 `0`，否则若座位触发 `SkillId.FU_YAN`（伏焰）则返回 `1`；座位不存在或两项检查均未拦截时返回默认 `self.maxTargetCnt`（构造器默认值为 2）。

**出处（文件:行号）**：`work/p1/lua/app.skill.normal.jinnang.TieSuoLianHuan.lua:24-36（getMaxTargetCnt）`；`work/p1/lua/app.skill.normal.jinnang.TieSuoLianHuan.lua:6-7（minTargetCnt = 0, maxTargetCnt = 2）`

**纯函数参考实现**：

```python
def tiesuo_max_target_cnt(seat_exists=True, card_enable=True, fu_yan_triggered=False, base_max=2):
    if seat_exists:
        if not card_enable:
            return 0
        if fu_yan_triggered:
            return 1
    return base_max
```

**关键边界**：优先级为 `座位状态禁用(0) > FU_YAN 限制(1) > 默认上限(2)`，因为代码顺序先检查禁用并立即 return 0；；`FU_YAN` 限制为 1 而非 0，意味着允许单目标使用；`minTargetCnt` 固定为 0，与 `getMaxTargetCnt` 独立。

详细原文与测试说明见 [`rule_spec/R07_铁索连环目标上限.md`](rule_spec/R07_铁索连环目标上限.md)。

## R08 【自扫 4】攻击范围严格小于判定与 SHI_BIAN 扩展检查（isInAttackRange）

**一句话可执行规则**：默认当 `self:getSeatDistance(seat, ignoreTarget, ignoreSelectedEquipCard) < self:getAttackRange(seat, ignoreTarget, ignoreSelectedEquipCard)`（严格 `<`）时目标在攻击范围内；若 `self` 拥有 `SkillId.SHI_BIAN` 技能，还需额外遍历 `gameManager:getCanUseSeats()`，只要存在一个非自己、`v.seatId ~= seat.seatId` 且 `v:containsState(SeatState.BASE_ID + SkillId.SHI_BIAN)` 的座位 `v` 满足 `v:getSeatDistance(...) < v:getAttackRange(...)` 也返回 true；另近战距离判据 `isInAttackDistance` 为 `getSeatDistance(...) <= 0`。

**出处（文件:行号）**：`work/p1/lua/app.module.game.seat.PlayerSeat.lua:2716-2725（isInAttackRange）`；`work/p1/lua/app.module.game.seat.PlayerSeat.lua:2726-2728（isInAttackDistance）`

**纯函数参考实现**：

```python
def is_in_attack_range(self_has_shi_bian, special_v_hits, self_distance, self_attack_range):
    # special_v_hits: 对可出座位中满足 v 过滤条件的每个 v，预先算好的
    # (v:getSeatDistance < v:getAttackRange) 布尔序列
    if self_has_shi_bian and any(special_v_hits):
        return True
    return self_distance < self_attack_range

def is_in_attack_distance(distance):
    return distance <= 0
```

**关键边界**：`isInAttackRange` 用 `<`（不含等号），而 `isInAttackDistance` 用 `<= 0`（含等号），两个谓词不可混用；；`SHI_BIAN` 扩展分支中的距离与攻击范围都取自其他座位 `v`（`v:getSeatDistance` 与 `v:getAttackRange`），不是当前 `self` 的数值；；两处调用 `getSeatDistance` 时传入的 `ignoreTarget` 参数不同：主分支传原入参，距离距离零判据 `isInAttackDistance` 传 `nil`（`PlayerSeat.lua:2727`）。

详细原文与测试说明见 [`rule_spec/R08_攻击范围判定.md`](rule_spec/R08_攻击范围判定.md)。
