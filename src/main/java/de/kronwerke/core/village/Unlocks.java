package de.kronwerke.core.village;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.Text;
import de.kronwerke.core.lock.LockIndex;
import de.kronwerke.core.village.logic.LockRule;
import de.kronwerke.core.village.logic.PlayerState;
import de.kronwerke.core.village.logic.Texts;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Unlocks per player beside the stage for all: the locks of village/locks.json asked for one
 * player, and granting and taking an unlock. The enforcing is the stage locks' own
 * (lock/LockedItems, LockedAccessories, LockedDimensions): they ask here as well.
 *
 * Without lock data nothing is locked and nothing is looked at.
 */
public final class Unlocks {
    private static volatile LockIndex index = LockIndex.EMPTY;

    private Unlocks() {
    }

    /** Whether there is any lock at all. */
    public static boolean active() {
        return !index.empty();
    }

    /** The lock that keeps the player from using the stack, or null. */
    public static LockRule locking(ServerPlayer p, ItemStack stack) {
        LockIndex i = index;
        if (i.empty() || stack.isEmpty()) return null;
        return i.locking(stack, States.of(p).unlocks);
    }

    /** The lock that keeps the player out of the dimension, or null. Creative players and spectators walk in, as with stages. */
    public static LockRule lockingDimension(ServerPlayer p, ResourceLocation dimension) {
        LockIndex i = index;
        if (i.empty() || p.isCreative() || p.isSpectator()) return null;
        return i.lockingDimension(dimension, States.of(p).unlocks);
    }

    /** The locks were read again: every game is told, and what a game worked out is forgotten there. */
    static void rebuild(MinecraftServer server) {
        if (server != null) LockIndex.registries = server::registryAccess;
        LockIndex fresh = new LockIndex(Village.data().locks());
        index = fresh;
        // one line per lock, so a slip in the data (a mod id spelt wrong) shows in the log at once
        for (LockRule r : fresh.rules()) {
            if (r.feature()) {
                KronwerkeCore.LOGGER.info("village: feature {} (lifted by {}): read by name, catches nothing", r.id(), r.unlock());
                continue;
            }
            int items = r.hasItems() ? fresh.caught(r) : 0;
            KronwerkeCore.LOGGER.info("village: lock {} (lifted by {}): {} items, {} dimensions{}{}", r.id(), r.unlock(), items, r.dimensions().size(),
                    r.hasEnchant() ? ", enchantments above level " + r.enchantAbove() : "",
                    r.hasComponent() ? ", " + r.component().id() + " of " + String.join(", ", r.component().values()) : "");
            if (r.hasItems() && items == 0) KronwerkeCore.LOGGER.warn("village: lock {} names items, but none of this server's items is among them", r.id());
            if (r.hasComponent()) {
                for (String c : java.util.stream.Stream.concat(java.util.stream.Stream.of(r.component().id()), r.component().inside().stream()).toList()) {
                    ResourceLocation type = ResourceLocation.tryParse(c);
                    if (type == null || !net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE.containsKey(type))
                        KronwerkeCore.LOGGER.warn("village: lock {} names the data component {}, which this server does not know", r.id(), c);
                }
            }
            if (server == null) continue;
            for (String d : r.dimensions()) {
                ResourceLocation dim = ResourceLocation.tryParse(d);
                boolean known = dim != null && (server.registryAccess().registryOrThrow(Registries.LEVEL_STEM).containsKey(dim)
                        || server.levelKeys().stream().anyMatch(k -> k.location().equals(dim)));
                if (!known)
                    KronwerkeCore.LOGGER.warn("village: lock {} names the dimension {}, which this server does not know", r.id(), d);
            }
        }
        if (server != null) for (ServerPlayer p : server.getPlayerList().getPlayers()) sync(p);
    }

    /** The tags came anew (a data pack reload): which locks catch an item is worked out again. */
    static void tagsChanged() {
        index.forget();
    }

    /** Tells the player's game every lock and what the player has unlocked. */
    public static void sync(ServerPlayer p) {
        JsonObject o = new JsonObject();
        JsonArray locks = new JsonArray();
        JsonObject names = new JsonObject();
        Village.Data data = Village.data();
        for (LockRule r : index.rules()) {
            if (r.feature()) continue;              // catches nothing a game could show
            locks.add(r.toJson());
            if (!r.from().isEmpty() && data.names().containsKey(r.from())) names.add(r.from(), data.names().get(r.from()));
        }
        o.add("locks", locks);
        o.add("names", names);
        JsonArray has = new JsonArray();
        States.of(p).unlocks.forEach(has::add);
        o.add("unlocks", has);
        PacketDistributor.sendToPlayer(p, new VillageNet.Locks(VillageNet.pack(o)));
    }

    /** Gives the player an unlock. It holds at once: the game is told, and it tells EMI. False if the player had it. */
    public static boolean grant(ServerPlayer p, String name) {
        PlayerState s = States.of(p);
        if (!s.unlocks.add(name)) return false;
        States.changed(p);
        sync(p);
        LockRule r = Village.data().lockOf(name);
        String lang = lang(p);
        String what = r == null ? name : Texts.pick(r.name(), lang);
        p.sendSystemMessage(Text.t("unlock.granted", "Freigeschaltet: %s", Component.literal(what.isEmpty() ? name : what).withStyle(ChatFormatting.GOLD)).withStyle(ChatFormatting.GREEN));
        return true;
    }

    /** Takes an unlock away again. False if the player did not have it. */
    public static boolean take(ServerPlayer p, String name) {
        PlayerState s = States.of(p);
        if (!s.unlocks.remove(name)) return false;
        States.changed(p);
        sync(p);
        de.kronwerke.core.lock.LockedItems.audit(p);
        return true;
    }

    static String lang(ServerPlayer p) {
        return Texts.lang(p.clientInformation().language());
    }

    /** "Learn this from: Sorceress. Help the sorceress and she opens the way." for a lock, in the player's language. */
    public static MutableComponent why(ServerPlayer p, LockRule r) {
        String lang = lang(p);
        String sentence = Texts.pick(r.text(), lang);
        MutableComponent out = r.from().isEmpty() ? Text.t("unlock.locked", "Noch gesperrt.")
                : Text.t("unlock.from", "Das lernst du bei: %s.", Component.literal(Village.data().name(r.from(), lang)).withStyle(ChatFormatting.GOLD));
        if (!sentence.isEmpty()) out.append(" ").append(Component.literal(sentence));
        return out;
    }
}
