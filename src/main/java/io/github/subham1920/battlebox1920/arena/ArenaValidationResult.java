package io.github.subham1920.battlebox1920.arena;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/**
 * Structured validation checklist result for an {@link ArenaDefinition}.
 */
public record ArenaValidationResult(
        boolean valid,
        @NotNull List<ValidationCheck> checks
) {
    public ArenaValidationResult {
        checks = List.copyOf(Objects.requireNonNull(checks, "checks"));
    }

    public @NotNull List<ValidationCheck> missingChecks() {
        return checks.stream().filter(check -> !check.passed()).toList();
    }

    /**
     * Individual validation requirement entry used by setup GUIs and commands.
     */
    public record ValidationCheck(
            @NotNull String key,
            @NotNull String label,
            boolean passed,
            @Nullable String detail
    ) {
        public ValidationCheck {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(label, "label");
        }
    }
}
