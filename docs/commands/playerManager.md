假玩家管理器

## 语法

- ~~`playerManager autologin <name> <autologin>`：控制假玩家是否在服务器启动时自动登录~~
- `playerManager save <player> [<comment>]`：保存玩家数据
- `playerManager reload`：重新从文件加载玩家数据
- `playerManager modify <name> ...`：修改指定玩家的玩家数据
    - `... comment <comment>`：为指定玩家数据设置注释，空字符串表示移除注释
    - `... resave`：用在线假玩家当前的状态更新玩家数据
    - `... autologin <autologin>`：控制指定玩家是否在服务器启动时自动登录
    - `... startup ...`：设置指定玩家启动时执行的动作
        - `... (use|attack|kill) [<delay>]`：启动时执行对应动作；`use`为右键使用副手，`attack`为左键使用主手，`kill`为让假玩家退出游戏；`<delay>`默认为`1t`
        - `... (use|attack|kill) clear`：移除对应的启动动作
        - `... run <command> [<delay>]`：启动时执行指定命令；`<delay>`默认为`1t`
        - `... run <command> clear`：移除指定命令
- `playerManager remove <name>`：删除一个玩家数据
- `playerManager spawn <name>`：生成一个假玩家
- `playerManager kill <player>`：让指定假玩家下线
- `playerManager respawn [<time>]`：重新生成快照中记录的离线假玩家
    - 如果未指定`<time>`，使用上一次保存的快照；否则使用对应时间的快照
- `playerManager list [<filter>]`：列出所有保存的玩家
    - 如果指定了`filter`参数，则只列出名称或注释中包含指定字符串的玩家
- `playerManager group ...`：设置玩家分组
    - `... add <name> <group>`：将一名玩家添加到组，如果组不存在，则自动创建
    - `... remove <name> <group>`：将一名玩家从组中删除
  - `... list ...`：列出玩家分组情况
      - `... group <group>`：列出指定组中的玩家
      - `... ungrouped`：列出未分组的玩家
      - `... all`：列出所有玩家
  - `... spawn <group>`：生成指定组内的所有假玩家
  - `... kill <group>`：让指定组内的所有假玩家下线
- `playerManager batch <prefix> <start> <end> ...`：批量管理假玩家
    - `spawn [<at>]`：生成一系列玩家，可用`<at>`指定生成坐标，未指定时使用命令执行位置
    - `kill`：让一系列玩家下线
    - `drop`：让一系列玩家丢弃所有物品
    - `trial [<at>]`：生成一系列玩家，并在30游戏刻后让其下线，可用`<at>`指定生成坐标
- `playerManager schedule ...`
    - `... relogin <name> ...`
        - `... <interval>`：用来控制假玩家每隔指定时间重复的上线下线
        - `... stop`：停止上述操作
      - 需要先启用规则`假玩家生成内存泄漏修复`，否则命令会提示启用
    - `... (login|logout) <name> <delayed> (h|min|s|t)`：用来控制指定假玩家在指定时间后上线/下线
    - `... cancel <name>`：取消指定玩家的上线/下线计划
    - `... list`：列出所有上述计划
- `playerManager safeafk ...`
    - `... set <player> [<threshold>] [<save>]`
        - 为指定假玩家设置安全挂机
        - 如果未指定`threshold`，默认为5
        - `save`参数用于控制是否永久更改
    - `... cancel <player> [<save>]`
        - 取消设置指定假玩家的安全挂机
        - `save`参数用于控制是否永久更改
    - `... list`：列出所有设置了安全挂机的假玩家
    - `... query <player>`：查询指定玩家的安全挂机阈值

## 示例

- 保存Steve的玩家数据
    - `/playerManager save Steve`
- 召唤Steve
    - `/playerManager spawn Steve`
- 为Steve设置注释
    - `/playerManager modify Steve comment "挂机挖矿"`
- 列出所有已保存的假玩家
    - `/playerManager list`
- 生成玩家`bot_1`~`bot_256`：
    - `/playerManager batch bot 1 256 spawn`
- 重新生成上次保存的玩家快照中的离线假玩家
    - `/playerManager respawn`
