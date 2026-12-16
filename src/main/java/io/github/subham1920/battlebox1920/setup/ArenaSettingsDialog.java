package io.github.subham1920.battlebox1920.setup;

import io.github.subham1920.battlebox1920.arena.ArenaDefinition;
import io.github.subham1920.battlebox1920.arena.ArenaManager;
import io.github.subham1920.battlebox1920.arena.ArenaRepository;
import io.github.subham1920.battlebox1920.arena.ArenaTeamPair;
import io.github.subham1920.battlebox1920.arena.SpawnProtectionChecker;
import io.github.subham1920.battlebox1920.config.BattleBoxConfig;
import io.github.subham1920.battlebox1920.config.CenterMaterialType;
import io.github.subham1920.battlebox1920.config.GameModeType;
import io.github.subham1920.battlebox1920.core.ErrorLogger;
import io.github.subham1920.battlebox1920.core.FoliaScheduler;
import io.github.subham1920.battlebox1920.game.BattleBoxMatch;
import io.github.subham1920.battlebox1920.setup.gui.ArenaChecklistGui;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Paper 26.1 native {@link Dialog} forms for creating and editing Battle Box arenas.
 */
@SuppressWarnings("UnstableApiUsage")
public final class ArenaSettingsDialog {

    private static final String KEY_ID = "arena_id";
    private static final String KEY_DISPLAY_NAME = "display_name";
    private static final String KEY_GAME_MODE = "game_mode";
    private static final String KEY_TEAM_PAIR = "team_pair";
    private static final String KEY_CENTER_MATERIAL = "center_material";
    private static final String KEY_ROUNDS = "rounds";
    private static final String KEY_MIN_PLAYERS = "min_players";
    private static final String KEY_ROUND_DURATION = "round_duration";
    private static final String KEY_KIT_SELECTION = "kit_selection";
    private static final String KEY_ENABLED = "enabled";

    private ArenaSettingsDialog() {
    }

    public static void openCreateDialog(
            @NotNull Player player,
            @NotNull BattleBoxConfig defaults,
            @NotNull ArenaManager arenaManager,
            @NotNull SetupSessionManager setupManager,
            @NotNull FoliaScheduler scheduler
    ) {
        Objects.requireNonNull(player, "player");
        Dialog dialog = buildDialog(
                true,
                null,
                defaults.gameMode(),
                ArenaTeamPair.RED_VS_BLUE,
                defaults.rules().defaultCenterMaterial(),
                0,
                Math.clamp(defaults.rules().minPlayers(), 1, 16),
                defaults.rules().roundDurationSeconds(),
                defaults.rules().kitSelectionSeconds(),
                false,
                (response, viewer) -> {
                    String rawId = response.getText(KEY_ID);
                    String id = ArenaRepository.sanitizeId(rawId);
                    if (id.isEmpty()) {
                        SetupMessages.send(viewer, "<red>Invalid arena ID. Use letters, numbers, '-' or '_'.</red>");
                        return;
                    }
                    if (arenaManager.find(id).isPresent()) {
                        SetupMessages.send(viewer, "<red>An arena with ID <yellow><id></yellow> already exists.</red>",
                                Placeholder.unparsed("id", id));
                        return;
                    }
                    String displayName = nonBlankOr(response.getText(KEY_DISPLAY_NAME), id);
                    GameModeType mode = parseOption(response.getText(KEY_GAME_MODE), GameModeType.class, defaults.gameMode());
                    ArenaTeamPair teamPair = parseOption(response.getText(KEY_TEAM_PAIR), ArenaTeamPair.class, ArenaTeamPair.RED_VS_BLUE);
                    CenterMaterialType center = parseOption(
                            response.getText(KEY_CENTER_MATERIAL),
                            CenterMaterialType.class,
                            defaults.rules().defaultCenterMaterial()
                    );
                    int rounds = roundRange(response.getFloat(KEY_ROUNDS), 0, 0, 20);
                    int maxCap = Math.max(1, teamPair.teamsFor(mode).size() * Math.max(1, defaults.rules().teamSize()));
                    int minPlayers = roundRange(response.getFloat(KEY_MIN_PLAYERS), defaults.rules().minPlayers(), 1, maxCap);
                    int roundDur = roundRange(response.getFloat(KEY_ROUND_DURATION), defaults.rules().roundDurationSeconds(), 30, 180);
                    int kitDur = roundRange(response.getFloat(KEY_KIT_SELECTION), defaults.rules().kitSelectionSeconds(), 5, 30);

                    ArenaDefinition draft = ArenaDefinition.createDraft(
                            id,
                            displayName,
                            viewer.getWorld().getName(),
                            mode,
                            teamPair,
                            center,
                            rounds,
                            minPlayers,
                            roundDur,
                            kitDur,
                            false,
                            false
                    );

                    try {
                        ArenaDefinition saved = arenaManager.save(draft);
                        SetupMessages.send(viewer, "<green>Created arena <yellow><id></yellow>. Entering setup mode...</green>",
                                Placeholder.unparsed("id", saved.id()));
                        scheduler.runForEntity(viewer, () -> setupManager.enterSetup(viewer, saved), null);
                    } catch (IOException ex) {
                        ErrorLogger.global().logAndNotify(
                                viewer,
                                "creating arena " + draft.id(),
                                "Failed to save arena.",
                                ex
                        );
                    }
                }
        );
        player.showDialog(dialog);
    }

    public static void openEditDialog(
            @NotNull Player player,
            @NotNull ArenaDefinition arena,
            @NotNull ArenaManager arenaManager,
            @NotNull SetupSessionManager setupManager,
            @NotNull FoliaScheduler scheduler,
            @NotNull Supplier<BattleBoxConfig> configSupplier
    ) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(arena, "arena");
        BattleBoxConfig config = configSupplier.get();
        int initialRounds = BattleBoxMatch.resolveRoundCount(arena, config);
        int initialMinPlayers = BattleBoxMatch.resolveMinPlayers(arena, config);
        Dialog dialog = buildDialog(
                false,
                arena,
                arena.gameMode(),
                arena.teamPair(),
                arena.centerMaterial(),
                initialRounds,
                initialMinPlayers,
                arena.roundDurationSeconds(),
                arena.kitSelectionSeconds(),
                arena.enabled(),
                (response, viewer) -> {
                    BattleBoxConfig latestConfig = configSupplier.get();
                    String displayName = nonBlankOr(response.getText(KEY_DISPLAY_NAME), arena.displayName());
                    GameModeType mode = parseOption(response.getText(KEY_GAME_MODE), GameModeType.class, arena.gameMode());
                    ArenaTeamPair teamPair = parseOption(response.getText(KEY_TEAM_PAIR), ArenaTeamPair.class, arena.teamPair());
                    CenterMaterialType center = parseOption(
                            response.getText(KEY_CENTER_MATERIAL),
                            CenterMaterialType.class,
                            arena.centerMaterial()
                    );
                    int rounds = roundRange(response.getFloat(KEY_ROUNDS), initialRounds, 1, 20);
                    int maxCap = Math.max(1, teamPair.teamsFor(mode).size() * Math.max(1, latestConfig.rules().teamSize()));
                    int minPlayers = roundRange(response.getFloat(KEY_MIN_PLAYERS), initialMinPlayers, 1, maxCap);
                    int roundDur = roundRange(response.getFloat(KEY_ROUND_DURATION), arena.roundDurationSeconds(), 30, 180);
                    int kitDur = roundRange(response.getFloat(KEY_KIT_SELECTION), arena.kitSelectionSeconds(), 5, 30);
                    boolean requestedEnabled = Boolean.TRUE.equals(response.getBoolean(KEY_ENABLED));

                    ArenaDefinition current = setupManager.activeSession(viewer)
                            .filter(s -> s.workingArena().id().equals(arena.id()))
                            .map(SetupSession::workingArena)
                            .orElse(arena);

                    ArenaDefinition updated = current.withSettings(
                            displayName,
                            mode,
                            teamPair,
                            center,
                            rounds,
                            minPlayers,
                            roundDur,
                            kitDur,
                            requestedEnabled
                    );

                    if (requestedEnabled && !updated.validate().valid()) {
                        updated = updated.withEnabled(false);
                        SetupMessages.send(viewer,
                                "<yellow>Arena <gold><id></gold> cannot be enabled yet because setup is incomplete.</yellow>",
                                Placeholder.unparsed("id", updated.id()));
                    }

                    try {
                        ArenaDefinition saved = arenaManager.save(updated);
                        setupManager.updateWorkingArenaIfActive(viewer, saved);
                        SetupMessages.send(viewer, "<green>Updated settings for arena <yellow><id></yellow>.</green>",
                                Placeholder.unparsed("id", saved.id()));
                        SpawnProtectionChecker.warnIfOverlapping(saved, viewer);
                        scheduler.runForEntity(viewer, () -> ArenaChecklistGui.open(
                                viewer, saved, arenaManager, setupManager, scheduler, configSupplier
                        ), null);
                    } catch (IOException ex) {
                        ErrorLogger.global().logAndNotify(
                                viewer,
                                "updating arena settings for " + updated.id(),
                                "Failed to save arena.",
                                ex
                        );
                    }
                }
        );
        player.showDialog(dialog);
    }

    private static @NotNull Dialog buildDialog(
            boolean creating,
            @Nullable ArenaDefinition existing,
            @NotNull GameModeType gameMode,
            @NotNull ArenaTeamPair teamPair,
            @NotNull CenterMaterialType centerMaterial,
            int rounds,
            int minPlayers,
            int roundDurationSeconds,
            int kitSelectionSeconds,
            boolean enabled,
            @NotNull DialogSubmitHandler handler
    ) {
        Component title = creating
                ? SetupMessages.parse("<gold><bold>Create Battle Box Arena</bold></gold>")
                : SetupMessages.parse("<gold><bold>Arena Settings:</bold></gold> <yellow><id></yellow>",
                        Placeholder.unparsed("id", existing != null ? existing.id() : ""));

        List<DialogInput> inputs = new ArrayList<>();
        if (creating) {
            inputs.add(DialogInput.text(KEY_ID, Component.text("Arena ID (a-z, 0-9, -, _)"))
                    .width(220)
                    .maxLength(32)
                    .initial("")
                    .build());
        }
        inputs.add(DialogInput.text(KEY_DISPLAY_NAME, Component.text("Display Name"))
                .width(220)
                .maxLength(48)
                .initial(existing != null ? existing.displayName() : "")
                .build());

        inputs.add(DialogInput.singleOption(
                        KEY_GAME_MODE,
                        Component.text("Game Mode"),
                        List.of(
                                SingleOptionDialogInput.OptionEntry.create(
                                        GameModeType.ROUND_ROBIN_4X4.name(),
                                        Component.text("4x4 Round-Robin (4 Teams)"),
                                        gameMode == GameModeType.ROUND_ROBIN_4X4
                                ),
                                SingleOptionDialogInput.OptionEntry.create(
                                        GameModeType.STANDALONE_4V4.name(),
                                        Component.text("Standalone 4v4 (2 Teams)"),
                                        gameMode == GameModeType.STANDALONE_4V4
                                )
                        )
                )
                .width(220)
                .build());

        inputs.add(DialogInput.singleOption(
                        KEY_TEAM_PAIR,
                        Component.text("Standalone 4v4 Team Pair"),
                        List.of(
                                SingleOptionDialogInput.OptionEntry.create(
                                        ArenaTeamPair.RED_VS_BLUE.name(),
                                        Component.text("Red vs Blue"),
                                        teamPair == ArenaTeamPair.RED_VS_BLUE
                                ),
                                SingleOptionDialogInput.OptionEntry.create(
                                        ArenaTeamPair.LIME_VS_YELLOW.name(),
                                        Component.text("Lime (Green) vs Yellow"),
                                        teamPair == ArenaTeamPair.LIME_VS_YELLOW
                                )
                        )
                )
                .width(220)
                .build());

        inputs.add(DialogInput.singleOption(
                        KEY_CENTER_MATERIAL,
                        Component.text("Center Material"),
                        List.of(
                                SingleOptionDialogInput.OptionEntry.create(
                                        CenterMaterialType.CONCRETE.name(),
                                        Component.text("Concrete (Pickaxe)"),
                                        centerMaterial == CenterMaterialType.CONCRETE
                                ),
                                SingleOptionDialogInput.OptionEntry.create(
                                        CenterMaterialType.WOOL.name(),
                                        Component.text("Wool (Shears)"),
                                        centerMaterial == CenterMaterialType.WOOL
                                )
                        )
                )
                .width(220)
                .build());

        float minRoundSlider = creating ? 0f : 1f;
        Component roundLabel = creating
                ? Component.text("Number of Rounds (0 = Mode Default)")
                : Component.text("Number of Rounds");
        inputs.add(DialogInput.numberRange(KEY_ROUNDS, roundLabel, minRoundSlider, 20f)
                .width(220)
                .step(1f)
                .initial((float) Math.clamp(rounds, (int) minRoundSlider, 20))
                .build());

        inputs.add(DialogInput.numberRange(KEY_MIN_PLAYERS, Component.text("Min Players to Start"), 1f, 16f)
                .width(220)
                .step(1f)
                .initial((float) Math.clamp(minPlayers, 1, 16))
                .build());

        inputs.add(DialogInput.numberRange(KEY_ROUND_DURATION, Component.text("Round Duration (seconds)"), 30f, 180f)
                .width(220)
                .step(5f)
                .initial((float) Math.clamp(roundDurationSeconds, 30, 180))
                .build());

        inputs.add(DialogInput.numberRange(KEY_KIT_SELECTION, Component.text("Kit Selection (seconds)"), 5f, 30f)
                .width(220)
                .step(1f)
                .initial((float) Math.clamp(kitSelectionSeconds, 5, 30))
                .build());

        if (!creating) {
            inputs.add(DialogInput.bool(KEY_ENABLED, Component.text("Arena Enabled"))
                    .initial(enabled)
                    .build());
        }

        ClickCallback.Options clickOptions = ClickCallback.Options.builder().uses(1).build();

        ActionButton saveButton = ActionButton.builder(SetupMessages.parse("<green><bold>Save</bold></green>"))
                .width(120)
                .action(DialogAction.customClick((response, audience) -> {
                    if (audience instanceof Player player) {
                        handler.onSubmit(response, player);
                    }
                }, clickOptions))
                .build();

        ActionButton cancelButton = ActionButton.builder(SetupMessages.parse("<gray>Cancel</gray>"))
                .width(120)
                .action(DialogAction.customClick((response, audience) -> {
                    // DialogBase.DialogAfterAction.CLOSE closes the dialog cleanly.
                }, clickOptions))
                .build();

        return Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(title)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.CLOSE)
                        .inputs(inputs)
                        .build())
                .type(DialogType.confirmation(saveButton, cancelButton)));
    }

    private static @NotNull String nonBlankOr(@Nullable String value, @NotNull String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static <E extends Enum<E>> @NotNull E parseOption(
            @Nullable String value,
            @NotNull Class<E> type,
            @NotNull E fallback
    ) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Enum.valueOf(type, value.trim());
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }

    private static int roundRange(@Nullable Float value, int fallback, int min, int max) {
        if (value == null) {
            return Math.clamp(fallback, min, max);
        }
        return Math.clamp(Math.round(value), min, max);
    }

    @FunctionalInterface
    private interface DialogSubmitHandler {
        void onSubmit(@NotNull io.papermc.paper.dialog.DialogResponseView response, @NotNull Player player);
    }
}
