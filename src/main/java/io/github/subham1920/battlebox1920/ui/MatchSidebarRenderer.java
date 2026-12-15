package io.github.subham1920.battlebox1920.ui;

import io.github.subham1920.battlebox1920.config.ScoreboardConfig;
import io.github.subham1920.battlebox1920.core.PlatformSupport;
import io.github.subham1920.battlebox1920.game.MatchState;
import io.github.subham1920.battlebox1920.integration.OptionalPlaceholderApiBridge;
import io.github.subham1920.battlebox1920.setup.SetupMessages;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.ScoreboardManager;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Folia-safe live HUD renderer driven by {@link ScoreboardConfig} ({@code scoreboard.yml}):
 * <ul>
 *   <li>On Paper/Purpur: renders a flicker-free per-player sidebar using {@link Score#customName(Component)}
 *       and {@link NumberFormat#blank()}.</li>
 *   <li>On Folia: avoids unsupported {@code Bukkit.getScoreboardManager()} and renders the configurable
 *       {@code folia-actionbar} template.</li>
 * </ul>
 */
public final class MatchSidebarRenderer {

    private static final int MAX_LINES = 15;
    private static final String OBJECTIVE_NAME = "bb1920_hud";

    private record PlayerBoard(
            @NotNull Scoreboard scoreboard,
            @NotNull Objective objective
    ) {
    }

    private final Supplier<ScoreboardConfig> configSupplier;
    private final ConcurrentHashMap<UUID, PlayerBoard> boards = new ConcurrentHashMap<>();

    public MatchSidebarRenderer(@NotNull Supplier<ScoreboardConfig> configSupplier) {
        this.configSupplier = Objects.requireNonNull(configSupplier, "configSupplier");
    }

    public void render(
            @NotNull Player player,
            @NotNull MatchState state,
            @NotNull UiPlaceholderResolver.Context context
    ) {
        ScoreboardConfig cfg = configSupplier.get();
        if (!cfg.enabled()) {
            if (boards.containsKey(player.getUniqueId())) {
                clear(player);
            }
            return;
        }

        if (PlatformSupport.isFolia()) {
            String rawBar = UiPlaceholderResolver.apply(cfg.foliaActionBar(), context);
            rawBar = OptionalPlaceholderApiBridge.applyPlaceholders(player, rawBar);
            player.sendActionBar(SetupMessages.parse(rawBar));
            return;
        }

        ScoreboardManager manager = Bukkit.getScoreboardManager();
        if (manager == null) {
            return;
        }

        String rawTitle = UiPlaceholderResolver.apply(cfg.title(), context);
        rawTitle = OptionalPlaceholderApiBridge.applyPlaceholders(player, rawTitle);
        Component titleComponent = SetupMessages.parse(rawTitle);

        PlayerBoard board = boards.computeIfAbsent(player.getUniqueId(), ignored -> {
            Scoreboard sb = manager.getNewScoreboard();
            Objective obj = sb.registerNewObjective(
                    OBJECTIVE_NAME,
                    Criteria.DUMMY,
                    titleComponent
            );
            obj.setDisplaySlot(DisplaySlot.SIDEBAR);
            obj.numberFormat(NumberFormat.blank());
            return new PlayerBoard(sb, obj);
        });
        board.objective().displayName(titleComponent);

        List<String> templates = cfg.linesFor(state);
        int lineCount = Math.min(templates.size(), MAX_LINES);
        for (int i = 0; i < MAX_LINES; i++) {
            String entry = "bb_line_" + i;
            if (i < lineCount) {
                String resolved = UiPlaceholderResolver.apply(templates.get(i), context);
                resolved = OptionalPlaceholderApiBridge.applyPlaceholders(player, resolved);
                Component lineComponent = resolved.isEmpty() ? Component.empty() : SetupMessages.parse(resolved);
                Score score = board.objective().getScore(entry);
                score.numberFormat(NumberFormat.blank());
                score.customName(lineComponent);
                score.setScore(MAX_LINES - i);
            } else {
                board.scoreboard().resetScores(entry);
            }
        }

        if (player.getScoreboard() != board.scoreboard()) {
            player.setScoreboard(board.scoreboard());
        }
    }

    public void clearByUuid(@NotNull UUID playerId) {
        boards.remove(Objects.requireNonNull(playerId, "playerId"));
    }

    public void clearAll() {
        boards.clear();
    }

    public void clear(@NotNull Player player) {
        PlayerBoard removed = boards.remove(player.getUniqueId());
        if (PlatformSupport.isFolia()) {
            player.sendActionBar(Component.empty());
            return;
        }
        ScoreboardManager manager = Bukkit.getScoreboardManager();
        if (manager != null) {
            Scoreboard current = player.getScoreboard();
            if ((removed != null && current == removed.scoreboard())
                    || (current != null && current != manager.getMainScoreboard()
                    && current.getObjective(OBJECTIVE_NAME) != null)) {
                player.setScoreboard(manager.getMainScoreboard());
            }
        }
    }
}
