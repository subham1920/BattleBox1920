package io.github.subham1920.battlebox1920.setup;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.BlockPos;
import io.github.subham1920.battlebox1920.arena.TeamColor;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.GameMode;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;

/**
 * Mutable per-admin setup session state, including saved inventory snapshot and corner selections.
 */
public final class SetupSession {

    private final UUID playerId;
    private final ItemStack[] savedStorage;
    private final ItemStack[] savedArmor;
    private final ItemStack savedOffhand;
    private final GameMode savedGameMode;
    private final boolean savedAllowFlight;
    private final boolean savedFlying;

    private ArenaDefinition workingArena;
    private TeamColor activeTeam = TeamColor.RED;
    private boolean centerManualCornerMode;
    private @Nullable BlockPos boundsPos1;
    private @Nullable BlockPos boundsPos2;
    private @Nullable BlockPos centerPos1;
    private @Nullable BlockPos centerPos2;
    private @Nullable BlockPos gatePos1;
    private @Nullable BlockPos gatePos2;
    private @Nullable ScheduledTask particleTask;

    public SetupSession(
            @NotNull UUID playerId,
            @NotNull ArenaDefinition workingArena,
            @NotNull ItemStack[] savedStorage,
            @NotNull ItemStack[] savedArmor,
            @NotNull ItemStack savedOffhand,
            @NotNull GameMode savedGameMode,
            boolean savedAllowFlight,
            boolean savedFlying
    ) {
        this.playerId = Objects.requireNonNull(playerId, "playerId");
        this.workingArena = Objects.requireNonNull(workingArena, "workingArena");
        this.savedStorage = savedStorage;
        this.savedArmor = savedArmor;
        this.savedOffhand = savedOffhand;
        this.savedGameMode = Objects.requireNonNull(savedGameMode, "savedGameMode");
        this.savedAllowFlight = savedAllowFlight;
        this.savedFlying = savedFlying;
    }

    public @NotNull UUID playerId() {
        return playerId;
    }

    public @NotNull ArenaDefinition workingArena() {
        return workingArena;
    }

    public void setWorkingArena(@NotNull ArenaDefinition workingArena) {
        this.workingArena = Objects.requireNonNull(workingArena, "workingArena");
    }

    public @NotNull TeamColor activeTeam() {
        return activeTeam;
    }

    public void setActiveTeam(@NotNull TeamColor activeTeam) {
        this.activeTeam = Objects.requireNonNull(activeTeam, "activeTeam");
    }

    public boolean isCenterManualCornerMode() {
        return centerManualCornerMode;
    }

    public void toggleCenterManualCornerMode() {
        this.centerManualCornerMode = !this.centerManualCornerMode;
        this.centerPos1 = null;
        this.centerPos2 = null;
    }

    public @Nullable BlockPos boundsPos1() {
        return boundsPos1;
    }

    public void setBoundsPos1(@Nullable BlockPos boundsPos1) {
        this.boundsPos1 = boundsPos1;
    }

    public @Nullable BlockPos boundsPos2() {
        return boundsPos2;
    }

    public void setBoundsPos2(@Nullable BlockPos boundsPos2) {
        this.boundsPos2 = boundsPos2;
    }

    public @Nullable BlockPos centerPos1() {
        return centerPos1;
    }

    public void setCenterPos1(@Nullable BlockPos centerPos1) {
        this.centerPos1 = centerPos1;
    }

    public @Nullable BlockPos centerPos2() {
        return centerPos2;
    }

    public void setCenterPos2(@Nullable BlockPos centerPos2) {
        this.centerPos2 = centerPos2;
    }

    public @Nullable BlockPos gatePos1() {
        return gatePos1;
    }

    public void setGatePos1(@Nullable BlockPos gatePos1) {
        this.gatePos1 = gatePos1;
    }

    public @Nullable BlockPos gatePos2() {
        return gatePos2;
    }

    public void setGatePos2(@Nullable BlockPos gatePos2) {
        this.gatePos2 = gatePos2;
    }

    public void setParticleTask(@Nullable ScheduledTask particleTask) {
        this.particleTask = particleTask;
    }

    public void cancelParticleTask() {
        if (particleTask != null) {
            particleTask.cancel();
            particleTask = null;
        }
    }

    public @NotNull ItemStack[] savedStorage() {
        return savedStorage;
    }

    public @NotNull ItemStack[] savedArmor() {
        return savedArmor;
    }

    public @NotNull ItemStack savedOffhand() {
        return savedOffhand;
    }

    public @NotNull GameMode savedGameMode() {
        return savedGameMode;
    }

    public boolean savedAllowFlight() {
        return savedAllowFlight;
    }

    public boolean savedFlying() {
        return savedFlying;
    }
}
