package de.kronwerke.core.npc;

import java.util.List;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;

import de.kronwerke.core.village.Village;
import de.kronwerke.core.village.VillageCommand;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Puts the villagers of the spawn into the world and tells them what to play, for whoever
 * builds the spawn: {@code /kwnpc spawn <kind>} where you stand, facing the way you face,
 * {@code /kwnpc act <line:name|anim:name>} for the nearest one (a line without a movement of
 * its own is said over what the figure does), {@code /kwnpc remove} takes the nearest one away
 * again. {@code reload} and {@code pull} read or fetch everything in kronwerke/npc again, on
 * every server of the network; what a player has done for the villagers is looked at and set
 * with the commands of village/VillageCommand.
 */
public final class NpcCommand {
    private NpcCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("kwnpc").requires(s -> s.hasPermission(2))
                .then(Commands.literal("spawn").then(Commands.argument("kind", StringArgumentType.word()).executes(c -> {
                    CommandSourceStack s = c.getSource();
                    NpcEntity npc = NpcEntities.NPC.get().create(s.getLevel());
                    if (npc == null) return 0;
                    Vec3 at = s.getPosition();
                    npc.kind(StringArgumentType.getString(c, "kind"));
                    npc.moveTo(at.x, at.y, at.z, s.getRotation().y, 0);
                    s.getLevel().addFreshEntity(npc);
                    s.sendSuccess(() -> Component.literal("Placed " + npc.kind()), true);
                    return 1;
                })))
                .then(Commands.literal("act").then(Commands.argument("what", StringArgumentType.greedyString()).executes(c -> {
                    NpcEntity npc = nearest(c.getSource());
                    if (npc == null) return 0;
                    npc.act(StringArgumentType.getString(c, "what"));
                    return 1;
                })))
                .then(Commands.literal("reload").executes(c -> {
                    int n = NpcStore.reload(c.getSource().getServer());
                    c.getSource().sendSuccess(() -> Component.literal("Villagers: " + n + " files for the games" + Village.summary() + "; read again and told to every game"), true);
                    for (String problem : Village.data().problems()) c.getSource().sendFailure(Component.literal(problem));
                    Village.tellOthers("reload", "");
                    return n;
                }))
                .then(Commands.literal("pull").then(Commands.argument("set", StringArgumentType.word()).executes(c -> {
                    CommandSourceStack s = c.getSource();
                    String set = StringArgumentType.getString(c, "set");
                    s.sendSuccess(() -> Component.literal("Villagers: fetching set " + set), true);
                    NpcStore.pull(s.getServer(), set, said -> s.sendSuccess(() -> Component.literal(said), true));
                    Village.tellOthers("pull", set);
                    return 1;
                })))
                .then(VillageCommand.state())
                .then(VillageCommand.unlock())
                .then(VillageCommand.quest())
                .then(VillageCommand.counter("counter"))
                .then(VillageCommand.counter("points"))
                .then(VillageCommand.caught())
                .then(VillageCommand.reset())
                .then(Commands.literal("remove").executes(c -> {
                    NpcEntity npc = nearest(c.getSource());
                    if (npc == null) return 0;
                    npc.discard();
                    c.getSource().sendSuccess(() -> Component.literal("Removed " + npc.kind()), true);
                    return 1;
                })));
    }

    private static NpcEntity nearest(CommandSourceStack s) {
        Vec3 at = s.getPosition();
        List<NpcEntity> found = s.getLevel().getEntitiesOfClass(NpcEntity.class, new AABB(at, at).inflate(48));
        NpcEntity best = null;
        for (NpcEntity e : found) if (best == null || e.distanceToSqr(at) < best.distanceToSqr(at)) best = e;
        if (best == null) s.sendFailure(Component.literal("No villager within 48 blocks"));
        return best;
    }
}
