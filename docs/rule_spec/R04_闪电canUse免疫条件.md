# R04 闪电可使用与判定区/帷幕/彩石/酒战免疫条件（ShanDian:canUse）

## 一句话可执行规则

> 仅当父类 `ShanDian.super.canUse(self)` 通过、判定区尚无 `SkillId.SHANDIAN`、且下列条件均不满足时返回 true：①牌为非武将牌且黑色（`self.skillCard and not isGeneralCard() and isBlack()`）且座位拥有 `WEI_MU` 或 `MIAO_WEI_MU` 或（`TIAN_MU` 且非 `isGDT1()`）或装备技 `YE_XING_YI`；②座位有 `QIAN_JIE`；③`SeatState.DATA_CAISHI` 状态已开启；④`SeatState.DATA_JUZHAN` 状态已开启且 `seat.seatId` 在其 `getTargets()` 列表中。

## 出处（文件:行号）

- `work/p1/lua/app.skill.normal.jinnang.ShanDian.lua:16-42（canUse，核心复合条件在第 24 行）`

## 原文摘录

```lua
function ShanDian:canUse()
  if not ShanDian.super.canUse(self) then
    return false
  end
  local seat = self:getSeat()
  if seat:hasJudgeSkill(SkillId.SHANDIAN) then
    return false
  end
  if self.skillCard and not self.skillCard:isGeneralCard() and self.skillCard:isBlack() and (seat:hasGeneralSkill(SkillId.WEI_MU) or seat:hasGeneralSkill(SkillId.MIAO_WEI_MU) or seat:hasGeneralSkill(SkillId.TIAN_MU) and not self:isGDT1() or seat:hasEquipSkill(SkillId.YE_XING_YI)) then
    return false
  end
  if seat:hasGeneralSkill(SkillId.QIAN_JIE) then
    return false
  end
  local caishiState = seat:getSeatStates(SeatState.DATA_CAISHI)
  if caishiState and caishiState:getOpened() then
    return false
  end
  local juZhanState = seat:getSeatStates(SeatState.DATA_JUZHAN)
  if juZhanState and juZhanState:getOpened() then
    local targets = juZhanState:getTargets() or {}
    if table.indexof(targets, seat.seatId) then
      return false
    end
  end
  return true
end
```

## 纯函数参考实现（已实跑单测验证）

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

## 边界与实现注意

- Lua `and` 优先级高于 `or`：第 24 行括号内 `TIAN_MU and not self:isGDT1()` 是一个合取项，而 `WEI_MU`、`MIAO_WEI_MU`、`YE_XING_YI` 独立成项，不受 `isGDT1()` 影响；
- 帷幕/夜行衣类免疫以“当前使用牌为非武将牌且黑色”为前提（虚拟转化牌须看 `isGeneralCard()` 与 `isBlack()`）；
- `DATA_JUZHAN` 还必须检查目标列表包含自身 `seat.seatId`，仅状态开启但不在目标列表中不会禁用。
