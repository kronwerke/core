package de.kronwerke.core.village;

import java.util.Collection;
import java.util.Map;
import java.util.function.BiFunction;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;

import de.kronwerke.core.link.Role;
import de.kronwerke.core.village.logic.LockRule;
import de.kronwerke.core.village.logic.PlayerState;
import de.kronwerke.core.village.logic.QuestDef;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * The owner's hands on a player's state of the village, under /kwnpc (docs/VILLAGE.md,
 * "Commands"): look at it, give and take unlocks, start, advance, finish and reset quests,
 * raise counters and points, count a catch, and start a player empty.
 *
 * A quest is named kind/name; as a command's word it is written kind.name, because a
 * command's word holds no slash.
 */
public final class VillageCommand {
    private static final SuggestionProvider<CommandSourceStack> QUESTS = (c, b) -> SharedSuggestionProvider.suggest(Village.data().quests().keySet().stream().map(q -> q.replace('/', '.')), b);
    private static final SuggestionProvider<CommandSourceStack> UNLOCKS = (c, b) -> SharedSuggestionProvider.suggest(Village.data().locks().stream().map(LockRule::unlock).distinct(), b);

    private VillageCommand() {
    }

    private static String quest(CommandContext<CommandSourceStack> c) {
        String q = StringArgumentType.getString(c, "quest");
        return q.contains("/") ? q : q.replaceFirst("[.:]", "/");
    }

    private static GameProfile profile(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        Collection<GameProfile> all = GameProfileArgument.getGameProfiles(c, "player");
        if (all.size() != 1) throw new CommandSyntaxException(null, Component.literal("One player at a time"));
        return all.iterator().next();
    }

    /** The player if they are on this server; otherwise the source is told, and null. */
    private static ServerPlayer online(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        GameProfile profile = profile(c);
        ServerPlayer p = c.getSource().getServer().getPlayerList().getPlayer(profile.getId());
        if (p == null) c.getSource().sendFailure(Component.literal(profile.getName() + " is not on this server" + elsewhere(c, profile) + "; this needs the player here"));
        return p;
    }

    /** ", but on nether" when main knows the player to be on another server: that one holds the state now. */
    private static String elsewhere(CommandContext<CommandSourceStack> c, GameProfile profile) {
        if (!Role.main()) return "";
        try {
            String where = de.kronwerke.core.portal.AwayData.get(c.getSource().getServer()).where(profile.getId());
            return where == null ? "" : " but on " + where + " (that server holds the state now: run the command there)";
        } catch (RuntimeException e) {
            return "";
        }
    }

    public static LiteralArgumentBuilder<CommandSourceStack> state() {
        return Commands.literal("state").then(Commands.argument("player", GameProfileArgument.gameProfile()).executes(c -> {
            GameProfile profile = profile(c);
            ServerPlayer p = c.getSource().getServer().getPlayerList().getPlayer(profile.getId());
            PlayerState s = p != null ? States.of(p) : States.offline(c.getSource().getServer(), profile.getId());
            StringBuilder b = new StringBuilder("Village state of " + profile.getName() + (p != null ? "" : " (not on this server" + elsewhere(c, profile) + "; from the file)") + ", season " + s.season);
            b.append("\n knows: ").append(s.known.isEmpty() ? "nobody" : String.join(", ", s.known));
            for (Map.Entry<String, PlayerState.Quest> e : s.quests.entrySet()) {
                QuestDef def = Village.data().quests().get(e.getKey());
                b.append("\n quest ").append(e.getKey()).append(": ").append(e.getValue().state);
                int runs = e.getValue().runs;
                if (runs > 1 || (runs == 1 && !PlayerState.DONE.equals(e.getValue().state))) b.append(", finished ").append(runs).append(runs == 1 ? " time" : " times");
                if (def == null) {
                    b.append(" (not in the data) ").append(e.getValue().tasks);
                    continue;
                }
                if (p != null && PlayerState.ACTIVE.equals(e.getValue().state)) {
                    Quests.Facts f = Quests.facts(p);
                    for (QuestDef.Task t : def.tasks()) b.append("\n   ").append(t.id()).append(" (").append(t.type()).append("): ").append(QuestDef.progress(t, e.getValue(), f)).append("/").append(t.count());
                } else if (PlayerState.ACTIVE.equals(e.getValue().state)) {
                    b.append(" ").append(e.getValue().tasks);
                }
            }
            b.append("\n unlocks: ").append(s.unlocks.isEmpty() ? "none" : String.join(", ", s.unlocks));
            if (!s.flags.isEmpty()) b.append("\n flags: ").append(String.join(", ", s.flags));
            if (!s.counters.isEmpty()) b.append("\n counters: ").append(s.counters);
            if (!s.points.isEmpty()) b.append("\n points: ").append(s.points);
            if (!s.effects.isEmpty()) b.append("\n lasting effects: ").append(s.effects);
            if (!s.attributes.isEmpty()) b.append("\n lasting attributes: ").append(s.attributes);
            for (String world : s.seen.keySet()) b.append("\n seen in ").append(world).append(": ").append(s.seen(world)).append(" chunks");
            if (!s.followed.isEmpty()) b.append("\n follows: ").append(s.followed);
            c.getSource().sendSuccess(() -> Component.literal(b.toString()), false);
            return 1;
        }));
    }

    public static LiteralArgumentBuilder<CommandSourceStack> unlock() {
        return Commands.literal("unlock")
                .then(Commands.literal("give").then(Commands.argument("player", GameProfileArgument.gameProfile())
                        .then(Commands.argument("name", StringArgumentType.word()).suggests(UNLOCKS).executes(c -> unlock(c, true)))))
                .then(Commands.literal("take").then(Commands.argument("player", GameProfileArgument.gameProfile())
                        .then(Commands.argument("name", StringArgumentType.word()).suggests(UNLOCKS).executes(c -> unlock(c, false)))));
    }

    private static int unlock(CommandContext<CommandSourceStack> c, boolean give) throws CommandSyntaxException {
        GameProfile profile = profile(c);
        String name = StringArgumentType.getString(c, "name");
        ServerPlayer p = c.getSource().getServer().getPlayerList().getPlayer(profile.getId());
        boolean changed;
        if (p != null) {
            changed = give ? Unlocks.grant(p, name) : Unlocks.take(p, name);
        } else {
            PlayerState s = States.offline(c.getSource().getServer(), profile.getId());
            changed = give ? s.unlocks.add(name) : s.unlocks.remove(name);
            if (changed) States.writeOffline(c.getSource().getServer(), profile.getId(), s);
        }
        String where = p != null ? "" : " (not on this server" + elsewhere(c, profile) + "; written to the file)";
        boolean ch = changed;
        c.getSource().sendSuccess(() -> Component.literal(ch ? (give ? "Gave " : "Took ") + name + (give ? " to " : " from ") + profile.getName() + where
                : profile.getName() + (give ? " has " : " does not have ") + name + where), true);
        return changed ? 1 : 0;
    }

    public static LiteralArgumentBuilder<CommandSourceStack> quest() {
        return Commands.literal("quest")
                .then(questVerb("start", (p, q) -> Quests.start(p, q, true) ? "Started " + q : q + " is running already or does not exist"))
                .then(questVerb("finish", (p, q) -> Quests.finish(p, q, true) ? "Finished " + q + ", rewards given" : q + " is finished already or does not exist"))
                .then(questVerb("reset", (p, q) -> Quests.reset(p, q) ? "Forgot " + q + " (what it gave stays)" : "No " + q + " to forget"))
                .then(Commands.literal("advance").then(Commands.argument("player", GameProfileArgument.gameProfile())
                        .then(Commands.argument("quest", StringArgumentType.word()).suggests(QUESTS)
                                .executes(c -> advance(c, null, 0))
                                .then(Commands.argument("task", StringArgumentType.word())
                                        .executes(c -> advance(c, StringArgumentType.getString(c, "task"), 1))
                                        .then(Commands.argument("amount", LongArgumentType.longArg(1))
                                                .executes(c -> advance(c, StringArgumentType.getString(c, "task"), LongArgumentType.getLong(c, "amount"))))))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> questVerb(String verb, BiFunction<ServerPlayer, String, String> does) {
        return Commands.literal(verb).then(Commands.argument("player", GameProfileArgument.gameProfile())
                .then(Commands.argument("quest", StringArgumentType.word()).suggests(QUESTS).executes(c -> {
                    ServerPlayer p = online(c);
                    if (p == null) return 0;
                    String said = does.apply(p, quest(c));
                    c.getSource().sendSuccess(() -> Component.literal(said + " for " + p.getGameProfile().getName()), true);
                    return 1;
                })));
    }

    private static int advance(CommandContext<CommandSourceStack> c, String task, long amount) throws CommandSyntaxException {
        ServerPlayer p = online(c);
        if (p == null) return 0;
        String q = quest(c);
        boolean any = Quests.advance(p, q, task, amount);
        c.getSource().sendSuccess(() -> Component.literal(any ? "Counted " + q + (task == null ? ": every counted task is done" : " " + task + " on by " + amount) + " for " + p.getGameProfile().getName()
                : "Nothing to count: " + q + " does not run, or the task is done, not counted by the server (have, explore, counter) or not there"), true);
        return any ? 1 : 0;
    }

    public static LiteralArgumentBuilder<CommandSourceStack> counter(String what) {
        return Commands.literal(what).then(Commands.argument("player", GameProfileArgument.gameProfile())
                .then(Commands.argument("name", StringArgumentType.word())
                        .then(Commands.argument("amount", LongArgumentType.longArg()).executes(c -> {
                            ServerPlayer p = online(c);
                            if (p == null) return 0;
                            String name = StringArgumentType.getString(c, "name");
                            long add = LongArgumentType.getLong(c, "amount");
                            long now = what.equals("counter") ? Quests.counter(p, name, add) : Quests.points(p, name, add);
                            c.getSource().sendSuccess(() -> Component.literal((what.equals("counter") ? "Counter " : "Points ") + name + " of " + p.getGameProfile().getName() + ": " + now), true);
                            return 1;
                        }))));
    }

    /** Counts a catch of that animal for the player, as the item that catches does: for support, and to try a catch task before the item exists. */
    public static LiteralArgumentBuilder<CommandSourceStack> caught() {
        return Commands.literal("caught").then(Commands.argument("player", GameProfileArgument.gameProfile())
                .then(Commands.argument("animal", net.minecraft.commands.arguments.EntityArgument.entity()).executes(c -> {
                    ServerPlayer p = online(c);
                    if (p == null) return 0;
                    net.minecraft.world.entity.Entity animal = net.minecraft.commands.arguments.EntityArgument.getEntity(c, "animal");
                    boolean counted = Quests.caught(p, animal);
                    c.getSource().sendSuccess(() -> Component.literal(counted ? "Counted a catch of " + animal.getType().getDescription().getString() + " for " + p.getGameProfile().getName()
                            : p.getGameProfile().getName() + " caught this " + animal.getType().getDescription().getString() + " before; it counts once"), true);
                    return counted ? 1 : 0;
                })));
    }

    public static LiteralArgumentBuilder<CommandSourceStack> reset() {
        return Commands.literal("reset").then(Commands.argument("player", GameProfileArgument.gameProfile()).executes(c -> {
            GameProfile profile = profile(c);
            ServerPlayer p = c.getSource().getServer().getPlayerList().getPlayer(profile.getId());
            String kept = "reset-" + System.currentTimeMillis();
            if (p != null) {
                Talks.left(p);
                States.reset(p, kept);
                Unlocks.sync(p);
                Quests.joined(p);
                de.kronwerke.core.lock.LockedItems.audit(p);
            } else {
                PlayerState old = States.offline(c.getSource().getServer(), profile.getId());
                if (!old.empty()) States.keep(c.getSource().getServer(), profile.getId(), old, kept);
                PlayerState fresh = new PlayerState();
                fresh.season = old.season;
                States.writeOffline(c.getSource().getServer(), profile.getId(), fresh);
            }
            c.getSource().sendSuccess(() -> Component.literal(profile.getName() + " starts empty in the village" + (p != null ? "" : " (not on this server" + elsewhere(c, profile) + "; written to the file)")
                    + "; the old state is kept beside it as " + profile.getId() + "." + kept + ".json"), true);
            return 1;
        }));
    }
}
