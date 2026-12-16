<p align="center">
  <img src="https://raw.githubusercontent.com/subham1920/BattleBox1920/main/assets/logo.png" alt="BattleBox1920 Logo" width="200"/>
</p>

# BattleBox1920

[![CI](https://img.shields.io/github/actions/workflow/status/subham1920/BattleBox1920/ci.yml?branch=main&label=CI)](.github/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)
[![Modrinth](https://img.shields.io/badge/Modrinth-battlebox1920-1bd96a?logo=modrinth)](https://modrinth.com/plugin/battlebox1920)
[![Hangar](https://img.shields.io/badge/Hangar-BattleBox1920-blue)](https://hangar.papermc.io/Subham1920/BattleBox1920)
[![GitHub Issues](https://img.shields.io/github/issues/subham1920/BattleBox1920)](https://github.com/subham1920/BattleBox1920/issues)
[![bStats](https://img.shields.io/badge/bStats-35914-blue)](https://bstats.org/plugin/bukkit/BattleBox1920/35914)

<p align="center">
  <a href="https://realisticnode.com">
    <img src="https://raw.githubusercontent.com/subham1920/BattleBox1920/main/assets/AFK.webp" alt="Rent a Minecraft Server on RealisticNode - 10% OFF with code AFK" width="720"/>
  </a>
</p>

## What is BattleBox1920?

**BattleBox1920** brings the fast-paced **MCC Island Battle Box** minigame right to your Minecraft server (**Paper, Purpur, and Folia `26.1`–`26.3`**) with **zero resource packs required**.

Each match pits **2 teams (`4v4`)** or **4 teams (`4x4` Round-Robin)** head-to-head across action-packed rounds:
1. **Pick a Team & Kit:** Before each round begins, choose one of **6 unique kits** — only one player per team can claim each kit!
2. **Wait for the Gates to Drop:** When the glass barriers open, rush the center pit or flank the enemy team.
3. **Capture the 3×3 Center or Fight:** Replace all **9 blocks** in the center pit with your team's wool or concrete (held ready in your off-hand!) for an instant round win, or hold the majority when the timer runs out.
4. **Stay in the Action:** Eliminated players smoothly switch to flying spectators with a quick-teleport compass until the next round starts.

---

## Cool Features & Custom Items

### 27 Unique Custom Items (No Resource Pack Needed!)
Every special item has its **own distinct vanilla item icon** (both in your inventory and while flying through the air!) so you can tell them apart at a glance during fast fights:

- **Sparks** *(Right-click for instant self-buffs, or Left-click hit enemies to debuff them)*
  - **Speed Spark:** Gives you a quick burst of Speed II to rush middle or chase foes.
  - **Regeneration & Healing Sparks:** Heal up mid-fight or regenerate health over time.
  - **Absorption Spark:** Grants bonus golden Absorption hearts before a push.
  - **Invisibility Spark:** Turns you **and your worn armor** completely invisible to enemies for a stealth flank.
  - **Slowness, Weakness & Levitation Sparks:** Hit an enemy directly to slow them down, weaken their hits, or launch them into the air.
- **Instant Orbs** *(Throw anywhere for an instant area splash)*
  - **Hovering Orb (`Wind Charge`):** Pops nearby players up into the air with Levitation — great for knocking defenders off the center or high ground!
  - **Poison, Slowness & Harming Orbs:** Splash enemies with Poison II, Slowness II, or instant magic damage.
  - **Blindness & Glowing Orbs:** Blind nearby foes (hiding player nametags while blinded!) or highlight them through walls.
  - **Healing, Regeneration, Speed & Cleansing Orbs:** Support your squad — burst heal, speed boost, or wipe away negative potion effects.
- **Timed Orbs & Throwable TNT** *(Land with an expanding ring and fuse countdown before detonating!)*
  - **Throwable TNT:** Sticks where it lands and blasts nearby enemies away with heavy damage and knockback — **without destroying any arena blocks**!
  - **Timed Poison, Timed Blindness, Quick Blindness, Timed Hovering, Timed Glowing, Timed Harming, Timed Healing & Timed Regen Orbs:** Area control tools with clear sound and particle telegraphs so both teams can play around the fuse!

### 6 Balanced Kits Out of the Box
- **Tank:** Iron Chestplate, Golden Apple, Absorption Spark, and Slowness Spark.
- **Sharpshooter:** Power I Bow, Arrows, 2× Hovering Orbs, and a Quick Blindness Orb.
- **Scrapper:** Multishot + Quick Charge Crossbow, Timed Poison Orb, and Golden Apple.
- **Flanker:** Bow, 2× Speed Sparks, 2× Invisibility Sparks, and 2× Throwable TNT.
- **Healer:** Bow, 2× Healing Orbs, 2× Regeneration Orbs, and a Cleansing Orb.
- **Gadgeteer:** Bow, 3× Cobwebs, Timed Poison Orb, Hovering Orb, and Timed Harming Orb.
- Plus your **Sword is always kept ready in Slot 1**, your **Pickaxe/Shears in Slot 2**, and **64× team Concrete/Wool in your Off-Hand**!

### Made for Effortless Server Setup
- **In-Game Setup Wizard (`/bb setup`):** Clickable Chest GUIs, setup hotbar tools with live particle previews, adjustable **Rounds** & **Minimum Players**, one-click **Save & Test**, and `[BattleBox]` join signs.
- **Multiple Maps in One World:** Supports 4-team `4x4` matches as well as **`Red vs Blue`** and **`Lime vs Yellow`** `4v4` team pairs cleanly.
- **One-Command Map Import (`/bb import`):** Drop a world folder or `.zip` map and import it asynchronously into a void world.
- **Complete Polish:** Live BossBars, customizable Scoreboards (`scoreboard.yml`), Tablist (`tab.yml`), Messages (`messages.yml`), Player Stats GUI (`/bb stats`), Leaderboards (`/bb top`), SQLite/MySQL/MariaDB/PostgreSQL support, PlaceholderAPI, MCC-authentic sprint hunger (Golden Apples heal normally!), and smart disconnect rejoin protection so players never get stuck with match items when a match finishes.

---

## Screenshots

| Arena Selector GUI (`/bb play`) | Team Selector & Live Scoreboard |
| --- | --- |
| ![Arena Selector GUI](https://raw.githubusercontent.com/subham1920/BattleBox1920/main/assets/gallery/arena-selector.webp) | ![Team Selector GUI and Live Sidebar HUD](https://raw.githubusercontent.com/subham1920/BattleBox1920/main/assets/gallery/team-selector.webp) |

| Select Kit GUI (6 MCCI Kits) | Gate Countdown & Cage Phase |
| --- | --- |
| ![Select Kit GUI with Distinct Custom Item Visuals](https://raw.githubusercontent.com/subham1920/BattleBox1920/main/assets/gallery/kit-selector.webp) | ![Pre-Round Team Cages and Gate Countdown](https://raw.githubusercontent.com/subham1920/BattleBox1920/main/assets/gallery/pre-round-gates.webp) |

| 3×3 Center Capture & Round Win |
| --- |
| ![3x3 Center Capture and Round Win Title](https://raw.githubusercontent.com/subham1920/BattleBox1920/main/assets/gallery/round-win-capture.webp) |

---

## Quick Setup Guide
1. Drop `BattleBox1920-1.1.0.jar` into your `plugins/` folder and start your Paper, Purpur, or Folia server (**Java 25** required).
2. Run `/bb setup` to create an arena (or `/bb import <worldFolder|archive.zip> [arenaId]` to import a pre-built map).
3. Use the hotbar setup tools to mark Arena Bounds, the 3×3 Center Pit, Lobby/Spectator spawns, Team Spawns, and Starting Gates.
4. Open the Checklist item (Slot 8) to adjust **Rounds**, **Min Players**, or **Mode / Team Colors**, then click **Save & Test** to jump straight into a test match!

---

## Commands & Permissions

### Player Commands (`battlebox1920.play` — enabled by default)
| Command | What It Does |
| --- | --- |
| `/bb` or `/bb help [player\|admin\|setup\|all]` | Opens interactive clickable command help |
| `/bb play [4v4\|4x4]` / `/bb gui` | Opens the Arena Selector GUI |
| `/bb list` / `/bb arenas` | Lists all arenas with live status and clickable join buttons |
| `/bb join [arenaId\|random [4v4\|4x4]]` | Joins a specific arena or auto-picks the best waiting match |
| `/bb leave` | Leaves your current match |
| `/bb rejoin` | Rejoins an active match if you disconnected within the grace period |
| `/bb kit` | Opens the Kit Selector menu during kit selection |
| `/bb stats [player]` | Opens your (or another player's) Battle Box stats menu |
| `/bb top [points\|kills\|wins\|round_wins\|wool]` | Shows the top-10 leaderboard |

### Admin Commands (`battlebox1920.admin` — OP by default)
| Command | What It Does |
| --- | --- |
| `/bb setup [arenaId\|save\|exit]` | Opens the Setup Dashboard or manages an arena setup session |
| `/bb import <worldFolder\|archive.zip> [arenaId]` | Imports a Java world folder or `.zip` map as an arena |
| `/bb edit <arenaId>` | Jumps straight into setup mode for an arena |
| `/bb enable <arenaId>` / `/bb disable <arenaId>` | Enables or disables an arena for players |
| `/bb stop <arenaId>` | Safely ends a running match and restores players |
| `/bb forcestart [arenaId]` | Starts the waiting countdown immediately |
| `/bb giveitem <itemId> [amount]` | Gives any Spark, Orb, Timed Orb, or Throwable TNT for testing |
| `/bb reload` | Reloads configs, messages, scoreboards, tablist, kits, and arenas |

---

<p align="center">
  <a href="https://realisticnode.com">
    <img src="https://raw.githubusercontent.com/subham1920/BattleBox1920/main/assets/AFK_837x80_completo.webp" alt="RealisticNode Minecraft Hosting - 10% OFF with promo code AFK" width="837"/>
  </a>
</p>

## Building, Docs & Support
- **Found a bug or have a suggestion?** Please open an issue on **[GitHub Issues](https://github.com/subham1920/BattleBox1920/issues/new/choose)** — whether you spotted a bug, have an item/kit idea, or want a new feature!
- **PlaceholderAPI (`%battlebox1920_<name>%`):** Supports `points`, `kills`, `deaths`, `match_wins`, `round_wins`, `wool_placed`, `favorite_kit`, `arena`, `state`, `team`, `round`, `match_points`, and `top_<metric>_<rank>_name/value`.
- **Building from Source (Java 25):** `./gradlew clean build test` → `build/libs/BattleBox1920-1.1.0.jar`.
- **Developer Docs:** [ARCHITECTURE.md](ARCHITECTURE.md) · [CONTRIBUTING.md](CONTRIBUTING.md) · [CHANGELOG.md](CHANGELOG.md) · [Project Structure](docs/project-structure.md) · [Internal API](docs/internal-api.md) · [External APIs](docs/external-apis.md) · [MIT License](LICENSE).
