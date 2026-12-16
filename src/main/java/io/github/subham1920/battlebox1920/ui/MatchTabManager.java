package io.github.subham1920.battlebox1920.ui;

import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.github.subham1920.battlebox1920.config.ServerMode;
import io.github.subham1920.battlebox1920.config.TabConfig;
import io.github.subham1920.battlebox1920.core.PlatformSupport;
import io.github.subham1920.battlebox1920.game.MatchState;
import io.github.subham1920.battlebox1920.integration.OptionalPlaceholderApiBridge;
import io.github.subham1920.battlebox1920.setup.SetupMessages;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.ScoreboardManager;
import org.bukkit.scoreboard.Team;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Manages Adventure player list headers/footers, custom tab formats, and Paper/Purpur
 * team sorting + above-head nametag prefixes configured via {@code tab.yml}.
 */
public final class MatchTabManager {

    private static final String LOBBY_TEAM_NAME = "00_lobby";
    private static final String SPEC_TEAM_NAME = "99_spec";

    public record ParticipantTabEntry(
            @NotNull String playerName,
            @Nullable TeamColor team,
            boolean spectating
    ) {
    }

    private final Supplier<TabConfig> configSupplier;
    private final Set<UUID> activeTabPlayers = ConcurrentHashMap.newKeySet();

    public MatchTabManager(@NotNull Supplier<TabConfig> configSupplier) {
        this.configSupplier = Objects.requireNonNull(configSupplier, "configSupplier");
    }

    /**
     * Renders tab header, footer, player list name, and Paper/Purpur team sorting entries.
     * Must be invoked on {@code player}'s owning entity thread.
     */
    public void render(
            @NotNull Player player,
            @NotNull MatchState state,
            boolean spectating,
            @NotNull UiPlaceholderResolver.Context context,
            @NotNull List<ParticipantTabEntry> participants
    ) {
        TabConfig cfg = configSupplier.get();
        if (!cfg.enabled()) {
            if (activeTabPlayers.remove(player.getUniqueId())) {
                resetTabVisuals(player);
            }
            return;
        }

        activeTabPlayers.add(player.getUniqueId());

        Component header = joinLines(player, cfg.header(), context);
        Component footer = joinLines(player, cfg.footer(), context);
        player.sendPlayerListHeaderAndFooter(header, footer);

        String listFormat;
        if (state == MatchState.WAITING || state == MatchState.STARTING) {
            listFormat = cfg.lobbyFormat();
        } else if (spectating) {
            listFormat = cfg.spectatorFormat();
        } else {
            listFormat = cfg.playerFormat();
        }
        player.playerListName(parseLine(player, listFormat, context));

        boolean viewerBlinded = hasBlindness(player);
        if (!PlatformSupport.isFolia()) {
            if (cfg.sortByTeam() || cfg.teamNametagPrefixes()) {
                syncScoreboardTeams(player.getScoreboard(), participants, cfg.teamNametagPrefixes(), viewerBlinded);
            } else {
                applyNametagVisibility(player.getScoreboard(), viewerBlinded);
            }
        }
    }

    public boolean isTracked(@NotNull UUID playerId) {
        return activeTabPlayers.contains(Objects.requireNonNull(playerId, "playerId"));
    }

    public void clearByUuid(@NotNull UUID playerId) {
        activeTabPlayers.remove(Objects.requireNonNull(playerId, "playerId"));
    }

    public void clearAll() {
        activeTabPlayers.clear();
    }

    /**
     * Clears custom header/footer, list name, and team entries when leaving a match.
     * Must be invoked on {@code player}'s owning entity thread.
     */
    public void clear(@NotNull Player player, @NotNull ServerMode serverMode) {
        clear(player, serverMode, false);
    }

    /**
     * Clears custom header/footer, list name, and team entries when leaving a match.
     * Must be invoked on {@code player}'s owning entity thread.
     */
    public void clear(@NotNull Player player, @NotNull ServerMode serverMode, boolean forceTracked) {
        boolean wasTracked = activeTabPlayers.remove(player.getUniqueId()) || forceTracked;
        if (!wasTracked && !configSupplier.get().enabled()) {
            return;
        }
        if (serverMode == ServerMode.MULTI_ARENA || wasTracked) {
            resetTabVisuals(player);
        }
    }

    private static void resetTabVisuals(@NotNull Player player) {
        player.sendPlayerListHeaderAndFooter(Component.empty(), Component.empty());
        player.playerListName(null);
        if (!PlatformSupport.isFolia()) {
            Scoreboard sb = player.getScoreboard();
            removeEntryFromTeams(sb, player.getName());
        }
    }

    private static @NotNull Component joinLines(
            @NotNull Player player,
            @NotNull List<String> rawLines,
            @NotNull UiPlaceholderResolver.Context context
    ) {
        if (rawLines.isEmpty()) {
            return Component.empty();
        }
        List<Component> parsed = rawLines.stream()
                .map(line -> parseLine(player, line, context))
                .toList();
        return Component.join(JoinConfiguration.newlines(), parsed);
    }

    private static @NotNull Component parseLine(
            @NotNull Player player,
            @NotNull String template,
            @NotNull UiPlaceholderResolver.Context context
    ) {
        String resolved = UiPlaceholderResolver.apply(template, context);
        resolved = OptionalPlaceholderApiBridge.applyPlaceholders(player, resolved);
        return SetupMessages.parse(resolved);
    }

    public static boolean hasBlindness(@NotNull Player player) {
        for (PotionEffect effect : player.getActivePotionEffects()) {
            if (effect != null && effect.getType() != null
                    && "blindness".equals(effect.getType().getKey().getKey())) {
                return true;
            }
        }
        return false;
    }

    public static @NotNull Team.OptionStatus resolveNametagVisibility(boolean viewerBlinded, boolean isSpectatorTeam) {
        return (isSpectatorTeam || viewerBlinded) ? Team.OptionStatus.NEVER : Team.OptionStatus.ALWAYS;
    }

    public static void applyNametagVisibility(@Nullable Scoreboard scoreboard, boolean viewerBlinded) {
        if (scoreboard == null) {
            return;
        }
        ScoreboardManager manager = Bukkit.getScoreboardManager();
        if (manager != null && scoreboard == manager.getMainScoreboard()) {
            return;
        }
        Team.OptionStatus nonSpecStatus = resolveNametagVisibility(viewerBlinded, false);
        for (TeamColor color : TeamColor.values()) {
            Team sbTeam = scoreboard.getTeam(teamSortName(color));
            if (sbTeam != null) {
                sbTeam.setOption(Team.Option.NAME_TAG_VISIBILITY, nonSpecStatus);
            }
        }
        Team lobbyTeam = scoreboard.getTeam(LOBBY_TEAM_NAME);
        if (lobbyTeam != null) {
            lobbyTeam.setOption(Team.Option.NAME_TAG_VISIBILITY, nonSpecStatus);
        }
        Team specTeam = scoreboard.getTeam(SPEC_TEAM_NAME);
        if (specTeam != null) {
            specTeam.setOption(Team.Option.NAME_TAG_VISIBILITY, resolveNametagVisibility(viewerBlinded, true));
        }
    }

    private static void syncScoreboardTeams(
            @Nullable Scoreboard scoreboard,
            @NotNull List<ParticipantTabEntry> participants,
            boolean withPrefixes,
            boolean viewerBlinded
    ) {
        if (scoreboard == null) {
            return;
        }
        Team.OptionStatus nonSpecStatus = resolveNametagVisibility(viewerBlinded, false);
        for (TeamColor color : TeamColor.values()) {
            String teamName = teamSortName(color);
            Team sbTeam = scoreboard.getTeam(teamName);
            if (sbTeam == null) {
                sbTeam = scoreboard.registerNewTeam(teamName);
            }
            sbTeam.color(color.textColor());
            sbTeam.setAllowFriendlyFire(false);
            sbTeam.setOption(Team.Option.NAME_TAG_VISIBILITY, nonSpecStatus);
            if (withPrefixes) {
                String mmColor = UiPlaceholderResolver.miniMessageTeamColor(color);
                String shortCode = UiPlaceholderResolver.teamShortCode(color);
                sbTeam.prefix(SetupMessages.parse("<" + mmColor + "><bold>[" + shortCode + "]</bold></" + mmColor + "> "));
            } else {
                sbTeam.prefix(Component.empty());
            }
        }

        Team lobbyTeam = scoreboard.getTeam(LOBBY_TEAM_NAME);
        if (lobbyTeam == null) {
            lobbyTeam = scoreboard.registerNewTeam(LOBBY_TEAM_NAME);
        }
        lobbyTeam.color(NamedTextColor.GRAY);
        lobbyTeam.setOption(Team.Option.NAME_TAG_VISIBILITY, nonSpecStatus);
        lobbyTeam.prefix(withPrefixes ? SetupMessages.parse("<gray>[LOBBY]</gray> ") : Component.empty());

        Team specTeam = scoreboard.getTeam(SPEC_TEAM_NAME);
        if (specTeam == null) {
            specTeam = scoreboard.registerNewTeam(SPEC_TEAM_NAME);
        }
        specTeam.color(NamedTextColor.GRAY);
        specTeam.setOption(Team.Option.NAME_TAG_VISIBILITY, resolveNametagVisibility(viewerBlinded, true));
        specTeam.prefix(withPrefixes ? SetupMessages.parse("<gray>[SPEC]</gray> ") : Component.empty());

        for (ParticipantTabEntry entry : participants) {
            String targetTeamName = entry.spectating()
                    ? SPEC_TEAM_NAME
                    : (entry.team() != null ? teamSortName(entry.team()) : LOBBY_TEAM_NAME);
            Team targetTeam = scoreboard.getTeam(targetTeamName);
            if (targetTeam != null && !targetTeam.hasEntry(entry.playerName())) {
                targetTeam.addEntry(entry.playerName());
            }
        }
    }

    private static void removeEntryFromTeams(@Nullable Scoreboard scoreboard, @NotNull String entryName) {
        if (scoreboard == null) {
            return;
        }
        for (TeamColor color : TeamColor.values()) {
            Team team = scoreboard.getTeam(teamSortName(color));
            if (team != null && team.hasEntry(entryName)) {
                team.removeEntry(entryName);
            }
        }
        Team lobbyTeam = scoreboard.getTeam(LOBBY_TEAM_NAME);
        if (lobbyTeam != null && lobbyTeam.hasEntry(entryName)) {
            lobbyTeam.removeEntry(entryName);
        }
        Team specTeam = scoreboard.getTeam(SPEC_TEAM_NAME);
        if (specTeam != null && specTeam.hasEntry(entryName)) {
            specTeam.removeEntry(entryName);
        }
    }

    public static @NotNull String teamSortName(@NotNull TeamColor color) {
        return switch (color) {
            case RED -> "01_red";
            case BLUE -> "02_blue";
            case LIME -> "03_lime";
            case YELLOW -> "04_yellow";
        };
    }
}
