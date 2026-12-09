<p align="center">
  <img src="https://raw.githubusercontent.com/subham1920/BattleBox1920/main/assets/logo.png" alt="BattleBox1920 Logo" width="220"/>
</p>

# BattleBox1920

[![CI](https://img.shields.io/github/actions/workflow/status/subham1920/BattleBox1920/ci.yml?branch=main&label=CI)](.github/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)
[![Modrinth](https://img.shields.io/badge/Modrinth-battlebox1920-1bd96a?logo=modrinth)](https://modrinth.com/plugin/battlebox1920)
[![Hangar](https://img.shields.io/badge/Hangar-BattleBox1920-blue)](https://hangar.papermc.io/Subham1920/BattleBox1920)
[![bStats](https://img.shields.io/badge/bStats-35914-blue)](https://bstats.org/plugin/bukkit/BattleBox1920/35914)

An open-source, **Folia-safe** Paper/Purpur Minecraft minigame plugin recreating **MCC Island Battle Box** using vanilla-only visuals, Adventure/MiniMessage formatting, and modern Paper APIs.

<p align="center">
  <a href="https://realisticnode.com">
    <img src="https://raw.githubusercontent.com/subham1920/BattleBox1920/main/assets/AFK_837x80_completo.webp" alt="RealisticNode Minecraft Hosting - 10% OFF with promo code AFK" width="837"/>
  </a>
</p>

> **Hosting Partner:** Launch your Minecraft server on **[RealisticNode](https://realisticnode.com)** and use code **`AFK`** for **10% OFF** *(partner link — supports BattleBox1920 at no extra cost to you)*.

## Compatibility
- **Minecraft:** `26.1` – `26.3`
- **Servers:** Paper, Purpur, and Folia (`folia-supported: true`, zero NMS, zero `BukkitScheduler`)
- **Java:** Java 25
- **Optional Plugins:** PlaceholderAPI `2.11.6+`, AdvancedSlimePaper (`SLIME` reset strategy)

## Installation & Arena Setup

<p align="center">
  <a href="https://realisticnode.com">
    <img src="https://raw.githubusercontent.com/subham1920/BattleBox1920/main/assets/AFK.webp" alt="Rent a Paper/Purpur/Folia server on RealisticNode - Code AFK for 10% OFF" width="600"/>
  </a>
</p>

> **Setting up a new server?** Use promo code **`AFK`** at **[RealisticNode](https://realisticnode.com)** for **10% OFF** high-performance Paper, Purpur, and Folia hosting (Ryzen 9, NVMe SSD, DDoS protection).

1. Drop `BattleBox1920-<version>.jar` into `plugins/` and start your server (SQLite + `kits.yml` + `config.yml` initialize automatically, along with `plugins/BattleBox1920/worlds/` for importing pre-built maps).
2. Run `/bb setup` to open the **Arenas Dashboard** Chest GUI:
   - Click **Create New Arena** to build inside the current world using the **Paper 26.1 Native Dialog** form (ID, display name, mode, center material, timers), **or**
   - Drop a built world folder or Java Edition `.zip` archive into `plugins/BattleBox1920/worlds/<world>` (or place it in the server root) and run `/bb import <worldFolder|archive.zip> [arenaId]` — or click **Import World** in `/bb setup` — to extract asynchronously, copy/load it with a void generator (`VoidChunkGenerator`) as a **Whole-World Arena** where manual Pos1/Pos2 bounds are optional. *(Bedrock `.mcworld` archives are automatically detected with a clickable link to convert via [Chunker](https://chunker.app) into a Java `26.1+` `.zip` first.)*
3. Use the PDC hotbar tools and live particle previews to set:
   - **Slot 0:** Arena Bounds (`Left=Pos1`, `Right=Pos2`) *(optional for whole-world imported arenas)*
   - **Slot 1:** 3×3 Capture Center (`Right-Click` center block, or `Shift+Right-Click` for manual corners)
   - **Slot 2:** Waiting Lobby (`Left-Click`) & Spectator Spawn (`Right-Click`)
   - **Slot 3:** Team Spawns (`Right-Click`, auto-detects colored floor blocks; `Shift+Right-Click` cycles `RED → BLUE → LIME → YELLOW`)
   - **Slot 4:** Team Starting Gates (`Left=Pos1`, `Right=Pos2`)
   - **Slot 7:** Checklist & Quick-Teleport GUI / Enable toggle
   - **Slot 8:** Save & Exit Setup (restores your inventory & gamemode)
4. Valid arenas show a **Save & Test** button in the checklist GUI to save, enable, exit setup, join, and launch a solo test match immediately.
5. Players join via `/bb play` (GUI), `/bb join`, right-clicking a bound `[BattleBox]` lobby sign, or auto-join in `DEDICATED` mode, and can return after disconnects via `/bb rejoin` within `rejoin.grace-seconds`.

## Configuration Files
- `config.yml`: Server mode (`MULTI_ARENA` / `DEDICATED`), storage backend, game rules, `rejoin` grace settings, and `update-checker.enabled`.
- `messages.yml`: Customizable MiniMessage chat/title/ActionBar templates with automatic missing-key merging on reload.
- `kits.yml`: Base loadout and customizable Battle Box kits.
- `scoreboard.yml`: Toggleable (`enabled: true`) per-phase sidebar & Folia `ActionBar` MiniMessage templates (with built-in + optional PlaceholderAPI placeholders).
- `tab.yml`: Toggleable (`enabled: true`) Tab header/footer, list formats, team sorting (`01_red`..`99_spec`), and nametag prefixes.
- `signs.yml`: Persisted lobby join sign locations bound by placing `[BattleBox]` on line 1 and `<arenaId>` on line 2.

## Spectators
Eliminated players enter **Adventure-Flight Spectator** mode (`GameMode.ADVENTURE` with flight, invulnerability, hidden from alive players) so right-clicking the Spectator Teleporter Compass (slot 0) and Leave Match Bed (slot 8) works reliably across Paper, Purpur, and Folia.

## Commands
| Command | Description | Permission |
| --- | --- | --- |
| `/bb play [4v4\|4x4]` / `/bb gui` | Open the Arena Selector & Quick Join GUI (optionally filtered by mode) | Everyone |
| `/bb list` / `/bb arenas` | List Battle Box arenas with live status and clickable join/edit actions | Everyone |
| `/bb join [arenaId\|random [4v4\|4x4]]` | Join a Battle Box match or auto-pick the fullest joinable arena | `battlebox1920.play` |
| `/bb leave` | Leave your current match permanently | `battlebox1920.play` |
| `/bb rejoin` | Reconnect to an interrupted match within the grace period | `battlebox1920.play` |
| `/bb kit` | Open the kit selector during `KIT_SELECTION` | `battlebox1920.play` |
| `/bb stats [player]` | Open the Battle Box Stats GUI (or print summary from console) | `battlebox1920.play` |
| `/bb top [points\|kills\|wins\|round_wins\|wool]` | View top-10 cached leaderboard | `battlebox1920.play` |
| `/bb setup [arenaId\|save\|exit]` | Open Setup Dashboard or edit an idle arena | `battlebox1920.admin` |
| `/bb import <worldFolder\|archive.zip> [arenaId]` | Import a map folder or `.zip` archive as a whole-world arena and enter setup | `battlebox1920.admin` |
| `/bb edit <arenaId>` | Shortcut to enter setup mode for an idle arena | `battlebox1920.admin` |
| `/bb enable <arenaId>` | Validate and enable an arena for play | `battlebox1920.admin` |
| `/bb disable <arenaId>` | Disable an arena and safely stop any active match | `battlebox1920.admin` |
| `/bb stop <arenaId>` | Safely abort a running match and restore players | `battlebox1920.admin` |
| `/bb forcestart` | Force-start current waiting match | `battlebox1920.admin` |
| `/bb giveitem <itemId> [amount]` | Give a Spark, Orb, or Timed Orb for testing | `battlebox1920.admin` |
| `/bb reload` | Reload `config.yml`, `messages.yml`, `scoreboard.yml`, `tab.yml`, arenas, and `kits.yml` | `battlebox1920.admin` |

## Permissions
| Permission | Description | Default |
| --- | --- | --- |
| `battlebox1920.play` | Access player commands (`/bb play`, `/bb join`, `/bb leave`, `/bb rejoin`, `/bb list`, `/bb kit`, `/bb stats`, `/bb top`) | Everyone (`true`) |
| `battlebox1920.admin` | Access arena management (`/bb setup`, `/bb import`, `/bb edit`, `/bb enable`, `/bb disable`, `/bb stop`), `/bb forcestart`, `/bb giveitem`, and `/bb reload` | OP |

## PlaceholderAPI Placeholders (`%battlebox1920_<name>%`)
- **Player Stats (non-blocking cache):** `points`, `kills`, `deaths`, `match_wins`, `round_wins`, `wool_placed`, `favorite_kit`
- **Live Match State:** `arena`, `state`, `team`, `round`, `match_points`
- **Leaderboards (via `LeaderboardCache`):** `top_<metric>_<rank>_name` and `top_<metric>_<rank>_value` (e.g. `%battlebox1920_top_points_1_name%`; metrics: `points`, `kills`, `match_wins`, `round_wins`, `wool_placed`)

## Building from Source
Requires **Java 25**:
```bash
./gradlew clean build test
```
Output JAR: `build/libs/BattleBox1920-1.0.0.jar`

## Documentation & License
- [ARCHITECTURE.md](ARCHITECTURE.md)
- [CONTRIBUTING.md](CONTRIBUTING.md)
- [CHANGELOG.md](CHANGELOG.md)
- [Project Structure](docs/project-structure.md)
- [Internal API & Event Examples](docs/internal-api.md)
- [External APIs](docs/external-apis.md)
- Licensed under the [MIT License](LICENSE).
