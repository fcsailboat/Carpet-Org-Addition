用来在生存模式和旁观模式之间切换

## 语法

- `spectator`：在自己的生存模式和旁观模式之间切换
    - 从旁观模式切换回生存模式后会自动回到原位置
- `spectator player <player>`：切换指定玩家的游戏模式
    - 只能指定命令执行者自己或假玩家
- `spectator spectate <target>`：进入指定实体的旁观视角
    - 自己必须处于旁观模式
  - 不能旁观自己
- `spectator teleport dimension <dimension> [<location>]`：将自己传送至指定维度
    - 自己必须处于旁观模式或创造模式
    - 如果指定了`location`，则表示传送至指定维度的指定位置
    - 如果在主世界和下界之间传送并且未指定位置，则会自动换算坐标
- `spectator teleport entity <entity>`：将自己传送至指定实体位置
    - 自己必须处于旁观模式或创造模式
- `spectator teleport location <location>`：将自己传送至指定位置
    - 自己必须处于旁观模式或创造模式
- `spectator tp <location>`：将自己传送至当前维度的指定坐标
    - `teleport location`的简化版，自己必须处于旁观模式或创造模式
- `spectator tp <entity>`：将自己传送至指定实体位置
    - `teleport entity`的简化版，自己必须处于旁观模式或创造模式

## 示例

- 将自己的游戏模式在生存模式和旁观模式之间切换
    - `/spectator`
- 将处于旁观模式的自己传送至下界对应位置
    - `/spectator teleport dimension minecraft:the_nether`
- 将Bot在生存模式和旁观模式之间切换
    - `/spectator player Bot`
- 旁观一只猪
    - `/spectator spectate @n[type=pig]`
- 将自己传送到坐标0 100 0
    - `/spectator tp 0 100 0`
