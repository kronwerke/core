package de.kronwerke.core.event;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import com.mojang.brigadier.context.CommandContext;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.Text;
import de.kronwerke.core.event.logic.EventData;
import de.kronwerke.core.event.logic.Hunt;
import de.kronwerke.core.event.logic.Hunt.Runner;
import de.kronwerke.core.event.logic.Puzzle;
import de.kronwerke.core.village.logic.Texts;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/**
 * /kw event try: two people at one station, without the evening. They stand at it at once (no
 * train), also somebody on the exclude list or in creative, and play it as it is on the evening.
 * When it is won, skipped or stopped they are back where they were, with the inventory and the
 * game mode they had, the station is put back, and the hunt is where it was before: not started.
 *
 * <p>What a player had is kept in their own data until it is given back, so it survives a player
 * who leaves in the middle and a server that stops: they get it at their next join.
 */
final class EventTry {
    private static final String KEPT = "kronwerke_try";
    /** How long the group still sees that it won before it is brought back, in ticks. */
    private static final int AFTER = 120;

    private static final List<UUID> who = new ArrayList<>();
    private static String station = "";
    private static int began, over;
    private static int solved;
    private static boolean wasStopped;

    private EventTry() {
    }

    static boolean on() {
        return !who.isEmpty();
    }

    static boolean in(ServerPlayer p) {
        return who.contains(p.getUUID());
    }

    static void clear() {
        who.clear();
        over = 0;
    }

    // ---- the command ----

    /** Station "09" or "09.3" (its third variant). */
    static int start(CommandContext<CommandSourceStack> c, String where, ServerPlayer a, ServerPlayer b) {
        CommandSourceStack s = c.getSource();
        if (!EventMode.on()) return fail(s, "Keine Jagd auf diesem Server.");
        Hunt h = EventMode.hunt();
        if (on()) return fail(s, "Es wird gerade Station " + station + " ausprobiert. Beenden: /kw event try stop");
        if (EventTour.running()) return fail(s, "Es läuft ein Testlauf. Beenden: /kw event test run stop");
        if (!EventMode.stopped() && (h.phase() == Hunt.Phase.SPREAD || h.phase() == Hunt.Phase.FINALE)) return fail(s, "Die Jagd läuft. Erst /kw event reset, dann ausprobieren.");
        if (a == b) return fail(s, "Es braucht zwei verschiedene Spieler.");
        String[] w = where.split("\\.", 2);
        String id = w[0].length() == 1 ? "0" + w[0] : w[0];
        EventData.Station st = h.data().station(id);
        if (st == null) return fail(s, "Station " + id + " gibt es nicht.");
        int variants = st.riddles().get(0).variants().size(), variant = -1;
        if (w.length > 1) {
            if (!w[1].matches("[0-9]{1,3}") || Integer.parseInt(w[1]) < 1 || Integer.parseInt(w[1]) > variants) return fail(s, "Station " + id + " hat die Varianten 1 bis " + variants + ".");
            variant = Integer.parseInt(w[1]) - 1;
        }
        wasStopped = EventMode.stopped();
        for (ServerPlayer p : List.of(a, b)) keep(p);
        who.add(a.getUUID());
        who.add(b.getUUID());
        station = id;
        over = 0;
        solved = 0;
        // the others on the server are no part of it until it is over
        for (ServerPlayer p : List.copyOf(s.getServer().getPlayerList().getPlayers())) if (!in(p)) EventMode.left(p);
        EventMode.reset();
        if (variant >= 0) Puzzle.NAMED.put(id, variant);
        String why = EventMode.tryOut(List.of(a.getUUID().toString(), b.getUUID().toString()), id);
        Puzzle.NAMED.remove(id);
        if (why != null) {
            end(s.getServer(), null);
            return fail(s, "Das ging nicht: " + why);
        }
        began = s.getServer().getTickCount();
        for (ServerPlayer p : List.of(a, b)) {
            p.sendSystemMessage(Text.t("event.try.begin", "Probe: Station %s, %s. Es zählt nichts. Fertig, sobald ihr es gelöst habt, oder mit %s.", id,
                    Component.literal(Texts.pick(st.name(), EventMode.lang(p))).withStyle(ChatFormatting.GOLD), Component.literal("/kw event try stop").withStyle(ChatFormatting.WHITE))
                    .withStyle(ChatFormatting.AQUA));
        }
        s.sendSuccess(() -> Component.literal("Station " + id + " mit " + a.getGameProfile().getName() + " und " + b.getGameProfile().getName() + ". Beenden: /kw event try stop"), true);
        return 1;
    }

    static int stop(CommandContext<CommandSourceStack> c) {
        if (!on()) return fail(c.getSource(), "Es wird gerade nichts ausprobiert.");
        end(c.getSource().getServer(), Text.t("event.try.stopped", "Probe beendet. Alles ist wieder wie vorher."));
        c.getSource().sendSuccess(() -> Component.literal("Probe beendet, Station " + station + " ist zurückgesetzt."), true);
        return 1;
    }

    private static int fail(CommandSourceStack s, String why) {
        s.sendFailure(Component.literal(why));
        return 0;
    }

    // ---- every tick ----

    static void tick(MinecraftServer server) {
        if (!on()) return;
        Hunt h = EventMode.hunt();
        int t = server.getTickCount();
        if (h == null || h.phase() != Hunt.Phase.SPREAD) {
            end(server, Text.t("event.try.stopped", "Probe beendet. Alles ist wieder wie vorher."));
            return;
        }
        if (over > 0) {
            if (t < over) return;
            int s = (over - AFTER - began) / 20;
            String time = String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
            end(server, solved > 0 ? Text.t("event.try.won", "Geschafft! Station %s gelöst in %s Minuten. Alles ist zurückgesetzt, und du bist wieder da, wo du warst.", station, time)
                    : Text.t("event.try.over", "Station %s ist zu Ende, ohne dass ihr sie gelöst habt. Alles ist zurückgesetzt.", station));
            return;
        }
        for (UUID id : who) {
            Runner r = h.runner(id.toString());
            if (server.getPlayerList().getPlayer(id) == null || r == null || !r.online()) {
                end(server, Text.t("event.try.lost", "Dein Partner ist weg, die Probe ist beendet. Alles ist zurückgesetzt."));
                return;
            }
            solved = Math.max(solved, r.solved());
            if (r.meeting() == null) over = t + AFTER;
        }
    }

    private static void end(MinecraftServer server, Component say) {
        List<UUID> back = List.copyOf(who);
        who.clear();
        over = 0;
        for (UUID id : back) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) continue;
            EventMode.left(p);
            // before the reset: who watches or is in creative is not taken into the hunt by it
            p.setGameMode(GameType.byName(own(p).getCompound(KEPT).getString("mode"), GameType.SURVIVAL));
        }
        EventMode.reset();
        if (wasStopped) EventMode.stop();
        for (UUID id : back) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) continue;
            giveBack(p);
            if (say != null) p.sendSystemMessage(say.copy().withStyle(ChatFormatting.AQUA));
        }
        KronwerkeCore.LOGGER.info("event: the try of station {} is over", station);
    }

    // ---- what they had ----

    private static CompoundTag own(ServerPlayer p) {
        CompoundTag all = p.getPersistentData();
        if (!all.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND)) all.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        return all.getCompound(Player.PERSISTED_NBT_TAG);
    }

    private static void keep(ServerPlayer p) {
        EventMode.closeAll(p);
        CompoundTag t = new CompoundTag();
        t.put("items", p.getInventory().save(new ListTag()));
        t.putInt("slot", p.getInventory().selected);
        t.putString("mode", EventMode.ownMode(p).getName());
        t.putString("dim", p.level().dimension().location().toString());
        t.putDouble("x", p.getX());
        t.putDouble("y", p.getY());
        t.putDouble("z", p.getZ());
        t.putFloat("yaw", p.getYRot());
        t.putFloat("pitch", p.getXRot());
        own(p).put(KEPT, t);
        p.getInventory().clearContent();
        if (p.gameMode.getGameModeForPlayer() != GameType.SURVIVAL) p.setGameMode(GameType.SURVIVAL);
    }

    /** Also at a join: whoever left in the middle of a try, or was on when the server stopped. */
    static void giveBack(ServerPlayer p) {
        if (in(p) || !own(p).contains(KEPT, Tag.TAG_COMPOUND)) return;
        CompoundTag t = own(p).getCompound(KEPT);
        own(p).remove(KEPT);
        EventMode.closeAll(p);
        // the mode first: going into spectator takes a player out of the hunt, and their hands are emptied with it
        p.setGameMode(GameType.byName(t.getString("mode"), GameType.SURVIVAL));
        EventTrains.jump(p, t.getString("dim"), new Vec3(t.getDouble("x"), t.getDouble("y"), t.getDouble("z")), t.getFloat("yaw"), t.getFloat("pitch"), false);
        EventMode.keepHands(p);
        p.getInventory().clearContent();
        p.getInventory().load(t.getList("items", Tag.TAG_COMPOUND));
        p.getInventory().selected = t.getInt("slot");
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(p.getInventory().selected));
        p.inventoryMenu.broadcastFullState();
    }
}
