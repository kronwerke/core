package de.kronwerke.core.village;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.npc.NpcEntity;
import de.kronwerke.core.village.logic.Cond;
import de.kronwerke.core.village.logic.TalkDef;
import de.kronwerke.core.village.logic.Texts;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The conversations with the villagers. The server holds each one: where in the villager's
 * graph a player is, which choices that player is offered, and what a node or a choice
 * does. A game is sent the line to show and answers with "go on", the number of a choice
 * or "leave"; an answer that was not offered is ignored.
 *
 * A conversation is one player's own. The movement and a recorded line are the figure's,
 * seen and heard by everybody near; while somebody else's recorded line runs, another
 * player's line is shown without its voice instead of cutting the first one off.
 */
public final class Talks {
    /** One player's conversation. */
    private static final class Session {
        final int npc;
        final String kind;
        final int serial;
        String node = "";
        List<TalkDef.Choice> offered = List.of();
        /** The start of the figure's act this conversation set off, or -1. */
        int spoke = -1;

        Session(int npc, String kind, int serial) {
            this.npc = npc;
            this.kind = kind;
            this.serial = serial;
        }
    }

    private static final Map<UUID, Session> OPEN = new HashMap<>();
    private static int serials;

    private Talks() {
    }

    /** A click on a villager. False when its kind has no conversation: the figure then plays its greeting as before. */
    public static boolean open(ServerPlayer p, NpcEntity npc) {
        TalkDef def = Village.data().talks().get(npc.kind());
        // a talk task is met by a click on a villager that only greets as well, or nobody could pay it a visit
        if (def == null) {
            Quests.talkedTo(p, npc.kind());
            return false;
        }
        Session old = OPEN.get(p.getUUID());
        if (old != null) {
            if (old.npc == npc.getId()) return true;            // a second click while the box is up
            end(p, old, "");
        }
        Session s = new Session(npc.getId(), npc.kind(), ++serials);
        OPEN.put(p.getUUID(), s);
        Quests.talkedTo(p, npc.kind());
        Quests.Facts f = Quests.facts(p);
        String first = null;
        for (TalkDef.Start st : def.start()) {
            if (Cond.holds(st.cond(), f)) {
                first = st.go();
                break;
            }
        }
        if (first == null) {
            end(p, s, "");
            return true;
        }
        show(p, s, npc, def, first);
        return true;
    }

    private static NpcEntity npc(ServerPlayer p, Session s) {
        Entity e = p.serverLevel().getEntity(s.npc);
        return e instanceof NpcEntity n && !n.isRemoved() && n.kind().equals(s.kind) ? n : null;
    }

    private static void show(ServerPlayer p, Session s, NpcEntity npc, TalkDef def, String nodeId) {
        TalkDef.Node node = def.nodes().get(nodeId);
        if (node == null) {
            end(p, s, "");
            return;
        }
        s.node = nodeId;
        effects(p, npc, node.effects());
        Village.Data data = Village.data();
        String lang = Unlocks.lang(p);
        Quests.Facts f = Quests.facts(p);
        List<TalkDef.Choice> offered = new ArrayList<>();
        for (TalkDef.Choice c : node.choices()) if (Cond.holds(c.cond(), f)) offered.add(c);
        s.offered = offered;

        // the German text of a recorded line is the recording's, unless the node says otherwise
        String text = !node.line().isEmpty() && lang.equals("de") && !Texts.has(node.text(), "de") ? data.line(s.kind, node.line()) : Texts.pick(node.text(), lang);
        if (text.isEmpty() && !node.line().isEmpty()) text = data.line(s.kind, node.line());

        boolean ours = s.spoke >= 0 && npc.actStart() == s.spoke;
        boolean othersLine = npc.act().startsWith("line:") && npc.busy() && !ours;
        int spoken = -1;
        if (!node.line().isEmpty()) {
            if (!othersLine) {
                npc.act("line:" + node.line());
                spoken = s.spoke = npc.actStart();
            }
        } else if (!othersLine) {
            if (!node.anim().isEmpty()) {
                npc.act("anim:" + node.anim());
                s.spoke = npc.actStart();
            } else if (ours && npc.act().startsWith("line:") && npc.busy()) {
                npc.act("");                                    // the line before is cut off by going on
                s.spoke = -1;
            }
        }
        npc.attend(200);

        JsonObject o = new JsonObject();
        o.addProperty("serial", s.serial);
        o.addProperty("npc", s.npc);
        o.addProperty("kind", s.kind);
        o.addProperty("name", data.name(s.kind, lang));
        o.addProperty("text", text);
        o.addProperty("line", spoken >= 0 ? node.line() : "");
        o.addProperty("start", spoken);
        JsonArray choices = new JsonArray();
        for (TalkDef.Choice c : offered) choices.add(Texts.pick(c.text(), lang));
        o.add("choices", choices);
        o.addProperty("more", !node.next().isEmpty());
        PacketDistributor.sendToPlayer(p, new VillageNet.Say(VillageNet.pack(o)));
    }

    /** What the player's game answered. */
    static void act(ServerPlayer p, VillageNet.Act a) {
        Session s = OPEN.get(p.getUUID());
        if (s == null || s.serial != a.serial()) return;
        NpcEntity npc = npc(p, s);
        TalkDef def = Village.data().talks().get(s.kind);
        TalkDef.Node node = def == null ? null : def.nodes().get(s.node);
        if (npc == null || node == null || a.what() == VillageNet.Act.LEAVE) {
            end(p, s, "");
            return;
        }
        if (a.what() == VillageNet.Act.NEXT) {
            if (!s.offered.isEmpty()) return;                   // an answer is wanted, not a click
            if (node.next().isEmpty()) end(p, s, "");
            else show(p, s, npc, def, node.next());
        } else if (a.what() == VillageNet.Act.CHOOSE) {
            if (a.index() < 0 || a.index() >= s.offered.size()) return;
            TalkDef.Choice c = s.offered.get(a.index());
            effects(p, npc, c.effects());
            if (c.journal()) end(p, s, s.kind);
            else if (c.go().isEmpty()) end(p, s, "");
            else show(p, s, npc, def, c.go());
        }
    }

    private static void end(ServerPlayer p, Session s, String journal) {
        OPEN.remove(p.getUUID(), s);
        NpcEntity npc = npc(p, s);
        // a line this conversation set off does not go on talking to nobody
        if (npc != null && s.spoke >= 0 && npc.actStart() == s.spoke && npc.act().startsWith("line:") && npc.busy()) npc.act("");
        PacketDistributor.sendToPlayer(p, new VillageNet.End(s.serial, journal));
    }

    /** Every tick: a conversation ends when the player walked away, left the world or the villager is gone. */
    static void tick(MinecraftServer server) {
        if (OPEN.isEmpty()) return;
        double reach = Village.data().reach();
        for (Map.Entry<UUID, Session> e : new ArrayList<>(OPEN.entrySet())) {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p == null) {
                OPEN.remove(e.getKey());
                continue;
            }
            NpcEntity npc = npc(p, e.getValue());
            if (npc == null || !p.isAlive() || p.distanceToSqr(npc) > reach * reach) end(p, e.getValue(), "");
            else if (server.getTickCount() % 40 == 0) npc.attend(200);
        }
    }

    static void left(ServerPlayer p) {
        Session s = OPEN.remove(p.getUUID());
        if (s == null) return;
        NpcEntity npc = npc(p, s);
        if (npc != null && s.spoke >= 0 && npc.actStart() == s.spoke && npc.act().startsWith("line:") && npc.busy()) npc.act("");
    }

    /** The data changed under the conversations: they end, the next click starts in the new graph. */
    static void closeAll(MinecraftServer server) {
        if (server == null) return;
        for (Map.Entry<UUID, Session> e : new ArrayList<>(OPEN.entrySet())) {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p != null) end(p, e.getValue(), "");
        }
        OPEN.clear();
    }

    /** Runs the effects of a node or a choice (docs/VILLAGE.md, "Effects"). */
    private static void effects(ServerPlayer p, NpcEntity npc, List<JsonObject> effects) {
        for (JsonObject fx : effects) {
            try {
                String key = fx.keySet().iterator().next();
                switch (key) {
                    case "start" -> Quests.start(p, fx.get(key).getAsString(), false);
                    case "hand_in" -> Quests.handIn(p, fx.get(key).getAsString());
                    case "finish" -> Quests.finish(p, fx.get(key).getAsString(), false);
                    case "unlock" -> Unlocks.grant(p, fx.get(key).getAsString());
                    case "anim" -> npc.act("anim:" + fx.get(key).getAsString());
                    case "flag" -> {
                        if (States.of(p).flags.add(fx.get(key).getAsString())) States.changed(p);
                    }
                    case "unflag" -> {
                        if (States.of(p).flags.remove(fx.get(key).getAsString())) States.changed(p);
                    }
                    case "counter" -> Quests.counter(p, fx.getAsJsonObject(key).get("name").getAsString(), fx.getAsJsonObject(key).has("add") ? fx.getAsJsonObject(key).get("add").getAsLong() : 1);
                    case "points" -> Quests.points(p, fx.getAsJsonObject(key).get("name").getAsString(), fx.getAsJsonObject(key).has("add") ? fx.getAsJsonObject(key).get("add").getAsLong() : 1);
                    case "command" -> Quests.command(p, fx.get(key).getAsString());
                    case "give" -> {
                        JsonObject g = fx.getAsJsonObject(key);
                        Item item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(g.get("item").getAsString())).orElse(null);
                        if (item != null) p.getInventory().placeItemBackInInventory(new ItemStack(item, g.has("count") ? g.get("count").getAsInt() : 1));
                    }
                    default -> {
                    }
                }
            } catch (RuntimeException e) {
                KronwerkeCore.LOGGER.warn("village: the effect {} of {} failed: {}", fx, npc.kind(), e.toString());
            }
        }
    }
}
