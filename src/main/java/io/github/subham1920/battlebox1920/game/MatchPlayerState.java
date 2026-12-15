package io.github.subham1920.battlebox1920.game;

import io.github.subham1920.battlebox1920.arena.TeamColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;

/**
 * Per-player match state, pre-match snapshot for {@code MULTI_ARENA} restoration,
 * round/match stat counters, and 10-second last-damager attribution.
 */
public final class MatchPlayerState {

    public static final long ATTRIBUTION_WINDOW_MS = 10_000L;

    public record PlayerSnapshot(
            @NotNull Location location,
            @NotNull ItemStack[] storage,
            @NotNull ItemStack[] armor,
            @Nullable ItemStack offhand,
            @NotNull GameMode gameMode,
            boolean allowFlight,
            boolean flying,
            double health,
            int foodLevel,
            float saturation,
            float exp,
            int level
    ) {
        public static @NotNull PlayerSnapshot symbolic(@NotNull GameMode mode) {
            return new PlayerSnapshot(
                    new Location(null, 0.0, 64.0, 0.0),
                    new ItemStack[0],
                    new ItemStack[0],
                    null,
                    mode,
                    false,
                    false,
                    20.0,
                    20,
                    5.0f,
                    0.0f,
                    0
            );
        }

        public static @NotNull PlayerSnapshot capture(@NotNull Player player) {
            return new PlayerSnapshot(
                    player.getLocation().clone(),
                    cloneItems(player.getInventory().getStorageContents()),
                    cloneItems(player.getInventory().getArmorContents()),
                    player.getInventory().getItemInOffHand().clone(),
                    player.getGameMode(),
                    player.getAllowFlight(),
                    player.isFlying(),
                    player.getHealth(),
                    player.getFoodLevel(),
                    player.getSaturation(),
                    player.getExp(),
                    player.getLevel()
            );
        }

        public static void prepareForSafeTeleport(@NotNull Player player) {
            player.setInvulnerable(true);
            player.setFallDistance(0.0f);
            player.setFireTicks(0);
            player.setVelocity(new Vector(0.0, 0.0, 0.0));
        }

        public static void clearTransientEffects(@NotNull Player player) {
            player.setFallDistance(0.0f);
            player.setFireTicks(0);
            player.setAbsorptionAmount(0.0);
            player.setArrowsInBody(0);
            player.setGlowing(false);
            player.setFreezeTicks(0);
            player.setVisualFire(false);
            player.getActivePotionEffects().forEach(effect -> player.removePotionEffect(effect.getType()));
        }

        public void restoreTo(@NotNull Player player) {
            player.setInvulnerable(true);
            clearTransientEffects(player);
            player.setVelocity(new Vector(0.0, 0.0, 0.0));

            player.getInventory().clear();
            player.getInventory().setStorageContents(cloneItems(storage));
            player.getInventory().setArmorContents(cloneItems(armor));
            if (offhand != null) {
                player.getInventory().setItemInOffHand(offhand.clone());
            } else {
                player.getInventory().setItemInOffHand(null);
            }

            player.setGameMode(gameMode);
            player.setAllowFlight(allowFlight);
            player.setFlying(allowFlight && flying);

            AttributeInstance maxAttr = player.getAttribute(Attribute.MAX_HEALTH);
            double maxHealth = maxAttr != null ? maxAttr.getValue() : 20.0;
            player.setHealth(Math.max(1.0, Math.min(health, maxHealth)));
            player.setFoodLevel(foodLevel);
            player.setSaturation(saturation);
            player.setExp(exp);
            player.setLevel(level);

            player.setFallDistance(0.0f);
            player.setFireTicks(0);
            player.setVelocity(new Vector(0.0, 0.0, 0.0));
            player.setNoDamageTicks(20);
            player.setCollidable(true);
            player.setInvulnerable(false);
            player.updateInventory();
        }

        private static @NotNull ItemStack[] cloneItems(@NotNull ItemStack[] items) {
            ItemStack[] copy = new ItemStack[items.length];
            for (int i = 0; i < items.length; i++) {
                copy[i] = items[i] != null ? items[i].clone() : null;
            }
            return copy;
        }
    }

    private final UUID uuid;
    private final String name;
    private @Nullable PlayerSnapshot preMatchSnapshot;

    private @Nullable TeamColor team;
    private boolean alive = true;
    private boolean disconnected = false;
    private boolean parkedOutsideArena = false;

    private int matchKills;
    private int matchDeaths;
    private int matchWoolPlaced;
    private int matchPoints;

    private int roundKills;
    private int roundDeaths;
    private int roundWoolPlaced;
    private int roundPoints;

    private @Nullable UUID lastDamagerUuid;
    private long lastDamagedAtMillis;

    public MatchPlayerState(
            @NotNull UUID uuid,
            @NotNull String name,
            @Nullable TeamColor team,
            @Nullable PlayerSnapshot preMatchSnapshot
    ) {
        this.uuid = Objects.requireNonNull(uuid, "uuid");
        this.name = Objects.requireNonNull(name, "name");
        this.team = team;
        this.preMatchSnapshot = preMatchSnapshot;
    }

    public @NotNull UUID uuid() {
        return uuid;
    }

    public @NotNull String name() {
        return name;
    }

    public @Nullable PlayerSnapshot preMatchSnapshot() {
        return preMatchSnapshot;
    }

    public void setPreMatchSnapshot(@Nullable PlayerSnapshot preMatchSnapshot) {
        this.preMatchSnapshot = preMatchSnapshot;
    }

    public @Nullable TeamColor team() {
        return team;
    }

    public void setTeam(@Nullable TeamColor team) {
        this.team = team;
    }

    public boolean isAlive() {
        return alive;
    }

    public void setAlive(boolean alive) {
        this.alive = alive;
    }

    public boolean isDisconnected() {
        return disconnected;
    }

    public void setDisconnected(boolean disconnected) {
        this.disconnected = disconnected;
    }

    public boolean isParkedOutsideArena() {
        return parkedOutsideArena;
    }

    public void setParkedOutsideArena(boolean parkedOutsideArena) {
        this.parkedOutsideArena = parkedOutsideArena;
    }

    public void recordDamageFrom(@NotNull UUID damagerUuid, long nowMillis) {
        this.lastDamagerUuid = Objects.requireNonNull(damagerUuid, "damagerUuid");
        this.lastDamagedAtMillis = nowMillis;
    }

    public @Nullable UUID recentDamager(long nowMillis) {
        if (lastDamagerUuid == null) {
            return null;
        }
        return (nowMillis - lastDamagedAtMillis) <= ATTRIBUTION_WINDOW_MS ? lastDamagerUuid : null;
    }

    public void resetRoundCounters() {
        this.roundKills = 0;
        this.roundDeaths = 0;
        this.roundWoolPlaced = 0;
        this.roundPoints = 0;
        this.alive = true;
        this.lastDamagerUuid = null;
        this.lastDamagedAtMillis = 0L;
    }

    public void resetMatchCounters() {
        resetRoundCounters();
        this.matchKills = 0;
        this.matchDeaths = 0;
        this.matchWoolPlaced = 0;
        this.matchPoints = 0;
    }

    public void addKill(int pointsAwarded) {
        this.matchKills++;
        this.roundKills++;
        addPoints(pointsAwarded);
    }

    public void addDeath() {
        this.matchDeaths++;
        this.roundDeaths++;
        this.alive = false;
    }

    public void addWoolPlaced() {
        this.matchWoolPlaced++;
        this.roundWoolPlaced++;
    }

    public void addPoints(int points) {
        this.matchPoints += points;
        this.roundPoints += points;
    }

    public int matchKills() {
        return matchKills;
    }

    public int matchDeaths() {
        return matchDeaths;
    }

    public int matchWoolPlaced() {
        return matchWoolPlaced;
    }

    public int matchPoints() {
        return matchPoints;
    }

    public int roundKills() {
        return roundKills;
    }

    public int roundDeaths() {
        return roundDeaths;
    }

    public int roundWoolPlaced() {
        return roundWoolPlaced;
    }

    public int roundPoints() {
        return roundPoints;
    }
}
