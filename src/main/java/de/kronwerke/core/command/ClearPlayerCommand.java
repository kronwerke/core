package de.kronwerke.core.command;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import de.kronwerke.core.KronwerkeCore;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * {@code /kw admin clear <player>}: a player begins anew on this server. Inventory, place,
 * advancements, statistics, quests and the villagers' book are moved out of the world into
 * kronwerke/cleared/(name)-(time), nothing is deleted; moved back, everything is as before.
 * Whitelist, slots and bans stay. Only for a player who is not online.
 */
public final class ClearPlayerCommand {
    private ClearPlayerCommand() {
    }

    public static void register(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("kw").then(Commands.literal("admin").requires(s -> s.hasPermission(2))
                .then(Commands.literal("clear").requires(s -> s.hasPermission(3)).then(Commands.argument("player", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(c.getSource().getServer().getPlayerList().getWhiteListNames(), b))
                        .executes(ClearPlayerCommand::run)))));
    }

    /** What one player has in a world, from the world's folder. */
    static List<String> files(String id) {
        return List.of("playerdata/" + id + ".dat", "playerdata/" + id + ".dat_old", "advancements/" + id + ".json", "stats/" + id + ".json",
                "ftbquests/" + id + ".snbt", "kronwerke/village/" + id + ".json");
    }

    private static int run(CommandContext<CommandSourceStack> c) {
        MinecraftServer server = c.getSource().getServer();
        String name = StringArgumentType.getString(c, "player");
        Optional<GameProfile> who = server.getProfileCache() == null ? Optional.empty() : server.getProfileCache().get(name);
        if (who.isEmpty()) return fail(c, "Den Spieler " + name + " kennt dieser Server nicht.");
        if (server.getPlayerList().getPlayer(who.get().getId()) != null) return fail(c, who.get().getName() + " ist gerade online. Erst wenn er draußen ist.");
        Path world = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        Path to = server.getServerDirectory().toAbsolutePath().normalize().resolve("kronwerke").resolve("cleared")
                .resolve(who.get().getName() + "-" + DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").format(LocalDateTime.now()));
        List<String> moved = new ArrayList<>();
        try {
            for (String f : files(who.get().getId().toString())) {
                Path from = world.resolve(f);
                if (!Files.isRegularFile(from)) continue;
                Files.createDirectories(to.resolve(f).getParent());
                Files.move(from, to.resolve(f));
                moved.add(f.substring(0, f.lastIndexOf('/')) + (f.endsWith("_old") ? " (alt)" : ""));
            }
        } catch (IOException e) {
            KronwerkeCore.LOGGER.warn("clear {}: {}", name, e.toString());
            return fail(c, "Das ging nicht ganz: " + e.getMessage() + ". Beiseitegelegt sind: " + String.join(", ", moved));
        }
        if (moved.isEmpty()) return fail(c, "Von " + who.get().getName() + " liegt hier nichts.");
        KronwerkeCore.LOGGER.info("{} cleared {}: {} into {}", c.getSource().getTextName(), who.get().getName(), moved, to);
        c.getSource().sendSuccess(() -> Component.literal(who.get().getName() + " fängt hier neu an. Beiseitegelegt (kronwerke/cleared/" + to.getFileName() + "): " + String.join(", ", moved)
                + ". Die Quests sind nach dem nächsten Neustart leer."), true);
        return moved.size();
    }

    private static int fail(CommandContext<CommandSourceStack> c, String msg) {
        c.getSource().sendFailure(Component.literal(msg));
        return 0;
    }
}
