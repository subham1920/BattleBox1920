# Contributing to BattleBox1920

Thank you for helping improve **BattleBox1920**!

## Reporting Bugs & Suggesting Features
- Found a bug, console error, or gameplay issue? Open a **[Bug Report](https://github.com/subham1920/BattleBox1920/issues/new?template=bug_report.yml)**.
- Have an idea for a new kit, MCCI item, setup tool, or UX enhancement? Submit a **[Feature Suggestion](https://github.com/subham1920/BattleBox1920/issues/new?template=feature_suggestion.yml)**.

## Development Prerequisites
- **Java 25** (Temurin / OpenJDK 25)
- **Git**

## Local Build & Verification
```bash
./gradlew clean build test
```

For quick local server testing:
```bash
./gradlew runServer
```

## Engineering Contract
All contributions must strictly follow [ARCHITECTURE.md](ARCHITECTURE.md):
1. **Zero NMS:** Use Paper API (`26.1+`) only.
2. **Folia-Safe Threading:** Never call `Bukkit.getScheduler()` or `Entity#teleport()`. Use `FoliaScheduler` and `Entity#teleportAsync()`.
3. **Adventure / MiniMessage Only:** Never use legacy `§` color codes or `ChatColor`.
4. **Vanilla-Only Visuals:** Do not require resource packs or custom entity models.
5. **Stable Item APIs:** Use `ItemMeta` + `PersistentDataContainer` instead of version-fragile `DataComponentTypes`.
6. **Tests & Documentation:** Include JUnit 5 tests for new domain logic and update `docs/` when adding public APIs or configuration options.

## Pull Request Checklist
- [ ] `./gradlew clean build test` passes with zero errors or skipped assertions.
- [ ] New public APIs or config keys are documented in `docs/`.
- [ ] Commits follow Conventional Commits (`feat(...)`, `fix(...)`, `chore(...)`, `docs(...)`).
