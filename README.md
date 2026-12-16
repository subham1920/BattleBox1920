<p align="center">
  <img src="https://raw.githubusercontent.com/subham1920/BattleBox1920/main/assets/logo.png" alt="BattleBox1920 Logo" width="220"/>
</p>

# BattleBox1920

[![CI](https://img.shields.io/github/actions/workflow/status/subham1920/BattleBox1920/ci.yml?branch=main&label=CI)](.github/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)
[![Modrinth](https://img.shields.io/badge/Modrinth-battlebox1920-1bd96a?logo=modrinth)](https://modrinth.com/plugin/battlebox1920)
[![Hangar](https://img.shields.io/badge/Hangar-BattleBox1920-blue)](https://hangar.papermc.io/Subham1920/BattleBox1920)
[![GitHub Issues](https://img.shields.io/github/issues/subham1920/BattleBox1920)](https://github.com/subham1920/BattleBox1920/issues)
[![bStats](https://img.shields.io/badge/bStats-35914-blue)](https://bstats.org/plugin/bukkit/BattleBox1920/35914)

An open-source, **Folia-safe** Paper/Purpur Minecraft minigame plugin recreating **MCC Island Battle Box** using pure vanilla visuals (no resource pack required), Adventure/MiniMessage formatting, and modern Paper APIs (`26.1`–`26.3`).

> **Found a bug or have a suggestion?** Please open an issue on **[GitHub Issues](https://github.com/subham1920/BattleBox1920/issues/new/choose)** using our Bug Report or Feature Suggestion templates so we can track and fix it quickly!

<p align="center">
  <a href="https://realisticnode.com">
    <img src="https://raw.githubusercontent.com/subham1920/BattleBox1920/main/assets/AFK_837x80_completo.webp" alt="RealisticNode Minecraft Hosting - 10% OFF with promo code AFK" width="837"/>
  </a>
</p>

> **Hosting Partner:** Launch your Minecraft server on **[RealisticNode](https://realisticnode.com)** and use code **`AFK`** for **10% OFF** *(partner link — supports BattleBox1920 at no extra cost to you)*.

## Screenshots

| Arena Selector GUI (`/bb play`) | Team Selector & Live Scoreboard |
| --- | --- |
| ![Arena Selector GUI](https://raw.githubusercontent.com/subham1920/BattleBox1920/main/assets/gallery/arena-selector.webp) | ![Team Selector GUI and Live Sidebar HUD](https://raw.githubusercontent.com/subham1920/BattleBox1920/main/assets/gallery/team-selector.webp) |

| Select Kit GUI (6 MCCI-Inspired Kits) | Gate Countdown & Cage Phase |
| --- | --- |
| ![Select Kit GUI with Distinct Custom Item Visuals](https://raw.githubusercontent.com/subham1920/BattleBox1920/main/assets/gallery/kit-selector.webp) | ![Pre-Round Team Cages and Gate Countdown](https://raw.githubusercontent.com/subham1920/BattleBox1920/main/assets/gallery/pre-round-gates.webp) |

| 3×3 Center Capture & Round Win Presentation |
| --- |
| ![3x3 Center Capture and Round Win Title](https://raw.githubusercontent.com/subham1920/BattleBox1920/main/assets/gallery/round-win-capture.webp) |

## Highlights in v1.1.0
- **Authentic MCC Island Combat & Rules:**
  - Fast-paced rounds with team-colored concrete or wool 3×3 center capture pits (with Pickaxe/Shears tool matching and instant `9/9` full-capture win or majority tie-break), Adventure-Flight spectators, `7/9` & `8/9` capture tension alerts, bow-hit HP ActionBars, and 10-second last-damager void/kill attribution.
  - MCC sprint hunger rules (`foodLevel = 20`, `saturation = 0.0f`, `rules.natural-regeneration: false`) keeping Golden Apples functional while preventing passive hunger healing.
  - Sword locked cleanly into hotbar **slot 0** (held active) and **64× team Concrete/Wool in the Off-Hand**, hidden nametags during `BLINDNESS`, and packet-hidden armor while `INVISIBILITY` is active.
- **27 Built-in Vanilla-Visual Custom Items & 6 Balanced Default Kits:**
  - Every **Spark**, **Instant Orb**, **Timed Orb**, and **Throwable TNT** has its own **unique vanilla `Material`** (both in inventory and thrown projectile visuals) with zero resource packs required:
    - **Sparks:** Speed, Regeneration, Invisibility (hides armor), Healing, Slowness, Weakness, Levitation, Absorption (`HONEYCOMB`).
    - **Instant Orbs:** Speed, Harming, Healing, Regeneration, Glowing, Cleansing, **Hovering** (`WIND_CHARGE`), **Poison** (`SPIDER_EYE`), **Blindness** (`INK_SAC`), **Slowness** (`CLAY_BALL`).
    - **Timed Orbs & Explosives:** Timed Harming, Quick Timed Blindness, Timed Blindness (`COAL`), Timed Poison (`SLIME_BALL`), Timed Hovering (`SHULKER_SHELL`), Timed Healing, Timed Regeneration, Timed Glowing (`GLOW_INK_SAC`), and non-griefing **Throwable TNT** (`TNT_BOMB` — blast damage + outward knockback with zero block destruction).
  - **6 One-Per-Team Default Kits (`kits.yml`):** `Tank`, `Sharpshooter`, `Scrapper`, `Flanker`, `Healer`, and `Gadgeteer`.
- **Easy Setup Wizard, World Import & Multi-Map Support:**
  - `/bb setup` Dashboard, Paper `26.1+` native Dialog settings forms, Chest GUIs for rounds/min-players/mode toggles, live particle previews, one-click **Save & Test**, and `[BattleBox]` lobby signs (`signs.yml`).
  - Supports **4-Team Round-Robin (`4x4`)** and **2-Team Standalone (`4v4`)** arenas — including **`RED vs BLUE`** and **`LIME vs YELLOW`** team pairs so you can run multiple maps in the same world.
  - Built-in `/bb import <worldFolder|archive.zip> [arenaId]` for async `.zip` map imports with `VoidChunkGenerator` and Bedrock `.mcworld` detection.
- **Disconnect Grace, Ending-Match Rejoin Protection & Storage:**
  - `rejoin` grace tokens preserve team, kit, and score across unexpected disconnects while automatically blocking late rejoins once the final round or match is ending, restoring saved `MULTI_ARENA` snapshots via `PendingSnapshotStore`.
  - Non-blocking SQLite (default), MySQL, MariaDB, and PostgreSQL storage (`HikariCP`), cached leaderboards, `/bb stats` GUI, customizable `messages.yml`, `scoreboard.yml`, `tab.yml`, PlaceholderAPI, bStats (`35914`), and `BattleBoxAPI`.

## Compatibility
- **Minecraft:** `26.1` – `26.3`
- **Servers:** Paper, Purpur, and Folia (`folia-supported: true`, zero NMS, zero `Bukkit.getScheduler()`)
- **Java:** Java 25
- **Optional Plugins:** PlaceholderAPI `2.11.6+`, AdvancedSlimePaper (`SLIME` reset strategy)

## Installation & Arena Setup

<p align="center">
  <a href="https://realisticnode.com">
    <img src="https://raw.githubusercontent.com/subham1920/BattleBox1920/main/assets/AFK.webp" alt="Rent a Paper/Purpur/Folia server on RealisticNode - Code AFK for 10% OFF" width="600"/>
  </a>
</p>

> **Setting up a new server?** Use promo code **`AFK`** at **[RealisticNode](https://realisticnode.com)** for **10% OFF** high-performance Paper, Purpur, and Folia hosting (Ryzen 9, NVMe SSD, DDoS protection).

1. Drop `BattleBox1920-1.1.0.jar` into `plugins/` and start your server (SQLite, `config.yml`, `kits.yml`, `messages.yml`, `scoreboard.yml`, `tab.yml`, and `plugins/BattleBox1920/worlds/` initialize automatically).
2. Run `/bb setup` to open the **Arenas Dashboard** Chest GUI:
   - Click **Create New Arena** to build inside the current world using the **Paper Native Dialog** form (ID, display name, mode, center material, timers), **or**
   - Drop a built world folder or Java Edition `.zip` archive into `plugins/BattleBox1920/worlds/<world>` (or the server root) and run `/bb import <worldFolder|archive.zip> [arenaId]` — or click **Import World** in `/bb setup` — to extract asynchronously and load with `VoidChunkGenerator` as a **Whole-World Arena** (manual Pos1/Pos2 bounds optional; `.mcworld` archives are detected with a direct [Chunker](https://chunker.app) conversion link).
3. Use the hotbar setup tools and Checklist GUI (`/bb setup`) to configure:
   - **Slot 0:** Arena Bounds (`Left=Pos1`, `Right=Pos2`) *(optional for whole-world arenas)*
   - **Slot 1:** 3×3 Capture Center (`Right-Click` center block, or `Shift+Right-Click` for manual corners)
   - **Slot 2:** Waiting Lobby (`Left-Click`) & Spectator Spawn (`Right-Click`)
   - **Slot 3:** Team Spawns (`Right-Click`, auto-detects colored floor wool/concrete including both `LIME_*` and `GREEN_*`; `Shift+Right-Click` cycles only the teams enabled for that arena's mode/pair)
   - **Slot 4:** Team Starting Gates (`Left=Pos1`, `Right=Pos2`)
   - **Slot 7 (Checklist GUI):** Edit **Rounds**, **Min Players**, and **Mode / Team Pair (`RED vs BLUE` / `LIME vs YELLOW` / `4-Team`)**, quick-teleport to spawns, or click **Save & Test**!
   - **Slot 8:** Save & Exit Setup (restores your survival inventory & gamemode).
4. Players join via `/bb play` (GUI), `/bb join`, right-clicking a bound `[BattleBox]` lobby sign (`[BattleBox]` on line 1, `<arenaId>` on line 2), or auto-join in `DEDICATED` mode.

## Commands
| Command | Description | Permission |
| --- | --- | --- |
| `/bb` / `/bb help [player\|admin\|setup\|all]` | Permission-aware clickable command guide | Everyone (`battlebox1920.play`) |
| `/bb play [4v4\|4x4]` / `/bb gui` | Open the Arena Selector & Quick Join GUI | `battlebox1920.play` |
| `/bb list` / `/bb arenas` | List arenas with live status and clickable join/edit actions | `battlebox1920.play` |
| `/bb join [arenaId\|random [4v4\|4x4]]` | Join a Battle Box match or auto-pick the fullest joinable arena | `battlebox1920.play` |
| `/bb leave` | Leave your current match permanently | `battlebox1920.play` |
| `/bb rejoin` | Reconnect to an interrupted active match within grace period | `battlebox1920.play` |
| `/bb kit` | Open the kit selector during `KIT_SELECTION` | `battlebox1920.play` |
| `/bb stats [player]` | Open the 27-slot Battle Box Stats GUI (or print console summary) | `battlebox1920.play` |
| `/bb top [points\|kills\|wins\|round_wins\|wool]` | View top-10 cached leaderboard | `battlebox1920.play` |
| `/bb setup [arenaId\|save\|exit]` | Open Setup Dashboard or edit/save an arena | `battlebox1920.admin` |
| `/bb import <worldFolder\|archive.zip> [arenaId]` | Import a map folder or `.zip` archive as a whole-world arena | `battlebox1920.admin` |
| `/bb edit <arenaId>` | Enter setup mode directly for an idle arena | `battlebox1920.admin` |
| `/bb enable <arenaId>` | Validate and enable an arena for play | `battlebox1920.admin` |
| `/bb disable <arenaId>` | Disable an arena and safely stop any active match | `battlebox1920.admin` |
| `/bb stop <arenaId>` | Safely abort a running match and restore players | `battlebox1920.admin` |
| `/bb forcestart [arenaId]` | Force-start your current waiting match or a named arena | `battlebox1920.admin` |
| `/bb giveitem <itemId> [amount]` | Give any custom Spark, Orb, Timed Orb, or TNT item for testing | `battlebox1920.admin` |
| `/bb reload` | Reload `config.yml`, `messages.yml`, `scoreboard.yml`, `tab.yml`, arenas, and `kits.yml` | `battlebox1920.admin` |

## Permissions
| Permission | Description | Default |
| --- | --- | --- |
| `battlebox1920.play` | Access player commands (`/bb help`, `play`, `join`, `leave`, `rejoin`, `list`, `kit`, `stats`, `top`) | Everyone (`true`) |
| `battlebox1920.admin` | Access arena management, world import, `forcestart`, `giveitem`, and `reload` | OP |

## PlaceholderAPI Placeholders (`%battlebox1920_<name>%`)
- **Player Stats (non-blocking cache):** `points`, `kills`, `deaths`, `match_wins`, `round_wins`, `wool_placed`, `favorite_kit`
- **Live Match State:** `arena`, `state`, `team`, `round`, `match_points`
- **Leaderboards (via `LeaderboardCache`):** `top_<metric>_<rank>_name` and `top_<metric>_<rank>_value` (e.g. `%battlebox1920_top_points_1_name%`; metrics: `points`, `kills`, `match_wins`, `round_wins`, `wool_placed`)

## Building from Source
Requires **Java 25**:
```bash
./gradlew clean build test
```
Output JAR: `build/libs/BattleBox1920-1.1.0.jar`

## Bugs, Suggestions & Contributing
- **Bug Reports & Feature Ideas:** Please open an issue on **[GitHub Issues](https://github.com/subham1920/BattleBox1920/issues/new/choose)** — whether you found a bug, have a kit/item suggestion, or want to request a new quality-of-life feature.
- **Documentation & License:**
  - [ARCHITECTURE.md](ARCHITECTURE.md)
  - [CONTRIBUTING.md](CONTRIBUTING.md)
  - [CHANGELOG.md](CHANGELOG.md)
  - [Project Structure](docs/project-structure.md)
  - [Internal API & Event Examples](docs/internal-api.md)
  - [External APIs](docs/external-apis.md)
  - Licensed under the [MIT License](LICENSE).
