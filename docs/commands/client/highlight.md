高亮路径点

## 语法

- `/highlight <blockPos> [<second>|continue]`：设置高亮路径点
    - 首次执行会高亮路径点；对同一坐标再次执行会让玩家直接看向该路径点
    - `second`参数用来控制路径点高亮的时长，单位为秒，未指定时默认高亮60秒
        - 如果绑定了“清除高亮路径点”的快捷键，则省略`second`时路径点会持续显示
    - 如果指定为`continue`，则路径点会持续显示
- `/highlight clear`：清除正在高亮的路径点

## 示例

- 高亮显示坐标X=0，Y=64，Z=0：
    - `/highlight 0 64 0`
- 高亮显示坐标X=0，Y=64，Z=0，持续30秒
    - `/highlight 0 64 0 30`
- 持续高亮显示坐标X=0，Y=64，Z=0
    - `/highlight 0 64 0 continue`
- 清除高亮路径点
    - `/highlight clear`
