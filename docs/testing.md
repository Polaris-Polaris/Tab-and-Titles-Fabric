# 26.3 compatibility and measured results · 兼容与实测

| Component | Tested | Scope |
| --- | --- | --- |
| Minecraft Java | 26.3 | Dedicated server and optional client |
| Fabric | Loader 0.20.1, API 0.169.0+26.3 | JDK 25 |
| Carpet | 26.3 v260915 | BOT prefix and TAB packets |
| CustomName | 0.5.0 | BOT head label |
| Placeholder API / Styled Chat | 3.2.0 / 2.14.0 | Placeholder resolution and single title rendering |
| LuckPerms | 5.5.85 | Live parent and individual display permissions on a separate dedicated server |

## 1.0.0-beta.3

- The universal JAR passed 328 dedicated server checks, including old data, Carpet and sponsor preferences. A simulated 432,000 ticks with 8 players and 408 titles measured 155 MiB at both endpoints.
- 158 configuration checks passed. Headless client checks loaded the packaged JAR and exercised native controls at three widths across all 128 lock masks. No interactive client session was run for Beta 3.
- 通用包通过 328 项独立服务端检查和 158 项配置检查。客户端测试覆盖打包内容和无窗口控件，未启动游戏实机联机。

## 1.0.0-beta.2

The server probe passed 328 checks and 432,000 accelerated ticks. Both languages link to the exact sponsor URL. The opt-out control runs the player command, display resets preserve the preference, and players can opt back in. The local configuration suite passed 158 checks, including saving and reopening the opt-out flag.

中英文赞助链接与关闭按钮、重置后保持关闭、手动恢复和玩家档案重新读取均通过验证。未操作真实支付页面。

## 1.0.0-beta.1

These are reference measurements from the 1.0.0-beta.1 game logic before the packaging change. A mixed-mod run passed 323 checks with eight simulated players, 408 titles and 1,728,000 accelerated mod ticks. JVM heap after GC started and ended at 155 MiB. This does not measure full server TPS or 24 hours of real traffic.

The display-state benchmark used four warmups and the median of seven rounds of 20,000 operations per build. Without LuckPerms integration, 0.9.0-alpha used 759 ns and allocated 2,616 bytes per operation. Beta used 73 ns and 16 bytes. The headless client check covers all 128 lock masks at three widths.

Run LuckPerms tests on a dedicated instance. The partial GameTest lifecycle can cause a WebEditorStore shutdown exception. See [test instructions](../verification/README.md).

以上是打包调整前的游戏逻辑实测。模拟刻数不能代替真实在线时长。显示设置基准仅测状态生成，不包含网络与绘制。客户端检查覆盖三种宽度和全部 128 种锁定组合。不同 Minecraft 版本与真人跨版本联机尚未验证。
