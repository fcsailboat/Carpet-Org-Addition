查找玩家周围的指定方块，物品或交易

## 语法

- `finder block <blockState> [<radius>]`：在指定半径内搜索指定方块
    - `<radius>`默认为128，最大为512
- `finder block <blockState> from <from> to <to>`：在指定范围内搜索指定方块
- `finder item <itemStack> [<radius>]`：在指定半径内搜索指定物品
    - `<radius>`默认为128，最大为512
- `finder item <itemStack> from ...`
    - `... <from> to <to>`：在指定范围内搜索指定物品
  - `... offline_player`：在离线玩家的物品栏和末影箱内搜索指定物品
- `finder trade item <itemStack> [<radius>]`：在指定半径内搜索指定交易
    - `<radius>`默认为128，最大为512
- `finder trade enchanted_book <enchantment> [<radius>]`：在指定半径内搜索指定附魔书交易
    - `<radius>`默认为128，最大为512
- `finder stop`：停止当前正在进行的查找任务

## 示例

- 查找周围30格以内的黑曜石
    - `/finder block minecraft:obsidian 30`
- 查找周围32格的容器内的烟花火箭
    - `/finder item minecraft:firework_rocket 32`
- 查找周围32格以内出售绿宝石的村民
    - `/finder trade item minecraft:emerald 32`
- 在坐标 (0, 64, 0)到 (10, 80, 10)的范围内查找黑曜石
    - `/finder block minecraft:obsidian from 0 64 0 to 10 80 10`
- 在离线玩家的物品栏和末影箱中查找活塞
    - `/finder item minecraft:piston from offline_player`
- 在离线玩家的物品栏和末影箱中查找任意食物
    - `/finder item *[minecraft:food] from offline_player`
- 停止当前查找任务
    - `/finder stop`
