package io.github.subham1920.battlebox1920.setup;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.jetbrains.annotations.NotNull;

/**
 * Adventure / MiniMessage formatting helper for setup wizard and admin commands.
 */
public final class SetupMessages {

    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();
    private static final String PREFIX = "<gradient:#ff5555:#ffaa00><bold>BattleBox</bold></gradient> <dark_gray>»</dark_gray> ";

    private SetupMessages() {
    }

    public static @NotNull Component parse(@NotNull String miniMessage, TagResolver... resolvers) {
        return MINI_MESSAGE.deserialize(miniMessage, resolvers);
    }

    public static @NotNull Component guiText(@NotNull String miniMessage, TagResolver... resolvers) {
        return MINI_MESSAGE.deserialize(miniMessage, resolvers)
                .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    public static void send(@NotNull CommandSender sender, @NotNull String miniMessage, TagResolver... resolvers) {
        sender.sendMessage(MINI_MESSAGE.deserialize(PREFIX + miniMessage, resolvers));
    }

    public static void sendRaw(@NotNull CommandSender sender, @NotNull String miniMessage, TagResolver... resolvers) {
        sender.sendMessage(MINI_MESSAGE.deserialize(miniMessage, resolvers));
    }
}
