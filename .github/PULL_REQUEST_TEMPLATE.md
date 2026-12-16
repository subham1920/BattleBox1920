## Summary
<!-- Describe what this PR changes or fixes, and link any related issue (#...). -->

## Engineering Checklist
- [ ] Follows `ARCHITECTURE.md` (zero NMS, zero `Bukkit.getScheduler()`, `Entity#teleportAsync`, MiniMessage only, vanilla-only visuals).
- [ ] Added or updated JUnit 5 tests for changed logic.
- [ ] Ran `./gradlew clean build test` cleanly with zero failures or skipped assertions.
- [ ] Updated `README.md` or `docs/` if commands, config keys, or public APIs changed.
