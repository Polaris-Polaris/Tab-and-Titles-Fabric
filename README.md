<img src="docs/tt.png" width="128" alt="【T&amp;T】">

# TAB & Titles

**English** · [简体中文](README_zh-CN.md) · [Download Beta 5](https://github.com/Polaris-Polaris/Tab-and-Titles-Fabric/releases/tag/v1.0.0-beta.5) · [Changelog](CHANGELOG.md) · [Test results](docs/testing.md)

![Build](https://github.com/Polaris-Polaris/Tab-and-Titles-Fabric/actions/workflows/build.yml/badge.svg?branch=main) **1.0.0-beta.5 · Fabric 26.3 · GPL-3.0-only**

Mine 100 blocks to earn **Miner**. Keep digging and the wooden pickaxe in your title menu turns to stone, iron, diamond and finally netherite. That’s one of the examples below. You choose what counts, when a title unlocks and how it appears in TAB, chat and above a player’s head.

## Screenshots

These screenshots show Beta 5 on a Fabric 26.3 demo server. New servers start with an empty title menu.

**Player list**

4 players and 2 Carpet bots, with titles, health, ping, TPS and MSPT.

![Player list](docs/screenshots/player-list.png)

**Title collection**

Browse titles in a double chest. This server uses pink glass panes to fill empty slots.

![Title collection](docs/screenshots/menu.png)

**Display settings**

The server owner locked the TAB header. Players can still change the other six settings.

![Display settings](docs/screenshots/settings.png)

**Title progress**

Master Miner at 6,420 of 10,000 blocks. This server enabled both the boss bar and the action bar.

![Title progress](docs/screenshots/progress.png)

## Download and install

**Players** can join with vanilla Minecraft. Open `/tt` to equip a title or `/tt settings` to change what you see.

**Server owners** need Java 25, Fabric Loader 0.19.5 or later and Fabric API for Minecraft 26.3. Stop the server, put the universal JAR from [Releases](https://github.com/Polaris-Polaris/Tab-and-Titles-Fabric/releases) in `mods/` and start it once. Keep your world and configuration when upgrading. Remove older copies first. The migration build is only for legacy SQLite imports.

For a graphical settings screen, install the same JAR and Fabric API on your client. Remove the old standalone client first. Beta 3 defaults to **Page Up**. Fresh installs of Beta 5 use **K**. Check Controls → Multiplayer if you already have a saved binding. Singleplayer worlds do not run the title service.

## Add your first title

New servers start with no titles or rarities. Copy the following two files, keeping the directory names. If you already use the same IDs, review your definitions first.

| Source | Server destination |
| --- | --- |
| [Rare](examples/en/rarities/rare.yml) | `config/tabandtitles/rarities/rare.yml` |
| [Miner](examples/en/miner.yml) | `config/tabandtitles/titles/miner.yml` |

Run `/tt validate` as an operator. If it passes, run `/tt reload`. Run `/tt language en_us` for English menus, then open `/tt` to see **Miner**. Mine 100 blocks to unlock it. At 5,000 the icon changes to a stone pickaxe. Title IDs come from filenames and should remain stable.

For a two-step challenge, [deep.yml](examples/en/deep.yml) requires 100 stone first, then a new diamond advancement. Supply [legendary.yml](examples/rarities/legendary.yml) before using the redstone or broken-item examples. Review reward commands before enabling them.

## Player controls

| Command | Use |
| --- | --- |
| `/tt` | Left-click to equip, right-click to favorite. G opens Minecraft Quick Actions. |
| `/tt layout split` | Separate public and unlocked hidden titles. Also accepts single, double and default. |
| `/tt language en_us` | Select English, zh_cn, auto or default. Custom title text keeps its original language. |
| `/tt track miner` | Track an eligible title. Enable the progress channels on the server first. |
| `/tt settings tab off` | Hide titles in your own TAB view. Use `/tt settings reset` to clear editable preferences. |
| `/tt rank` | Open the visual leaderboard when enabled. |

## Administration

Start with the [base settings](src/main/resources/defaults.yml) and [optional features](src/main/resources/features.yml). Edit the existing YAML keys. Validate before reloading. ActionBar, BossBar, visual rankings, automatic backups, configuration migration and LuckPerms checks start disabled.

- `/tt policy header force_on` locks the header on. `force_off` hides it. `optional_on` and `optional_off` allow player choices. `default` removes the command override. Global switches still apply.
- [Permission table](README_zh-CN.md#luckperms-权限) lists the nodes. Explicit LuckPerms decisions override defaults when enabled. The parent `tabandtitles.player.settings` and per-option permission must both allow edits.
- For cross-server transfers, preserve `config/tabandtitles/` and the world together. Stop normally, back up, replace the old server JAR and verify with `/tt validate`. Roll back with the matching old JAR, world and configuration. The 0.9.0-alpha companion still uses protocol v1.
- [Chinese reference](README_zh-CN.md) covers conditions, periodic titles, command rewards, backups, legacy imports and placeholders.

## Running other mods

Use `/tt debug` to check which mods TT detected and who handles chat, permissions and the TAB header. The same summary appears at startup and after `/tt reload`.

- **Carpet** — Fake players get a BOT label and stay out of player statistics.
- **Styled Chat** — Put `%tabandtitles:title%` before `${default}` in `default.display_name`. With Placeholder API installed, set `styledChatOwnsMessages: true` in TT’s `config.yml` and reload.
- **LuckPerms** — Enable `features.permissions.enabled` to use permission nodes. For example, denying `tabandtitles.player.settings.footer` locks the footer setting for that player.
- **Another TAB mod** — Use `mergeHud: true` to combine headers and footers. If another mod manages the entire player list, set `showTab: false` in TT.

## Troubleshooting

- **Empty menu?** New servers start empty. Check both paths above and run `/tt validate`.
- **Locked setting?** Ask the server owner to check `/tt policy`, feature switches and permissions.
- **Missing nameplate prefix?** Check scoreboard teams and nickname mods.
- **K does nothing?** Check your client log for `Key conflict`. You can rebind the shortcut or use `/tt settings` without the client mod.

## Build and report issues

Run `./gradlew build` or `gradlew.bat build` with JDK 25. Outputs go to `build/libs/`. The server includes SnakeYAML. Only the optional `-Pmigration` build includes SQLite JDBC. See [verification](verification/README.md). Include game, Loader, Fabric API and mod versions in [bug reports](https://github.com/Polaris-Polaris/Tab-and-Titles-Fabric/issues/new/choose). Remove private data from logs.

## About

**[Support the author](https://ifdian.net/a/polaris_)** · Each player gets one chat reminder per server login. Click **Don't show again** or use `/tt sponsor off` to opt out permanently on that server. Use `/tt sponsor on` to restore it. No OP or companion required.

Polaris-Polaris designs and maintains this project. AI assisted in generating the code, documentation and icon.

[License](LICENSE)
