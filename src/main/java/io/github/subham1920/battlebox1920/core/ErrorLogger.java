package io.github.subham1920.battlebox1920.core;

import io.github.subham1920.battlebox1920.setup.SetupMessages;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Centralized console exception logger so caught errors and failed {@link CompletableFuture}
 * pipelines always emit full stack traces to the server console.
 */
public final class ErrorLogger {

    private static volatile Logger globalLogger = Logger.getLogger("BattleBox1920");

    private final Logger logger;

    public ErrorLogger(@NotNull Logger logger) {
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    /**
     * Binds the plugin's logger as the global fallback logger on plugin startup.
     */
    public static void initializeGlobal(@NotNull Logger logger) {
        globalLogger = Objects.requireNonNull(logger, "logger");
    }

    /**
     * Returns an {@link ErrorLogger} backed by the initialized global plugin logger.
     */
    public static @NotNull ErrorLogger global() {
        return new ErrorLogger(globalLogger);
    }

    /**
     * Always logs the full exception stack trace to the server console at {@link Level#SEVERE}.
     */
    public void log(@NotNull String context, @NotNull Throwable throwable) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(throwable, "throwable");
        logger.log(Level.SEVERE, "[BattleBox1920] Error in " + context, unwrap(throwable));
    }

    /**
     * Logs the full stack trace to the server console AND notifies {@code sender} with a concise
     * MiniMessage error directing them to inspect the console for details.
     */
    public void logAndNotify(
            @Nullable CommandSender sender,
            @NotNull String context,
            @NotNull String userMessage,
            @NotNull Throwable throwable
    ) {
        log(context, throwable);
        if (sender != null) {
            SetupMessages.send(
                    sender,
                    "<red><message> <gray>(Check the server console for details.)</gray></red>",
                    Placeholder.unparsed("message", userMessage)
            );
        }
    }

    /**
     * Attaches a completion handler so exceptions thrown inside async futures are never silently lost.
     */
    public <T> @NotNull CompletableFuture<T> handleFuture(
            @NotNull CompletableFuture<T> future,
            @NotNull String context
    ) {
        Objects.requireNonNull(future, "future");
        Objects.requireNonNull(context, "context");
        return future.whenComplete((ignored, error) -> {
            if (error != null) {
                log(context, error);
            }
        });
    }

    public @NotNull Logger logger() {
        return logger;
    }

    private static @NotNull Throwable unwrap(@NotNull Throwable throwable) {
        Throwable current = throwable;
        while (current instanceof CompletionException && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }
}
