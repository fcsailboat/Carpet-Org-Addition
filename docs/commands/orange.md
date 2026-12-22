一些与本模组相关的功能

## 语法

- `orange permission <node> <level>`：设置一些子命令的使用权限
    - 需要`4`级命令权限
  - `<node>`可使用Tab补全，当前可用的权限节点有：
- `orange version`：获取`Carpet Org Addition`的版本
- `orange ruleself <player> <rule> [<value>]`：设置一些规则是否对指定玩家生效
    - 玩家可以为自己，也可以为假玩家，但不能是其他真玩家
  - 如果未指定规则值，则表示查询规则是否对指定玩家生效；规则值只接受布尔值
    - 规则值永久更改，即服务器重启后仍然有效
  - `<rule>`需要使用规则ID，当前支持：
      - `blockDropsDirectlyEnterInventory`：需要先将全局规则的值设为`custom`
- `orange dialog`：打开模组的内置对话框

## 示例

- 设置不允许非op玩家使用`/finder`命令查找方块
    - `/orange permission finder.block ops`
- 显示模组版本
    - `/orange version`
- 查询Steve的方块掉落物直接进入物品栏规则是否生效
    - `/orange ruleself Steve blockDropsDirectlyEnterInventory`
