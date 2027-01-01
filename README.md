<img src="docs/tt.png" width="128" alt="【T&amp;T】">

# TAB & Titles

**English** · [简体中文](README_zh-CN.md) · [Download Beta 3](https://github.com/Polaris-Polaris/Tab-and-Titles-Fabric/releases/tag/v1.0.0-beta.3) · [Changelog](CHANGELOG.md) · [Test results](docs/testing.md)

![Build](https://github.com/Polaris-Polaris/Tab-and-Titles-Fabric/actions/workflows/build.yml/badge.svg?branch=main) **1.0.0-beta.3 · Fabric 26.3 · GPL-3.0-only**

Give players titles for mining, building, farming and completing advancements. Show equipped titles in TAB, chat and nameplates. Vanilla players can join and manage titles in a chest menu.

**[Support the author](https://ifdian.net/a/polaris_)** · Each player gets one chat reminder per server login. Click **Don't show again** or use `/tt sponsor off` to opt out permanently on that server. Use `/tt sponsor on` to restore it. No OP or companion required.

Polaris-Polaris designs and maintains this project. AI assisted in generating the code, documentation and icon.

## Download and install

Open [Releases](https://github.com/Polaris-Polaris/Tab-and-Titles-Fabric/releases/tag/v1.0.0-beta.3) and expand **Assets**. Download the single universal JAR. GitHub source archives are for developers.

| Where | File for Minecraft 26.3 | Requirements |
| --- | --- | --- |
| Dedicated server | `Tab-and-Titles-fabric-26.3-1.0.0-beta.3.jar` | Java 25, Fabric Loader 0.19.5 or newer, matching Fabric API |
| Vanilla client | No files required | Use `/tt` and `/tt settings` |
| Optional Fabric client | `Tab-and-Titles-fabric-26.3-1.0.0-beta.3.jar` | Same Fabric requirements, press K |

Stop the game or server and remove previous TAB & Titles JARs, including the old standalone client if installed. Put the universal JAR in `mods/`. Keep your world and configuration. Client installation only enables the optional settings UI. Singleplayer does not start the title service. The migration JAR is for legacy SQLite imports only. Never load two server builds together.

## First title

New servers start with no titles or rarities. Copy the following two files, keeping the directory names. If you already use the same IDs, review your definitions first.

| Source | Server destination |
| --- | --- |
| [Rare](examples/rarities/rare.yml) | `config/tabandtitles/rarities/rare.yml` |
| [Miner](examples/miner.yml) | `config/tabandtitles/titles/miner.yml` |

Run `/tt validate` as an operator. If it passes, run `/tt reload`. Open `/tt` to see 掘地者. Mine 100 blocks to unlock it. At 5,000 the wooden pickaxe icon becomes stone. Title IDs come from filenames and should remain stable.

For a two-step challenge, [deep.yml](examples/deep.yml) requires 100 stone first, then a new diamond advancement. Supply [legendary.yml](examples/rarities/legendary.yml) before using the redstone or broken-item examples. Review reward commands before enabling them.

## Player controls

| Command | Use |
| --- | --- |
| `/tt` | Left-click to equip, right-click to favorite. G opens Minecraft Quick Actions. |
| `/tt layout split` | Separate public and unlocked hidden titles. Also accepts single, double and default. |
| `/tt language en_us` | Select English, zh_cn, auto or default. Custom title text keeps its original language. |
| `/tt track miner` | Track an eligible title. Enable the progress channels on the server first. |
| `/tt settings tab off` | Hide titles in your own TAB view. Use `/tt settings reset` to clear editable preferences. |
| `/tt rank` | Open the visual leaderboard when enabled. |

The optional client uses the same server-side preferences. Screenshots show a test goal with both progress channels enabled.

![Display options and server locks](docs/gpt-settings.png)
![Private BossBar and ActionBar](docs/gpt-bars.png)

## Administration

Start with the [base settings](src/main/resources/defaults.yml) and [optional features](src/main/resources/features.yml). Edit the existing YAML keys. Validate before reloading. ActionBar, BossBar, visual rankings, automatic backups, configuration migration and LuckPerms checks start disabled.

- `/tt policy header force_on` locks the header on. `force_off` hides it. `optional_on` and `optional_off` allow player choices. `default` removes the command override. Global switches still apply.
- [Permission table](README_zh-CN.md#luckperms-权限) lists the nodes. Explicit LuckPerms decisions override defaults when enabled. The parent `tabandtitles.player.settings` and per-option permission must both allow edits.
- For cross-server transfers, preserve `config/tabandtitles/` and the world together. Stop normally, back up, replace the old server JAR and verify with `/tt validate`. Roll back with the matching old JAR, world and configuration. The 0.9.0-alpha companion still uses protocol v1.
- [Chinese reference](README_zh-CN.md) covers conditions, periodic titles, command rewards, backups, legacy imports and placeholders.

## Troubleshooting

**Empty menu?** Check the rarity ID and file location. **No K screen?** Check client key conflicts or use `/tt settings`. **Locked option?** Check `/tt policy`, feature switches and permissions. **Missing head prefix?** Check existing scoreboard teams and nickname mods. **Different Minecraft version?** Use a build tested for that version.

## Build and report issues

Run `./gradlew build` or `gradlew.bat build` with JDK 25. Outputs go to `build/libs/`. The server includes SnakeYAML. Only the optional `-Pmigration` build includes SQLite JDBC. See [verification](verification/README.md). Include game, Loader, Fabric API and mod versions in [bug reports](https://github.com/Polaris-Polaris/Tab-and-Titles-Fabric/issues/new/choose). Remove private data from logs.

[License](LICENSE)
