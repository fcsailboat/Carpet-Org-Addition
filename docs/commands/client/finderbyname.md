根据翻译后的名称查找方块、物品或村民交易

## 语法

- `finderbyname item <item> [<radius>]`：查找周围容器中的指定物品
    - `<radius>`默认为128，最大为512
- `finderbyname item <item> from offline_player`：在离线玩家的物品栏和末影箱中查找指定物品
- `finderbyname block <block> [<radius>]`：查找周围的指定方块
    - `<radius>`默认为128，最大为512
- `finderbyname trade item <item> [<radius>]`：查找周围出售指定物品的村民
    - `<radius>`默认为128，最大为512
- `finderbyname trade enchantment <enchantment> [<radius>]`：查找周围出售指定附魔书的村民
    - `<radius>`默认为128，最大为512

## 示例

- 查找周围64格内的钻石
    - `/finderbyname item 钻石 64`
- 在离线玩家的物品栏和末影箱中查找钻石
    - `/finderbyname item 钻石 from offline_player`
