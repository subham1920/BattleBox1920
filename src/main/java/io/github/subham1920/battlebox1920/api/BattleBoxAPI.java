package io.github.subham1920.battlebox1920.api;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.reset.ArenaResetStrategy;
import io.github.subham1920.battlebox1920.game.BattleBoxMatch;
import io.github.subham1920.battlebox1920.item.CustomItemDefinition;
import io.github.subham1920.battlebox1920.kit.KitDefinition;
import io.github.subham1920.battlebox1920.storage.LeaderboardCache;
import io.github.subham1920.battlebox1920.storage.StatsRepository;
import org.jetbrains.annotations.NotNull;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

/**
 * Public developer API for querying BattleBox1920 state and registering extensions.
 */
public interface BattleBoxAPI {

    @NotNull Optional<ArenaDefinition> getArena(@NotNull String id);

    @NotNull Collection<ArenaDefinition> getArenas();

    @NotNull Optional<BattleBoxMatch> getPlayerMatch(@NotNull UUID playerId);

    @NotNull StatsRepository getStatsRepository();

    @NotNull LeaderboardCache getLeaderboardCache();

    @NotNull Optional<KitDefinition> getKit(@NotNull String id);

    void registerCustomItem(@NotNull CustomItemDefinition definition);

    void registerArenaResetStrategy(@NotNull String name, @NotNull ArenaResetStrategy strategy);

    @NotNull Optional<ArenaResetStrategy> getArenaResetStrategy(@NotNull String name);
}
