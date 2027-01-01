<img src="docs/tt.png" width="128" alt="【T&amp;T】">

# TAB & Titles

[English](README.md) · **简体中文** · [下载 Beta 5](https://github.com/Polaris-Polaris/Tab-and-Titles-Fabric/releases/tag/v1.0.0-beta.5) · [更新记录](CHANGELOG.md) · [测试报告](docs/testing.md)

Minecraft Java 26.3 · Fabric · GPL-3.0-only

挖够 100 个方块，就能拿到「掘地者」。继续挖到 5000 个，菜单里的木镐会变成石镐。这是仓库里的[一个例子](examples/miner.yml)，服主可以自己改名字、图标和解锁条件。

## 游戏截图

以下为 Beta 5 英文演示服实机截图。称号和布局均为示例，新服默认没有称号。

**玩家列表**

4 名玩家和 2 个 Carpet 假人分开计数。玩家名旁显示称号、血量和延迟，底部显示 TPS 和 MSPT。

![玩家列表](docs/screenshots/player-list.png)

**称号箱子**

示例服选了分类大箱子，空位用粉色玻璃板填充。

![称号箱子](docs/screenshots/menu.png)

**显示设置**

服主锁定了 TAB 页眉，玩家仍可调整其余六项。

![显示设置](docs/screenshots/settings.png)

**称号进度**

资深矿工的目标是挖掘 10,000 个方块，目前完成 6,420 个。示例服同时开启了顶部和快捷栏进度条。

![称号进度](docs/screenshots/progress.png)

[中文设置界面](docs/gpt-settings.png) · [中文进度条](docs/gpt-bars.png)

## 玩家怎么用

服务器装好以后，原版玩家也能用。输入 `/tt` 打开称号箱子，左键佩戴，右键收藏。按 G 会先进入原版快捷操作页。

- 想把普通称号和隐藏称号分开看，输入 `/tt layout split`。
- 想隐藏自己 TAB 列表里的称号，输入 `/tt settings tab off`。别人看到的内容不变。
- 想改回默认设置，输入 `/tt settings reset`。服主锁定的选项不会跟着改。

`/tt settings` 可以在聊天栏里直接点。喜欢用图形界面的话，在自己的 Fabric 客户端也装一份同样的 JAR 和 Fabric API。**Beta 3 默认按 Page Up，Beta 5新装默认按 K。** 升级后沿用之前的按键，去「选项 → 控制 → 按键绑定 → 多人游戏」里看一下就知道了。

## 服主怎么装

1. 准备好 Java 25、Fabric Loader 0.19.5 或更新版，以及适配 26.3 的 Fabric API。
2. 停服后，把[发行页](https://github.com/Polaris-Polaris/Tab-and-Titles-Fabric/releases) **Assets** 里的通用 `.jar` 放进服务端 `mods/`。同一个实例里只留一份 TAB & Titles。旧服先看[升级与回滚](#升级与回滚)。
3. 开服一次，找到 `config/tabandtitles/`。新服的称号菜单是空的，添加称号后才会显示。

### 创建第一个称号

下面两个文件都用 UTF-8 保存。已有同名文件的话，先看看里面写了什么，别直接覆盖。

先在 `config/tabandtitles/rarities/rare.yml` 里定义稀有度。文件名里的 `rare` 就是下一步要用的 ID。

```yaml
name: 稀有
weight: 20
colors: ["#5BBEE3"]
broadcast: false
```

再把下面这段保存到 `config/tabandtitles/titles/miner.yml`。这里先用木镐，想让图标随挖掘数量升级，可以直接用[完整版 miner.yml](examples/miner.yml)。

```yaml
name: 掘地者
rarity: rare
icon: minecraft:wooden_pickaxe
conditions:
  - type: BLOCKS_MINED
    target: 100
```

用 OP 账号输入 `/tt validate`，检查通过后再输入 `/tt reload`。打开 `/tt`，应该能看到「掘地者」。挖够 100 个方块就能解锁。

想先看看戴上是什么样，可以用 `/tt give 玩家名 miner` 直接发给自己。这里的 `miner` 取自文件名，发放后尽量别改名。

想把累计数量和进度放在同一个称号里，可以参考[岩层之下](examples/deep.yml)。玩家要先挖 100 个石头，再拿到钻石进度。用 `broken.yml` 或 `redstone.yml` 时，记得一起放入 [legendary.yml](examples/rarities/legendary.yml)。

## 配置索引

[主配置](src/main/resources/defaults.yml) · [附加功能](src/main/resources/features.yml) · [指令](#指令) · [权限表](#luckperms-权限) · [升级与回滚](#升级与回滚) · [常见问题](#常见问题)

### 个人显示设置

比如你关掉了头顶称号，其他玩家照样能看见你戴的称号。服务器按玩家 UUID 保存这份设置，换电脑也不用重设。

客户端只提供设置界面。单人世界不会启动称号系统，连到不支持的服务器时，按快捷键只会在本地显示提示。

| 项目标识 | 作用 | 生效前提 |
| --- | --- | --- |
| header | TAB 页眉 | showTab 开启 |
| footer | TAB 页脚 | showTab 开启 |
| tab | TAB 列表中的玩家称号 | showTab 开启，行模板包含称号 |
| head | 玩家头顶的称号前缀 | head 开启，原版队伍未占用 |
| actionbar | 快捷栏上方的追踪进度 | actionBar.mode 已启用且正在追踪 |
| bossbar | 屏幕顶部的追踪进度 | bossBar.mode 已启用且正在追踪 |
| notices | 解锁、同步摘要、首获、升级文字 | 该通知本身满足发送条件 |

仅控制本模组产生的内容，保留 BOT 标记及其他模组的 HUD。服主可控制服务端发送的显示内容，玩家按 F1 隐藏原版界面或使用其他客户端渲染模组仍可能影响最终画面。

#### 玩家命令

- `/tt settings tab off` 隐藏自己视角内的 TAB 称号。可用 on、off 或 default。
- `/tt settings tab default` 清除这一项偏好。`/tt settings reset` 清除所有可编辑偏好。强制项保留旧选择，服主解除锁定后重新生效。

#### 服主管理

`/tt policy` 查看规则。以下命令立即生效并写入 `config/tabandtitles/display-policy.json`，重启保留。该文件中的单项规则优先于 `config.yml` 的 features.display。用 default 移除命令覆盖。

| 示例命令 | 效果 |
| --- | --- |
| `/tt policy header force_on` | 强制显示页眉，玩家无法关闭 |
| `/tt policy head force_off` | 强制隐藏头顶称号，玩家无法开启 |
| `/tt policy tab optional_on` | 默认显示 TAB 称号，玩家可自行切换 |
| `/tt policy footer optional_off` | 默认隐藏页脚，玩家可自行切换 |
| `/tt policy header default` | 页眉恢复跟随配置 |

默认由原版管理员或控制台管理。启用 LuckPerms 集成后，管理节点为 `tabandtitles.admin.policy`。玩家修改需要 `tabandtitles.player.settings` 和对应的单项权限，例如 `tabandtitles.player.settings.head`。玩家节点未指定时沿用开放的默认值。拒绝修改权限会锁定当前状态，强制指定某种显示状态请用 force_on 或 force_off。所有入口都由服务端校验。

#### BossBar 与模板

BossBar 默认关闭。旧版配置不会自动写回。需要启用时在原有 features 下合并以下子项，避免重复定义 features。以下示例让服主强制显示页眉和顶部进度，允许玩家自行关闭解锁提示。

```yaml
features:
  display:
    header: force_on
    bossbar: force_on
    notices: optional_on
  bossBar:
    mode: changes
    interval: 20
    duration: 80
    threshold: 80
    segments: 10
    color: rarity
    format: "%title%  ·  %current%/%goal%  %percent%%  %state%"
    colors:
      miner: pink
    formats:
      miner: "矿工 · %current%/%goal%  %state%"
    exclude: []
```

保存后执行 `/tt validate`、`/tt reload`，玩家使用 `/tt track miner`（请替换为本服实际 ID）。强制显示不会开启已关闭的功能、自动选择追踪目标或展示未公开的隐藏目标。

- mode 取 `"off"`、`changes`、`always` 或 `near`。changes 仅在开始追踪或数值变化后显示，默认 80 刻约 4 秒。always 持续显示。near 在达到 threshold 百分比或等待后置成就时显示。interval 为采样间隔，单位为刻。
- segments 取 0、6、10、12 或 20，0 为连续条。color 支持 pink、blue、red、green、yellow、purple、white，rarity 取最接近稀有度首色的原版颜色，dynamic 按进度切换红黄绿。
- 模板变量、等待文字、按称号覆盖格式和排除名单沿用 ActionBar 的写法。顶部进度仅本人可见，取消追踪、解锁、离线或重载时清理。两个进度条都开启时可以同时显示。


### 附加功能

**以下功能默认关闭。** 新服启动后会生成带关闭选项的配置，旧服没有这些字段时也保持关闭。若上一个测试版已经写入开启值，换包不会覆盖它们。按需修改已有字段，避免重复添加 features。

```yaml
autoMigrate: false
features:
  bossBar:
    mode: "off"
  actionBar:
    mode: "off"
  ranking:
    enabled: false
  backup:
    enabled: false
  permissions:
    enabled: false
```

#### 配置迁移

如需迁移，在旧配置顶层手动添加 `autoMigrate: true`。下次启动或重载时，未标注版本的旧配置通过完整校验后会添加缺少的顶层字段 `configVersion`、`autoMigrate` 和 `features`。原文件按字节备份到同目录的 `config.yml.pre-v1-*.bak`。保留原注释、已有的 features 区块和其他设置，区块里未填的值沿用代码默认值。特殊 YAML 写法不能安全追加时只在内存里用默认值。设顶层 `autoMigrate: false` 可关闭自动写回。若要还原配置，停服后将对应 .bak 复制为 config.yml 并关闭自动迁移。配置版本高于当前支持版本时拒绝加载。

#### 追踪提示 ActionBar

`/tt track miner` 开始追踪，`/tt untrack` 取消。把 miner 换成你自己的称号 ID。提示位于快捷栏上方，仅本人可见。与其他模组共用原版提示区域，最后发出的消息会覆盖前一条。默认关闭，设为 `changes` 后仅在首次追踪或进度变化时发送。也能在称号箱子内右键追踪未解锁的称号。

下面是可复制的示例。已有 features 时只修改对应子项，不要重复添加同名键。

```yaml
features:
  actionBar:
    mode: changes
    interval: 20
    color: "#F5A6D2"
    width: 12
    filled: "■"
    empty: "□"
    format: "%title%  %bar%  %current%/%goal%  %state%"
    waiting: "累计已达标，等待新成就"
    waitingEn: "Waiting for a new advancement"
    formats:
      miner: "矿工  %percent%%  还差 %remaining%  %state%"
    exclude: [special]
```

- mode 可选 `"off"`、`changes`、`always`。interval 为 2～1200 刻，常驻建议 20 刻。width 为 1～64。formats 按 ID 覆盖模板，exclude 按 ID 关闭提示。
- 单项显示实际数值。多项显示已达标条件数和所需数量。顺序任务显示当前步骤的增量，支持 `%stage%`、`%stages%`。要求最后再解锁新成就的任务，累计部分达标后 `%state%` 显示等待提示。取消追踪后让原版自然淡出。

#### 可视化排行榜

将 `features.ranking.enabled` 改为 true 后，用 `/tt rank` 打开箱子。底部可切换收集、稀有度、累计榜，翻页、刷新、查看本人排名或关闭。累计榜可点选称号，也可用 `/tt rank progress miner` 直达。保留独立的文字榜 `/tt top`。未持有的隐藏和谜题称号不会出现在累计选择页。假人不入榜。

- `features.ranking.enabled` 控制可视化榜。boards 可从 `[collection, rarity, progress]` 中选一个或多个，第一个是默认页。size 可设 27 或 54。limit 为 1～10000，默认列前 100 名，本人排名按完整名单计算。
- `icons` 与 `colors` 各填四项，依次对应前三名和其他名次。filler 是空白处的物品 ID，填 `""` 留空。row 支持 `%rank%`、`%name%`、`%score%`，heading 支持 `%type%`、`%page%`、`%pages%`。
- 默认 `refreshTicks: 60`，可设 10～72000。翻页复用同一份排名，打开后等到间隔结束再点刷新。离线玩家显示最近一次采样。可视化榜设置不会关闭文字榜。

#### 备份与恢复

`features.backup.enabled` 默认为 false，设为 true 后可创建、查看或恢复快照。minutes 默认 60，按游戏刻换算，0 只关自动任务。keep 默认 24，限制自动快照数量，手动快照和恢复前的副本需自行整理。快照保存在当前世界的 `tabandtitles-backups/`，与原有的滚动 .bak 独立。

| 命令 | 用途 |
| --- | --- |
| `/tt backup create` | 手动创建快照，等待返回完整 ID |
| `/tt backup list [页码]` | 每页显示 8 个快照，按新到旧排列 |
| `/tt backup restore <ID> confirm` | 校验并暂存，下次正常启服后生效 |
| `/tt backup cancel` | 启服前取消待恢复任务 |

**恢复会回退所有玩家的称号档案和首获记录。** 不回退原版统计、进度、世界、已执行的奖励或称号定义。玩家再次上线时，原版统计仍然满足的条件可能再次触发历史同步。恢复前会保留当前主存档，ID 含 before。需要回退时再对该 ID 执行恢复命令并重启。关闭自动备份不会取消已排队的恢复，取消请用 cancel。请另行保留异地备份。

#### LuckPerms 权限

默认 `features.permissions.enabled: false`，需要接入时改为 true，`prefix: tabandtitles`，`opFallback: true`。仅查询在线用户的权限缓存。未安装或禁用集成时使用原版管理员权限。接入时显式允许或拒绝优先，未设置时玩家功能开放，管理功能按 opFallback 决定是否沿用 OP。控制台保留原版权限。变更权限后如补全列表未刷新，可重新进服。

| 节点前缀 | 可分别设置的后缀 |
| --- | --- |
| `tabandtitles.player.` | settings、menu、layout、language、equip、unequip、favorite、track、progress、rate、rank、top |
| `tabandtitles.admin.` | policy、give、revoke、setfirst、resetfirst、sync、inspect、validate、reload、preview、debug、event、importfirsts |
| `tabandtitles.player.settings.` | header、footer、tab、head、actionbar、bossbar、notices |
| `tabandtitles.admin.offline.` | give、revoke、inspect |
| `tabandtitles.admin.backup.` | create、list、restore、cancel |

例如给协管组单独开放在线发称号，用 `/lp group helper permission set tabandtitles.admin.give true`。离线发放、回收和恢复快照各自独立。menu 控制打开称号箱子，track 控制开始追踪，取消追踪始终可用。rank 只管可视化榜，top 只管文字榜。重载、发放和恢复权限请仅分配给可信管理人员。


### 可选兼容

- **CustomName 0.5.0 与 Carpet** 同时安装时，假人头顶昵称沿用 BOT 前缀，真人头顶保持原有昵称设置。开启 `showTab` 并在 `row` 和 `botRow` 分别保留 `%title%`，真人 TAB 显示佩戴称号，假人显示 BOT。关闭 `showTab` 后 TAB 名字交由原版和其他模组处理。

保持原有配置即可继续独立运行。安装包不附带第三方模组，普通玩家无需安装客户端模组。用 `/tt debug` 查看模组检测结果。

- **Placeholder API 3.2.0** 提供 `%tabandtitles:title%`（聊天格式的佩戴前缀）、`%tabandtitles:label%`（称号文字）、`%tabandtitles:rarity%`（稀有度）和 `%tabandtitles:count%`（已登记的持有数量）。异步调用使用上一次刷新的快照。
- **Styled Chat 2.14.0** 可以在其配置的 `default.display_name` 中，将 `%tabandtitles:title%` 放在原显示名模板之前，例如 `%tabandtitles:title%${default}`。不要在消息格式里再加一遍。完成后在 TT 的 `config.yml` 中设 `styledChatOwnsMessages: true`，将聊天、进退服和死亡消息排版交给 Styled Chat。默认关闭，两个组件都检测到时才生效。
- **LuckPerms 5.5.85** 可在 TAB 行使用 `%lp_group%`、`%lp_prefix%`、`%lp_suffix%`。例如 `row: "%lp_prefix%%title%%display_name%%lp_suffix%"`。读取在线用户缓存，支持常用 & 颜色码，未安装或无缓存时输出空白。不授予或更改任何权限。
- `%display_name%` 读取游戏显示名，适合通过游戏显示名提供昵称的模组。`%player%` 仍显示原名。旧 SAOTitle 继续用配置迁移，不建议同时启用两个 TAB 实现。

### 兼容性诊断（Beta 5）

服务端启动、执行 `/tt reload` 或管理员查看 `/tt debug` 时，会列出检测到的常用模组版本和实际生效的配置。检测到模组只说明它已加载。提示不会修改配置。

- `formatter=TT` 表示 TT 仍处理消息。若同时运行 Styled Chat，请按上文配置模板和交接选项。缺少必要依赖时会提示回退。
- `permissions=vanilla` 表示使用原版权限。要启用权限节点，需安装 LuckPerms 并设置 `features.permissions.enabled: true`。
- `externalHeader=true` 表示收到过其他来源的 TAB 页眉页脚。内容交替覆盖时可用 `mergeHud: true`。若另一个模组负责整个玩家列表，可用 `showTab: false`。
- 客户端启动日志出现 `Key conflict` 时，在按键设置的多人游戏分类中改键，或直接用 `/tt settings`。

### 箱子与语言

保留原版 G 快捷操作页。输入 `/tt` 直接打开菜单。新装默认为单箱，已有存档自动读取新增字段的默认值。

| 玩家指令 | 用途 |
| --- | --- |
| `/tt layout` | 点击选择单箱、大箱、分类大箱或跟随服务器。只影响自己，重登保留。 |
| `/tt layout split` | 54 格分类大箱。先列公开称号，再列已解锁的隐藏称号，每类至少一页。内容超过 45 格时自动续页。 |
| `/tt layout single`、`double`、`default` | 选择单箱、普通大箱或服主默认值 |
| `/tt language` 或 `/tt lang` | 选择 `zh_cn`、`en_us`、`auto` 跟随客户端、`default` 跟随服务器。自定义名称与文案保持原文。 |
| `/tt top collection`、`/tt top rarity` | 查看持有数或所持称号稀有度权重总和前十 |
| `/tt top progress miner` | 查看指定称号累计排行。优先按等级来源，其次按首个可排名的顶层累计条件。 |
| `/tt rate miner` | 查看指定称号持有率，菜单说明同步展示 |

**整理键保护** 会等约 150 毫秒再执行孤立的普通点击，连续批量点击会被取消。快速双击也可能被拦截。纯服务端无法辨别间隔较长、形同普通点击的整理操作。

**排行口径** 持有率分母为已记录且未标记为假人的档案。过期、跨周期失效和被收回的称号不计。旧版默认开放的累计称号计入，管理员仅凭权限可临时佩戴的特殊称号不计。隐藏称号详情仅对有资格的玩家可见。离线累计值沿用最近快照，在线每分钟、退出和正常停服时采样，查榜时刷新在线数据。升级前没有快照的玩家需要先上线。

**离线管理** 仅管理员可用。执行 `/tt offline inspect 名字或UUID`、`/tt offline give 名字或UUID 称号ID` 或 `/tt offline revoke 名字或UUID 称号ID`。只操作有档案的玩家，旧档无名或重名时用完整 UUID。手动发放不触发自动奖励。世界目录的 `tabandtitles-audit.jsonl` 逐行记录解锁、收回、佩戴、首获管理与奖励尝试。尝试记录不代表指令成功，日志需要服主自行归档。

### 周期、限量、任务链与奖励

以下示例依赖 rare 稀有度。

```yaml
name: 当周矿工
rarity: rare
period: weekly
limit: 3
sequence: true
conditions:
  - {type: BLOCKS_MINED, id: 'minecraft:stone', target: 500}
  - {type: BLOCKS_MINED, id: 'minecraft:deepslate', target: 100}
rewards:
  - 'give @s minecraft:diamond 1'
unlockSound: minecraft:entity.player.levelup
levelSound: minecraft:block.note_block.chime
equipSound: minecraft:block.note_block.pling
tabFormat: '[%label%] '
chatFormat: '「%label%」'
headFormat: ''
```

1. `period` 可选 `none`、`daily`、`weekly`、`monthly`，按主配置 `periodZone` 的当地日期计算，默认上海时间，周一和每月一日换期。第一次检查记录基线，不补算基线之前的累计。换期时重置该称号的持有、佩戴、收藏和任务进度，保留管理员撤销标记、永久首获记录和原版统计。在线按秒检查，离线玩家上线时处理。
2. 默认不限制人数。`limit` 大于零时按服务端成功登记顺序占名额，历史同步和管理员发放也占名额，撤销不腾出名额。周期称号每期重新计算。
3. 顺序任务使用 `mode: ALL` 和 `sequence: true`，至少两步。首项看当前累计或本期增量，后续累计仅算进入该步骤之后的新增量。成就只认该步骤中新完成的进度。原版只完成一次的进度不适合每期重复。周期与顺序仅支持平铺累计条件，成就仅可作为顺序步骤。修改任务结构时建议用新 ID，防止旧步骤沿用。
4. 奖励默认关闭。请逐项核对全部 `rewards` 后，由服主在 `config.yml` 手动设置 `rewardCommandsEnabled: true`。指令以服务端权限执行，每行一条，不加斜杠。`@s` 指向解锁者，`%player%` 替换为其 UUID。只对实时自动解锁执行，历史同步、手动发放和普通重登不补发。物品通过原版 give 指令发放。外部命令执行和存档写盘不能保证断电时的原子性。
5. 三个音效字段填客户端能识别的声音 ID，升级音效需要配置等级。展示格式用 `%label%` 放置称号，主模板需保留 `%title%` 或对应的 `%tab_title%`、`%chat_title%`、`%head_title%`。省略格式沿用默认，YAML 空字符串隐藏。头顶前缀仍会避让已有队伍。

### 累计等级

一个称号只占一个格子。等级直接跟随玩家已有的累计值，解锁条件、佩戴记录、收藏与首获仍按称号 ID 计算。未设置等级的称号沿用原样。

手写 YAML 可参考 `examples/miner.yml`。`levels.source` 是条件类型和冒号后完整条件 ID 的组合，例如 `BLOCKS_MINED:*`、`BLOCKS_MINED:minecraft:stone`。等级配置由 `tiers`、`notify`、`progressBar` 组成。每档必填 `at`，可选 `icon`、`name`、`colors`、`effect`、`glint`。省略 `glint` 时沿用佩戴发光。未达到解锁条件的称号仍遵守原可见性规则。



### SAOTitle 1.7.3 配置兼容

如需沿用原目录，将原始 `saotitle.json` 的副本放到 `config/tabandtitles/saotitle.json`，保留 common 稀有度。停用旧模组，防止重复修改 TAB 和名字。旧定义按原顺序读取，ID 不得与 titles 目录下的 YAML 重复。原始 JSON 由服务端只读加载。普通新安装无需此文件。

- 保留旧版显示名、颜色、加粗、隐藏、统计口径、单位和判档规则。按原服务端逻辑，累计称号可直接佩戴，成就要求全部完成，原版游戏管理员可佩戴特殊称号。旧 JSON 中的 permission 和 ownerOnly 字段保留，旧版佩戴逻辑本身不额外检查这些字段。
- JSON 定义和玩家持有记录分开。仅复制定义不会导入玩家存档。原始记录缺少取得时间，迁移时用 0 表示未知，不显示虚构日期，不补发全服首获。先备份原版统计、旧配置、玩家文件及目标世界，再离线迁移。
- 兼容层只在读取旧成就条件时把 `minecraft:husbandry/netherite_hoe` 对应到 26.3 的 `minecraft:husbandry/obtain_netherite_hoe`。实时解锁和历史补发使用同一进度，原文件保持不变。
- 纯服务端保持原版 G 快捷操作页。`/tt` 直接打开玩家选择的箱子菜单。
- 手动编辑 `config.yml` 时，`menuButtons` 使用从 0 到 26 的格号。例如 `menuButtons: {previous: 18, close: 22, next: 26}` 只显示三个按钮。省略整个字段会保留九个默认按钮，写成 `{}` 隐藏全部。格号不可重复。`menuGlass` 使用 `none`、`clear` 或原版染色玻璃板的颜色名，例如 `light_blue`。

## 升级与回滚

从 0.9.0-alpha、Beta 2 或 Beta 3 升级至 Beta 5 时，保持 Minecraft 26.3。正常停服后备份世界和 `config/tabandtitles`，只替换服务端 Mod，保留原有配置和世界中的 `tabandtitles.json`。开服后用 `/tt validate` 检查称号。这些版本沿用 v1 显示协议，旧版可选客户端可以继续使用。玩家也可以卸载客户端模组，改用 `/tt settings`。

升级 Minecraft 时，请选择适配目标游戏版本的服务端 Mod、Fabric Loader 和 Fabric API。使用可选客户端的玩家也需要匹配游戏版本的客户端包。请先在世界副本上测试。

0.2.x 和 0.3.x 用户停服后直接替换轻量版 JAR。已有 YAML 和 JSON 会继续读取。新选项采用默认值，旧配置文件不会自动插入新行。需要调整时从 [完整模板](src/main/resources/defaults.yml) 复制对应项，执行 `/tt validate`、`/tt reload`。

新服直接放入轻量版。仅有 0.1.0 的 tabandtitles.db 且还没生成 JSON 时，先停服并备份整个世界，用带 migration 后缀的 JAR 替换旧 JAR，启动一次。确认日志有 Migrated 且世界目录生成 tabandtitles.json 后停服，换成轻量版。任一时刻只安装一个版本。旧数据库保留，后续数据只写入 JSON。

玩家档案和首获记录保存在同一份快照。后台每秒合并待写变更，放置等事件每 100 游戏刻提交一批，正常停服会刷盘。异常断电可能丢失尚未提交的变更。主文件无法解析时自动尝试上一版 .bak，损坏文件留作排查。两个文件均不可用时会停用模组并记录错误，需从世界备份恢复。避免在运行中编辑存档。

回滚前正常停服并另存当前世界。恢复升级前同一时间点的世界、配置和服务端 JAR，再启动校验。快照之后的变化不会出现在恢复后的世界中。跨游戏版本请先在副本验证。

## 常见问题

- **菜单为空或校验失败**。检查两个 YAML 的目录、缩进和稀有度 ID。`rare` 必须对应 `rarities/rare.yml` 或主配置中的同名定义。
- **按 K 没反应？** Beta 3 先试 Page Up。只在服务端装了模组的话，用 `/tt settings`。
- **按钮灰色**。请服主用 `/tt policy` 查看锁定与功能总开关，再核对权限。服主解除强制显示后会恢复玩家原来的偏好。
- **进度条没出现**。检查对应的 `mode`，选择未解锁的可追踪称号并运行 `/tt track miner`。`changes` 只在进度变化时提示。
- **换游戏版本后不能加载**。本版两端均限定 Minecraft 26.3。升级游戏前请另找已适配目标版本的构建。

## 指令

| 玩家 | 用途 |
| --- | --- |
| /tt、/tt list | 打开称号界面 |
| /tt progress | 查看追踪目标的条件与进度。未追踪时打开称号界面 |
| /tt progress ID | 查看单个称号的当前进度，不改变追踪目标 |
| /tt track ID、/tt untrack | 追踪一个公开称号，或取消追踪 |
| /tt page 页码 | 直接跳转到指定页，页码从 1 开始 |
| /tt equip ID、/tt unequip | 佩戴、卸下 |
| /tt favorite ID | 切换收藏 |
| /tt search 关键字 | 按 ID、中文名、分类搜索，点搜索按钮可清空 |
| /tt help | 简短帮助 |

| 管理员 | 用途 |
| --- | --- |
| /tt give 玩家 ID、/tt revoke 玩家 ID | 发放或收回，收回后禁止自动重获，手动发放可解除 |
| /tt inspect 玩家、/tt sync 玩家 | 查询或补发历史称号 |
| /tt setfirst 玩家 ID、/tt resetfirst ID | 指定或清除首获，控制台可重置 |
| /tt event 玩家 事件名 | 为这个玩家累计一次自定义事件，适合与数据包配合 |
| /tt importfirsts | 从已保存的进度文件补录有唯一最早时间的首获 |
| /tt validate、/tt reload | 检查或重载配置 |
| /tt debug、/tt preview | 查看玩家数、首获数、称号数和存档写入队列，或预览自己的列表行 |

除 offline 子命令外，玩家参数指在线玩家。默认使用原版管理员权限，也可按上文配置 LuckPerms。撤销称号保留历史解锁记录。首获重置后由下一次符合要求的新解锁获得。

## 追踪与进度

- 在箱子里右键一个未解锁且可追踪的公开称号，它会排在匹配结果的第一位。再次右键取消。对已拥有称号右键仍是收藏。选择新目标会替换旧目标。
- 追踪按玩家保存，重新登录后保留。解锁、撤销、活动结束或配置移除、转为隐藏时自动取消。筛选和搜索仍然有效。仅管理员发放的单条件称号、已过期或已失效的称号不能追踪。
- 用 `/tt progress miner` 查看挖掘计数（需已安装对应称号）。聊天最多展示 24 行详情，更多内容见箱子。不会定时刷屏。严格顺序模式仍需在累计达标后新完成进度。隐藏、神秘和仅显示名称的称号在获得前不公开条件。
- 追踪状态随玩家数据保存。旧版存档没有此字段时默认不追踪。请保留世界目录中的 `tabandtitles.json` 和 `tabandtitles.json.bak`。

## 称号文件

每个文件一个称号，用 UTF-8 保存。文件名限小写英文、数字、下划线、短横线。示例见 examples。主配置见 [defaults.yml](src/main/resources/defaults.yml)。

必填 name、rarity、conditions。可选 category 分类、icon 图标、description 描述、hidden 隐藏、broadcast 全服公告、first 是否参与首获、parent 前置称号 ID、keepParent 是否保留旧称号。starts 和 ends 接受带引号的 UTC 时间字符串，如 "2027-01-01T00:00:00Z"，限定发放时段。时间条件检查的是达标时累计值。永久持有为默认，expires 设置绝对到期时间，durationSeconds 设置领取后有效秒数，同时设置时取较早时间。到期会卸下并从已有称号中移除，保留历史解锁记录，管理员可重发仍在有效期内的称号。

- visibility 支持 visible 正常、hidden 完全隐藏、name 仅公开名字、mystery 仅显示问号。旧版 hidden 仍有效。
- 进阶默认 keepParent 为 true，allowParent 为 false 时保留前级但限制佩戴。autoEquip 默认关闭。weight 用于 TAB 排序。
- effect、animationInterval 可覆盖稀有度中的 effect、interval。firstMark、firstGlow、firstAnnounce、firstTitle 可覆盖全局首获标记、流光、公告和纪念称号。稀有度或单个称号设置 first 为 false 可以禁用首获。
- 已解锁称号左键佩戴，右键收藏。点击页码在默认顺序与稀有度顺序间切换。搜索按钮给出可点击的聊天命令，点开后补上关键词发送。每页显示 18 到 27 个称号，自动跳过操作按钮。隐藏翻页键后可用 `/tt page 2` 打开第二页。默认底行从左到右依次为上一页（箭）、筛选（漏斗）、分类（书）、稀有度（钻石）、页码排序（空地图）、卸下（屏障）、搜索（指南针）、关闭（橡木门）、下一页（箭）。language 可选 auto、zh_cn、en_us。

mode 可为 ALL、ANY、COUNT，最后一种配合 count 数量。嵌套条件用 type 指定 ALL、ANY 或 COUNT，子条件放在 children 数组中。数值条件默认 target 为 1。

| type | id 及语义 |
| --- | --- |
| BLOCKS_MINED | 省略统计全部，或 minecraft:stone、"#minecraft:logs" |
| ITEMS_BROKEN | 省略统计全部，或 minecraft:iron_pickaxe |
| ADVANCEMENT | minecraft:story/mine_diamond 等进度 ID |
| STAT | 原版统计，如 custom/minecraft:play_time（刻）、custom/minecraft:deaths、custom/minecraft:fish_caught、killed/minecraft:zombie、crafted/minecraft:bread、used/minecraft:totem_of_undying |
| TITLE | 曾经获得的前置称号 ID |
| DEATH | 原版伤害来源消息 ID，如 fall |
| PLACED | minecraft:stone 或 "*"，通过 BlockItem 放置事件累计 |
| DIMENSION | minecraft:the_nether 等维度 ID，进入或在该维度上线时记录 |
| LOGIN | "*"，安装后累计登录次数 |
| HARVEST | 成熟的 CropBlock 作物被玩家破坏，填 minecraft:wheat 等，也可填 "*" |
| COLLECTION | 当前拥有且配置有效的称号数，省略 id |
| EVENT | 自定义事件名，如 festival，管理员执行 /tt event 玩家名 festival |
| MANUAL | 仅手动授予 |

除严格顺序外，原版统计与进度支持历史补发。自定义事件从安装后记录。假人不参与实时发放。运行时扣除观测到的假人统计增量，原版统计文件保持原样。历史数据和共用 UUID 的原版进度无法可靠区分替身。首获以服务器处理新解锁的顺序为准。firstTitle 可填写一个 MANUAL 纪念称号 ID，firstGlow、firstMark、firstAnnounce 分别控制首获闪光、标记、公告。

管理指令 /tt importfirsts 只会为没有首获记录、无前置、单一 ADVANCEMENT 条件的称号补录。按当前原版进度要求计算完成时间，多人同一最早时间时跳过。它会同步扫描已保存的世界进度文件，建议低峰使用。离线时以 UUID 显示，真人登录后补名字。补录与管理员指定不会追发纪念称号。可用 /tt setfirst 手动修正。

## 显示及兼容性

- header、footer、row、botRow 和消息模板支持 `&#RRGGBB` 切换颜色。头尾变量按查看者渲染，列表行按所属玩家渲染。
- 服务器变量为 %server%、%online%、%total_online%、%max%、%bots%、%tps%、%mspt%、%announcement%。TPS 按 20 刻的实际用时采样并受目标刻率限制。间隔单位为游戏刻，冻结或变速会影响刷新。
- 玩家变量为 %title%、%player%、%health%、%max_health%、%ping%、%title_rarity%、%title_count%、%title_total%、%title_progress%、%playtime%（完整小时）、%deaths%、%blocks_mined%、%items_broken%。原版客户端决定头像、网络信号和列宽。
- sorting 可组合 human、priority、rarity、weight、playtime、name。用加号升序或减号降序，例 `[human, "-priority", "-weight", name]`。priorities 以玩家名为键。
- headerEffect 可用 wave、gradient、rainbow、shine、breathe、type、none 或 frames。frames 读取自定义帧列表。称号使用 titleEffect，支持除 frames 外的上述效果。interval 控制实际刷新，animationInterval 控制动画相位。lowImpact 为 true 时至少间隔 20 刻刷新一次 TAB。
- showBots 显示假人，countBots 将假人计入 %online%，botNotices 打开假人进退服提示，mergeHud 合并 Carpet 等外部头尾。原版队伍成员保留原队伍前缀。
- messages 总开关下的 chat、joins、leaves、deaths 分别控制聊天名字、进入、离开、死亡。%message% 表示原版消息，在 chatName 里代表发送者名称。保留聊天签名。prefixFormat 中 %label% 为称号文字。headFormat 仅控制玩家头顶名字前面的部分。
- unlockText、firstText 支持 %player% 和 %label%。普通解锁通知服从称号或稀有度的 broadcast，首获公告由 firstAnnounce 控制。批量达到 summaryThreshold 时合并普通通知。

## 关于项目

项目由 Polaris-Polaris 设计和维护，代码、文档与图标使用 AI 辅助生成。

如果这个模组帮到了你，可以在[爱发电](https://ifdian.net/a/polaris_)支持我。每次进服会收到一条赞助提示。点「永久关闭」或输入 `/tt sponsor off`，以后在这个服就不会再收到。想恢复时输入 `/tt sponsor on`，不用找 OP。
