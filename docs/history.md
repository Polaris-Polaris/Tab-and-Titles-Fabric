# Earlier development notes

## 0.7.7-alpha

- Reuse TAB templates, sampled metrics and shared header/footer packets. Preserve individual player placeholders and merged HUDs.
- Read identical statistic counters once per adjacent group of simple threshold checks. Skip a group below its lowest threshold only if every member is a simple test of that statistic. Keep campaign, sequence and compound conditions on their existing evaluation path.
- Reuse unchanged locked items for simple statistics and advancements within an open menu. Recheck progress, ownership, first winner, tracking, language and server rates. Animated names still update.

## 0.7.6-alpha

- Start new configurations with an empty rarity map. Keep existing configuration files and rarity overrides.
- Follow the system UI font and add a shortcut to create a rarity without losing the current draft. New titles require an explicit rarity choice.
- Warn about missing legacy common definitions and protect them from removal while in use.

## 0.7.4-alpha

- Keep the last successfully loaded or written snapshot for backup rotation. A damaged primary file can no longer overwrite the backup during a normal save.
- Coalesce pending updates per player and retain newer changes through write retries. The server thread no longer copies the full player index on every save request.
- Refresh cached statistics at logout, reload and shutdown. Release session and placeholder caches, handle disconnects during reward processing, and avoid overflow in combined bow and crossbow totals.

## 0.7.3-alpha

- Compose TAB names when preparing the player info packet so CustomName cannot replace the equipped title with a bare name. Respect the server's showTab setting.
- Show the Carpet BOT label in CustomName 0.5.0 overhead text without changing saved nicknames or adding a persistent scoreboard team.

## 0.7.2-alpha

- Added optional Placeholder API title fields, Styled Chat message handoff, display names and cached LuckPerms group metadata. Existing formats and permissions are unchanged by default.

## 0.7.1-alpha

- Resolve pending live unlocks under the original configuration before reload or normal shutdown. Avoid redundant saves on disconnect.
- Cover rapid layout changes, sorting, delayed clicks, empty libraries, repeated reloads and snapshot recovery in regression tests.

## 0.7.0-alpha

- Added personal layout and language preferences, double chests, separate hidden sections and protection against sorting bursts.
- Added collection, rarity and progress leaderboards, ownership rates, offline administration, audit records, recurring counters, quotas, ordered tasks, opt-in rewards, sounds and per-channel formatting.
- Added page design, title pins, drag sorting, tier simulation, bilingual controls and configuration ZIP transfer with backup and rollback.

## 0.6.0-alpha

- Added optional counter-based levels for a single title, with per-level names, icons, palettes, text effects and glint. Optional private notifications and progress bars follow the same thresholds.
- Added manual editing for YAML and separate level overrides for SAOTitle, preserving the original JSON and player data.

## 0.5.6-alpha

- Added a read-only adapter for SAOTitle 1.7.3 definitions. Reuse the original statistics, tier colors, visibility, display units, advancement lists and rainbow thresholds.
- Preserved vanilla Quick Actions for clients without mods. Use /tt to open the title chest directly.

## 0.5.5-alpha

- Added persistent per-player title tracking with right-click, /tt track, /tt untrack and progress reports. The menu and commands now share progress text and visibility checks.
- Reuse menu selections and button items between refreshes. Avoid copying two stat trigger sets and reuse indexed stat keys.
- Fixed regranting expired timed titles before the next sweep. Respect the time window of first-unlock rewards.
- Report failed commands as failures, include storage queue status in /tt debug and recover malformed null counters from a valid backup.

## 0.5.4-alpha

- Server owners can move, hide and restore the nine actions anywhere in a single chest. Icons remain tied to their vanilla items.
- Added dynamic pagination and /tt page for layouts without navigation buttons. Existing installations keep their default layout until edited.

## 0.5.3-alpha

- Fixed the menu to a 27-slot chest with 18 titles per page and nine vanilla items in the bottom row.
- Removed row, button position and icon overrides. Legacy overrides are ignored.

## 0.5.2-alpha

- New configurations start with a single chest. Configurations without menuRows retain the original six rows.
- Preserved bottom-row controls when resizing and added size, pagination and migration tests.

## 0.4.0-alpha

- Added optional advancementLast rules for checking cumulative goals at the instant an advancement completes. Existing ALL rules accept either order.
- Coalesced repeated triggers, indexed event names and limited chained checks to dependent titles.

## 0.3.1-alpha

- Reuse parsed templates, palettes, public TAB headers and footers, and prepared player rows within a refresh.
- Queue advancement checks on awards and route statistic changes to matching rules. Recheck on data pack reload.
- Stop evaluating ALL, ANY and COUNT groups once their outcome is known. Skip idle checks for permanent titles.

## 0.3.0-alpha

- Expanded display templates, status colors, animation controls, per-viewer placeholders and Carpet integration.
- Added event-indexed title checks, temporary rewards, hidden states, progression rules and dated advancement import.
- Added menu search, live progress, filtering, customizable buttons, separate message formats and admin events.

## 0.2.0-alpha

- Added lightweight JSON storage, atomic updates, backup recovery and an optional SQLite migration artifact.
- Incrementally index vanilla statistics and reuse TAB ordering while players and priorities stay the same.

## 0.1.0-alpha

- Added a configurable player list, Carpet bot identification and a server-side title menu.
- Added YAML rules, vanilla stat and advancement import, SQLite profiles and first-unlock tracking.
- Added sample titles as opt-in files.
