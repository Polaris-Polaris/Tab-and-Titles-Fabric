# Changelog

## 1.0.0-beta.3

- Ship one Fabric JAR for dedicated servers and optional client settings. The server mixins only load on dedicated servers.
- Keep v1 display packets, player data and configuration unchanged. Remove the old standalone client before installing the universal JAR.

## 1.0.0-beta.2

- Add matching 【T&T】 icons for the dedicated server and optional client.
- Show one optional support link when a player joins. Use `/tt sponsor off` or `/tt sponsor on` to change the saved preference independently of display settings.

## 1.0.0-beta.1

- Package the dedicated server and optional client for Minecraft 26.3. Include standalone example rarities and verify the first-title setup.
- Evaluate shared display permissions once per operation. Keep individual checks live and preserve locked preferences on reset.
- Keep the v1 display protocol and existing world and YAML formats.

## 0.9.0-alpha

- Introduce the optional settings client, vanilla settings commands, server policy controls and private BossBar.

## 0.8.0-alpha

- Add optional ActionBar, visual rankings, configuration migration, snapshots and LuckPerms checks.

## Earlier builds

- [Previous development notes](docs/history.md)
