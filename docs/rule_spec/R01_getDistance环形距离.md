# R01 存活座次槽位距离与取环最短修正（getDistance / getFixSeatGap）

## 一句话可执行规则

> 从 seat1 的行动索引 `actionIdex1` 起在长度为 `seatCnt = table.nums(self.seats)` 的座位槽环上顺序扫描至多 `seatCnt` 个槽位，对满足“座位存在且未死亡、非空、未隐藏”的槽位令 `dis += 1`（若该座位 `seatId == seat2.seatId` 则累加后立即 break，目标因死亡/隐藏等被跳过时不会提前 break 而是扫满一圈），随后计算 `dis = min(dis, getAliveCount() - dis)` 并返回全局距离修正钩子 `app.divineBrawlManager:getGlobalEffectBaseDistance(seat1, seat2, dis)` 的结果。

## 出处（文件:行号）

- `work/p1/lua/app.manager.game.GameManager.lua:715-720（getDistance）`
- `work/p1/lua/app.manager.game.GameManager.lua:721-737（getFixSeatGap）`

## 原文摘录

```lua
function GameManager:getDistance(seat1, seat2)
  local dis = self:getFixSeatGap(seat1, seat2)
  dis = math.min(dis, self:getAliveCount() - dis)
  dis = app.divineBrawlManager:getGlobalEffectBaseDistance(seat1, seat2, dis)
  return dis
end
function GameManager:getFixSeatGap(seat1, seat2)
  local dis = 0
  local seatCnt = table.nums(self.seats)
  local actionIdex1 = self:getActionIndexBySeatId(seat1.seatId)
  for i = actionIdex1, actionIdex1 + seatCnt - 1 do
    local idx = i + 1
    idx = idx % seatCnt
    local seat = self:getSeat(self:getSeatIdByActionIndex(idx))
    if seat and not seat:isDead() and not seat:isEmpty() and not seat:isHide() then
      dis = dis + 1
      if seat.seatId == seat2.seatId then
        break
      end
    end
  end
  return dis
end
```

## 纯函数参考实现（已实跑单测验证）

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

## 边界与实现注意

- `seatCnt` 用 `table.nums(self.seats)`（总座位表项数），而取环补边用 `self:getAliveCount()`（存活数），两者口径不同；
- 槽位 `idx = (i + 1) % seatCnt` 后再经 `getSeatIdByActionIndex` 映射，说明扫描顺序以行动索引为准而非原始 `seatId` 大小；
- `min(dis, aliveCount - dis)` 在 `dis > aliveCount` 时可能为负，`getDistance` 本身不夹紧到 0（夹紧在 `getSeatDistance` 末尾）；
- 目标座位若因 `isDead/isEmpty/isHide` 被过滤，`if seat.seatId == seat2.seatId` 不会执行，循环会扫描完整 `seatCnt` 槽。
