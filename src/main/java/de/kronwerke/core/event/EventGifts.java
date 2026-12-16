package de.kronwerke.core.event;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import de.kronwerke.core.Text;
import de.kronwerke.core.event.logic.EventData;
import de.kronwerke.core.event.logic.Hunt;
import de.kronwerke.core.event.logic.Names;
import de.kronwerke.core.village.logic.Texts;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * A riddle whose presents are packed by the players: every one of them can be unpacked, filled
 * again, given a name and packed, with the present's own screen. A condition {"gift": "opa",
 * "item": "..."} holds when one of them is packed, holds that and has that person's name on it
 * (Names: small slips do not matter). The moment somebody packs one, everybody there hears and
 * reads whether it is right, and a right one stays closed.
 */
final class EventGifts {
    /** What was last seen at a place: packed, for whom, with what. */
    private static final Map<String, String> seen = new HashMap<>();

    private EventGifts() {
    }

    /** Presents packed a moment ago, and how many looks from now their picture is sent once more. */
    private static final Map<BlockPos, Integer> again = new HashMap<>();

    /**
     * A packed present kept its open look in some players' games although the server had closed
     * it. Its state is sent again: the other one first and then the true one, in one go, so the
     * player's game draws that part of the world anew whatever it believed before.
     */
    private static void show(ServerLevel level, BlockPos pos) {
        BlockState st = level.getBlockState(pos);
        var other = new net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket(pos, packed(st, !packed(st)));
        var real = new net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket(pos, st);
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(pos.getX(), pos.getY(), pos.getZ()) > 64 * 64) continue;
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundBundlePacket(List.of(other, real)));
        }
    }

    static void forget(String station) {
        seen.keySet().removeIf(k -> k.startsWith(station + "|"));
    }

    static boolean has(EventData.Gifts g, EventData.Station s, BlockPos pos) {
        for (JsonArray a : g.places()) if (EventPuzzles.rel(s, a).equals(pos)) return true;
        return false;
    }

    private static boolean packed(BlockState st) {
        for (Property<?> p : st.getProperties()) if (p instanceof BooleanProperty b && p.getName().equals("packed")) return st.getValue(b);
        return false;
    }

    private static BlockState packed(BlockState st, boolean on) {
        for (Property<?> p : st.getProperties()) if (p instanceof BooleanProperty b && p.getName().equals("packed")) return st.setValue(b, on);
        return st;
    }

    private static String recipient(ServerLevel level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        String r = be == null ? "" : be.saveWithoutMetadata(level.registryAccess()).getString("Recipient");
        return r.equals("@e") ? "" : r;
    }

    private static ItemStack inside(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof Container c && c.getContainerSize() > 0 ? c.getItem(0) : ItemStack.EMPTY;
    }

    private static boolean is(ItemStack st, String id) {
        return !st.isEmpty() && BuiltInRegistries.ITEM.getKey(st.getItem()).equals(ResourceLocation.parse(id));
    }

    static boolean holds(ServerLevel level, EventData.Station s, EventData.Gifts g, JsonObject c) {
        for (JsonArray a : g.places()) if (right(level, EventPuzzles.rel(s, a), g, c)) return true;
        return false;
    }

    private static boolean right(ServerLevel level, BlockPos pos, EventData.Gifts g, JsonObject c) {
        return packed(level.getBlockState(pos)) && is(inside(level, pos), c.get("item").getAsString()) && c.get("gift").getAsString().equals(Names.match(recipient(level, pos), g.names()));
    }

    /** Makes the condition true (the check and the stand-ins): a present that is not right for anybody yet is packed with it. */
    static boolean fulfil(ServerLevel level, EventData.Station s, EventData.Gifts g, List<JsonObject> all, JsonObject c) {
        for (JsonArray a : g.places()) {
            BlockPos pos = EventPuzzles.rel(s, a);
            boolean used = false;
            for (JsonObject o : all) used |= o.has("gift") && right(level, pos, g, o);
            if (used) continue;
            return pack(level, pos, new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(c.get("item").getAsString()))), c.get("gift").getAsString());
        }
        return false;
    }

    /** The present at pos closed, with that in it and that written on it. */
    static boolean pack(ServerLevel level, BlockPos pos, ItemStack what, String name) {
        if (!(level.getBlockEntity(pos) instanceof Container box)) return false;
        if (what != null) box.setItem(0, what);
        label(level, pos, name);
        level.setBlock(pos, packed(level.getBlockState(pos), true), 3);
        return true;
    }

    private static void label(ServerLevel level, BlockPos pos, String name) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) return;
        CompoundTag t = be.saveWithoutMetadata(level.registryAccess());
        for (String k : List.of("Recipient", "Sender", "Description")) t.remove(k);
        if (!name.isEmpty()) t.putString("Recipient", name);
        be.loadWithComponents(t, level.registryAccess());
        be.setChanged();
        level.sendBlockUpdated(pos, be.getBlockState(), be.getBlockState(), 3);
    }

    /**
     * A right click on one of them. A packed one is unpacked by anybody, whoever's name is on it
     * (the mod lets only the one named open it); a right one stays closed. Returns false for an
     * open one: its own screen opens.
     */
    static boolean click(ServerPlayer p, EventData.Station s, Hunt.Meeting m, BlockPos pos) {
        ServerLevel level = p.serverLevel();
        if (!packed(level.getBlockState(pos))) return false;
        EventData.Gifts g = m.riddle().extra().gifts();
        for (JsonObject c : m.puzzle().conditions()) {
            if (!c.has("gift") || !right(level, pos, g, c)) continue;
            p.displayClientMessage(Text.t("event.gift.done", "Fertig: Das ist das Geschenk für %s.", person(g, c.get("gift").getAsString(), p)), true);
            return true;
        }
        ItemStack in = level.getBlockEntity(pos) instanceof Container box ? box.removeItemNoUpdate(0) : ItemStack.EMPTY;
        label(level, pos, "");
        level.setBlock(pos, packed(level.getBlockState(pos), false), 3);
        level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.6f, 1.2f);
        if (in.isEmpty()) return true;
        p.displayClientMessage(Text.t("event.present", "Ausgepackt: %s", in.getHoverName().copy().withStyle(ChatFormatting.GOLD)), true);
        if (!p.getInventory().add(in)) p.drop(in, false);
        return true;
    }

    /** Looked at with the box: what was packed since the last look is answered. */
    static void look(ServerLevel level, EventData.Station s, Hunt.Meeting m) {
        EventData.Gifts g = m.riddle().extra().gifts();
        if (g == null) return;
        List<JsonObject> all = m.puzzle().conditions();
        for (JsonArray a : g.places()) {
            BlockPos pos = EventPuzzles.rel(s, a);
            Integer left = again.remove(pos);
            if (left != null) {
                show(level, pos);
                if (left > 1) again.put(pos, left - 1);
            }
            String key = s.id() + "|" + pos.toShortString();
            boolean closed = packed(level.getBlockState(pos));
            String name = closed ? recipient(level, pos) : "";
            ItemStack in = closed ? inside(level, pos) : ItemStack.EMPTY;
            String now = closed + "|" + name + "|" + (in.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(in.getItem()));
            String was = seen.put(key, now);
            // as they lay there when the visit began: nobody packed those
            if (was == null || was.equals(now) || !closed) continue;
            again.put(pos, 4);
            String who = Names.match(name, g.names());
            boolean right = false, done = false;
            int n = 0, of = 0;
            for (JsonObject c : all) {
                if (!c.has("gift")) continue;
                of++;
                if (holds(level, s, g, c)) n++;
                if (!c.get("gift").getAsString().equals(who)) continue;
                right = right(level, pos, g, c);
                done = !right && holds(level, s, g, c);
            }
            for (Hunt.Runner r : m.members()) {
                ServerPlayer p = level.getServer().getPlayerList().getPlayer(UUID.fromString(r.id));
                if (p == null) continue;
                MutableComponent person = person(g, who, p);
                MutableComponent t = right ? Text.t("event.gift.right", "Richtig! Das Geschenk für %s stimmt. %s von %s.", person, n, of)
                        : name.isBlank() ? Text.t("event.gift.noname", "Auf dem Geschenk steht kein Name.")
                        : who == null ? Text.t("event.gift.nobody", "„%s“ steht auf keinem Wunschzettel.", Component.literal(name))
                        : done ? Text.t("event.gift.twice", "%s hat schon das richtige Geschenk.", person)
                        : Text.t("event.gift.wrong", "Für %s ist das nicht das Richtige.", person);
                p.sendSystemMessage(Component.literal("» ").withStyle(ChatFormatting.GOLD).append(t.withStyle(right ? ChatFormatting.GREEN : ChatFormatting.GRAY)));
                p.playNotifySound(right ? SoundEvents.PLAYER_LEVELUP : SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.6f, right ? 1.4f : 1.0f);
            }
            if (right) level.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, 25, 0.4, 0.4, 0.4, 0);
            else level.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5, 8, 0.2, 0.1, 0.2, 0);
        }
    }

    /** The first name of the list is the one the texts use: in the player's language where it differs ({"de": ..., "en": ...}). */
    private static MutableComponent person(EventData.Gifts g, String key, ServerPlayer p) {
        String n = key == null ? "" : Texts.pick(g.shown().get(key), EventMode.lang(p));
        return Component.literal(n == null || n.isEmpty() ? String.valueOf(key) : n).withStyle(ChatFormatting.GOLD);
    }
}
