# BattleBox1920

An open-source, Folia-safe Paper/Purpur Minecraft plugin recreating the MCC Island Battle Box minigame using vanilla-only visuals and modern Paper APIs.

## Compatibility
- **Minecraft Versions:** `26.1` – `26.3`
- **Platforms:** Paper, Purpur, and Folia (`folia-supported: true`, zero NMS, Folia-safe region/entity/async scheduling)
- **Java:** Java 25

## Features (Planned & Architecture)
- **Game Modes:** 4-team Round-Robin (`ROUND_ROBIN_4X4`) and standalone 4v4 (`STANDALONE_4V4`)
- **Server Modes:** Multi-arena (`MULTI_ARENA`) and dedicated (`DEDICATED`)
- **Vanilla Mechanics:** MCC Island Battle Box inspired kits, Sparks, Orbs, and Timed Orbs using vanilla items and Adventure/MiniMessage UI
- **Pluggable Persistence & Arena Reset:** Runtime-loaded HikariCP + SQLite/MySQL/MariaDB/PostgreSQL storage and `IN_PLACE` or optional `SLIME` arena resets

## Building
Requires **Java 25**:

```bash
./gradlew clean build test
```

The shaded plugin JAR will be output to `build/libs/BattleBox1920-0.1.0-SNAPSHOT.jar`.

For local server testing via `run-paper`:

```bash
./gradlew runServer
```

## Documentation
- [ARCHITECTURE.md](ARCHITECTURE.md)
- [Project Structure](docs/project-structure.md)
- [Internal API Contracts](docs/internal-api.md)
- [External APIs](docs/external-apis.md)

## License
[MIT](LICENSE)
