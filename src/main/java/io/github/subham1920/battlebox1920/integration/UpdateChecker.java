package io.github.subham1920.battlebox1920.integration;

import io.github.subham1920.battlebox1920.command.BattleBoxCommand;
import io.github.subham1920.battlebox1920.config.BattleBoxConfig;
import io.github.subham1920.battlebox1920.config.MessageManager;
import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Non-blocking Modrinth update checker querying {@code /v2/project/battlebox1920/version}
 * asynchronously at startup and notifying administrators on join when an update is available.
 */
public final class UpdateChecker implements Listener {

    public static final String MODRINTH_VERSIONS_API = "https://api.modrinth.com/v2/project/battlebox1920/version";
    public static final String MODRINTH_PROJECT_URL = "https://modrinth.com/plugin/battlebox1920";

    private static final Pattern VERSION_NUMBER_PATTERN = Pattern.compile("\"version_number\"\\s*:\\s*\"([^\"]+)\"");

    private final String currentVersion;
    private final FoliaScheduler scheduler;
    private final Supplier<BattleBoxConfig> configSupplier;
    private final Logger logger;

    private volatile @Nullable String latestAvailableVersion;

    public UpdateChecker(
            @NotNull String currentVersion,
            @NotNull FoliaScheduler scheduler,
            @NotNull Supplier<BattleBoxConfig> configSupplier,
            @NotNull Logger logger
    ) {
        this.currentVersion = Objects.requireNonNull(currentVersion, "currentVersion");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.configSupplier = Objects.requireNonNull(configSupplier, "configSupplier");
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    /**
     * Launches an asynchronous, non-blocking check with a 5-second timeout. Safe on offline servers.
     */
    public void checkAsync() {
        if (!configSupplier.get().updateCheckerEnabled()) {
            return;
        }
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        HttpRequest request = HttpRequest.newBuilder(URI.create(MODRINTH_VERSIONS_API))
                .timeout(Duration.ofSeconds(5))
                .header("User-Agent", "subham1920/BattleBox1920/" + currentVersion)
                .GET()
                .build();

        CompletableFuture<HttpResponse<String>> future = client.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        future.thenAccept(response -> {
            if (response.statusCode() != 200 || response.body() == null) {
                return;
            }
            String newest = findNewestVersion(response.body());
            if (newest != null && compareVersions(currentVersion, newest) < 0) {
                this.latestAvailableVersion = newest;
                logger.info("A new BattleBox1920 version (v" + newest + ") is available! Current: v"
                        + currentVersion + " — Download: " + MODRINTH_PROJECT_URL);
            }
        }).exceptionally(ex -> {
            logger.fine("Modrinth update check skipped: " + ex.getMessage());
            return null;
        });
    }

    @EventHandler
    public void onPlayerJoin(@NotNull PlayerJoinEvent event) {
        String latest = latestAvailableVersion;
        if (latest == null || !configSupplier.get().updateCheckerEnabled()) {
            return;
        }
        Player player = event.getPlayer();
        if (!player.hasPermission(BattleBoxCommand.ADMIN_PERMISSION)) {
            return;
        }
        scheduler.runForEntityDelayed(player, () -> {
            if (player.isOnline()) {
                MessageManager.global().send(
                        player,
                        "update.available",
                        Placeholder.unparsed("latest", stripPrefix(latest)),
                        Placeholder.unparsed("current", stripPrefix(currentVersion)),
                        Placeholder.unparsed("url", MODRINTH_PROJECT_URL)
                );
            }
        }, null, 40L);
    }

    public static @Nullable String findNewestVersion(@Nullable String jsonArrayBody) {
        if (jsonArrayBody == null || jsonArrayBody.isBlank()) {
            return null;
        }
        Matcher matcher = VERSION_NUMBER_PATTERN.matcher(jsonArrayBody);
        String best = null;
        while (matcher.find()) {
            String candidate = matcher.group(1);
            if (best == null || compareVersions(best, candidate) < 0) {
                best = candidate;
            }
        }
        return best;
    }

    /**
     * Compares two semantic version strings (e.g., {@code 1.0.0} vs {@code 1.1.0} or {@code v1.0.1-SNAPSHOT}).
     */
    public static int compareVersions(@NotNull String current, @NotNull String candidate) {
        int[] a = parseNumericParts(current);
        int[] b = parseNumericParts(candidate);
        int len = Math.max(a.length, b.length);
        for (int i = 0; i < len; i++) {
            int va = i < a.length ? a[i] : 0;
            int vb = i < b.length ? b[i] : 0;
            if (va != vb) {
                return Integer.compare(va, vb);
            }
        }
        boolean curSnap = current.toLowerCase().contains("snapshot");
        boolean candSnap = candidate.toLowerCase().contains("snapshot");
        if (curSnap != candSnap) {
            return curSnap ? -1 : 1;
        }
        return 0;
    }

    private static String stripPrefix(String version) {
        String v = version.trim();
        return (v.startsWith("v") || v.startsWith("V")) ? v.substring(1) : v;
    }

    private static int[] parseNumericParts(@NotNull String raw) {
        String cleaned = stripPrefix(raw).split("[-+]", 2)[0];
        String[] tokens = cleaned.split("\\.");
        int[] parts = new int[tokens.length];
        for (int i = 0; i < tokens.length; i++) {
            try {
                parts[i] = Integer.parseInt(tokens[i].replaceAll("[^0-9]", ""));
            } catch (NumberFormatException ignored) {
                parts[i] = 0;
            }
        }
        return parts;
    }
}
