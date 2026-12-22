用于向其他玩家发送物品

## 语法

- `mail send <player>`：向一名玩家发送手上的物品
- `mail multiple <player>`：向一名玩家发送多个物品
    - 执行命令后会打开一个GUI，将物品放入GUI再关闭屏幕即可发送
- `mail collect <id>`：收取指定单号的快递
    - 只能收取发送给自己的快递
- `mail recall <id>`：撤回指定单号的快递
    - 只能撤回自己发送的快递
- `mail intercept <id>`：拦截指定单号的快递，必须指定单号
    - 由`mail.intercept`权限节点控制，默认为`2`级命令权限，可通过`/orange permission`修改
- `mail list`：列出所有快递

`send`和`multiple`如果目标玩家在线，则目标不能是命令执行者自己或假玩家。

## 示例

- 将手上的物品发送给Alex
    - `/mail send Alex`
- 接收单号为3的快递
    - `/mail collect 3`
- 撤回单号为3的快递
    - `/mail recall 3`
- 列出所有快递
    - `/mail list`
