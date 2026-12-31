# R02 座位攻防距离与浓雾天气修正（PlayerSeat:getSeatDistance）

## 一句话可执行规则

> 若技能距离忽略查询 `checkSeatDistanceIgnoreOther(seat)` 返回 `state=true` 则直接返回 `(distance, realDis)`，否则按 `dis = gameManager:getDistance(self, seat) - self:getAttackDistance(...) + seat:getDefensiveDistance(...)` 计算基础攻防距离，若当前天气为 `Weather.GWTHeavyFog` 且 `PlayerSeatFigure.isEnemyInActivity(self.figure, seat.figure)` 为真再令 `dis += 1`，记录 `realDis = dis` 后返回 `(max(dis, 0), realDis)`。

## 出处（文件:行号）

- `work/p1/lua/app.module.game.seat.PlayerSeat.lua:2738-2754（getSeatDistance）`
- `work/p1/lua/app.module.game.seat.PlayerSeat.lua:2729-2737（checkSeatDistanceIgnoreOther 前置覆盖）`

## 原文摘录

```lua
function PlayerSeat:getSeatDistance(seat, ignoreTarget, ignoreSelectedEquipCard)
  local state, distance, realDis = self:checkSeatDistanceIgnoreOther(seat)
  if state then
    return distance, realDis
  end
  local dis = app.gameManager:getDistance(self, seat)
  dis = dis - self:getAttackDistance(seat, ignoreTarget, ignoreSelectedEquipCard)
  dis = dis + seat:getDefensiveDistance(self, ignoreTarget, ignoreSelectedEquipCard)
  if app.gameManager:isWeather(Weather.GWTHeavyFog) and PlayerSeatFigure.isEnemyInActivity(self.figure, seat.figure) then
    dis = dis + 1
  end
  local realDis = dis
  if dis < 0 then
    dis = 0
  end
  return dis, realDis
end
-- 前置覆盖:
function PlayerSeat:checkSeatDistanceIgnoreOther(seat)
  for k, v in pairs(self:getGeneralSkills()) do
    local state, distance, realDis = v:getDistanceIgnoreOther(self, seat)
    if state then
      return state, distance, realDis
    end
  end
  return false, 0, 0
end
```

## 纯函数参考实现（已实跑单测验证）

```python
def seat_distance(base_dis, attack_dis, defense_dis, heavy_fog, enemy_in_activity,
                  ignore_state=False, ignore_distance=0, ignore_real=0):
    if ignore_state:
        return ignore_distance, ignore_real
    dis = base_dis - attack_dis + defense_dis + (1 if (heavy_fog and enemy_in_activity) else 0)
    real_dis = dis
    return max(dis, 0), real_dis
```

## 边界与实现注意

- 返回值是双值 `(dis, realDis)`：`dis` 夹紧为非负，`realDis` 保留未夹紧原值（`getRealSeatDistance` 在 `PlayerSeat.lua:2755-2758` 取第二返回值）；
- `getAttackDistance` 对应 `countRange(..., type=2)`（`PlayerSeat.lua:2762-2764, 2790-2792`），`getDefensiveDistance` 对应 `type=3`（2765-2767, 2792-2793）；
- 天气加成的两个条件 `isWeather(Weather.GWTHeavyFog)` 与 `isEnemyInActivity` 是 `and` 关系，缺一不可。
