# 26.3 compatibility and measured results · 兼容与实测

| Component | Tested | Scope |
| --- | --- | --- |
| Minecraft Java | 26.3 | Dedicated server and optional client |
| Fabric | Loader 0.20.1, API 0.169.0+26.3 | JDK 25 |
| Carpet | 26.3 v260915 | BOT prefix and TAB packets |
| CustomName | 0.5.0 | BOT head label |
| Placeholder API / Styled Chat | 3.2.0 / 2.14.0 | Placeholder resolution and single title rendering |
| LuckPerms | 5.5.85 | Live parent and individual display permissions on a separate dedicated server |

## 1.0.0-beta.5

- The isolated server used 33 other top-level mod JARs from the dedicated test instance. Only the TT definitions were copied. Third-party configs used test defaults and local bindings. This does not cover the production proxy or every feature of each mod.
- The 26.3 client under Xvfb joined, opened display settings, changed the header, restored defaults and opened the six-row menu. Denying `tabandtitles.player.settings.footer` with LuckPerms 5.5.85 locked only the footer among the available controls. The server loaded 29 titles. Switching ownership to Styled Chat on reload changed `/tt debug` accordingly.
- A separate mixed probe with Lithium, FerriteCore, Carpet, CustomName, Styled Chat and Placeholder API passed 328 checks plus 432,000 simulated ticks. The packaged UI checks and 167 configuration checks passed.
- During startup spark reported a null player list and timed out collecting world stats before the server was ready. The server then accepted the client. Voice Chat started on loopback. Audio and proxy forwarding were not exercised.

## 1.0.0-beta.4 (internal build, included in Beta 5)

- Used a separate Fabric 26.3 dedicated server and a real 26.3 client under Xvfb on the test host. An automated client probe exercised the registered key mapping, received settings, toggled TAB header visibility, reset it and opened a six-row menu. Beta 3 registered Page Up. Beta 4 registered K.
- Repeated the connection with Fabric API and the test probe only, without TAB & Titles on the client. Both `/tt settings` and `/tt` worked. Each run showed one sponsorship reminder, then confirmed opt-out and opt-in.
- 158 configuration checks, 128 lock combinations at three UI widths and 328 mixed integration checks passed. Simulated 432,000 ticks with eight players and 408 titles. No production server or player account was used.
- 游戏主机使用离线测试账号、虚拟显示和自动化探针，未测试正版登录、实体键盘或玩家整合包。已有按键不会强制重置。

### Beta 3 与 Beta 4 性能对比

在同一测试主机上各运行三轮，表中取各轮结果的中位数。第一组与联机环境有重叠，后四轮依次独立运行 Beta 4、3、3、4。耗时为探针测到的模组每刻纳秒数，分配量为每刻线程分配字节数。负载与 JVM 预热会影响计时，不能推算整服 TPS。

| 场景 | Beta 3 耗时 | Beta 4 耗时 | Beta 3 分配 | Beta 4 分配 |
| --- | ---: | ---: | ---: | ---: |
| 空服 | 14 | 14 | 0 | 0 |
| 8 人 | 7071 | 6660 | 4273 | 4053 |
| 追加 400 称号 | 12248 | 8186 | 4474 | 4254 |
| 挖石头 | 13075 | 9887 | 4492 | 4273 |
| 打开菜单 | 67929 | 62520 | 18895 | 18151 |
| 追踪中挖石头 | 9246 | 9137 | 4544 | 4277 |
| 追踪中闲置 | 4656 | 6271 | 3835 | 3591 |

追踪闲置场景分配量减少，耗时中位数上升约 1.62 微秒。候选包为 585,576 字节，原版为 764,330 字节。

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
