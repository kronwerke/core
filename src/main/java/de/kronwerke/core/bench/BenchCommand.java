package de.kronwerke.core.bench;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/**
 * /kw bench: the benchmark recorder, owners only (level 4).
 *   bench                 what is being recorded, and what the recorder costs
 *   bench start <name>    records into kronwerke/bench/<name>.jsonl
 *   bench mark <text>     the phase that begins now; cuts the spark profile there
 *   bench stop
 */
public final class BenchCommand {
    private BenchCommand() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("bench").requires(s -> s.hasPermission(4))
                .executes(c -> say(c, Bench.status(), true))
                .then(Commands.literal("start").then(Commands.argument("name", StringArgumentType.word())
                        .executes(c -> {
                            String r = Bench.start(c.getSource().getServer(), StringArgumentType.getString(c, "name"));
                            return say(c, r, Bench.running());
                        })))
                .then(Commands.literal("mark").then(Commands.argument("text", StringArgumentType.greedyString())
                        .executes(c -> say(c, Bench.mark(StringArgumentType.getString(c, "text")), Bench.running()))))
                .then(Commands.literal("stop").executes(c -> {
                    boolean was = Bench.running();
                    return say(c, Bench.stop(), was);
                }));
    }

    private static int say(CommandContext<CommandSourceStack> c, String text, boolean ok) {
        if (ok) c.getSource().sendSuccess(() -> Component.literal(text).withStyle(ChatFormatting.GREEN), true);
        else c.getSource().sendFailure(Component.literal(text));
        return ok ? 1 : 0;
    }
}
