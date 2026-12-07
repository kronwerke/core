package de.kronwerke.core.village;

import java.util.Map;
import java.util.function.Supplier;

import com.google.gson.JsonElement;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;

import de.kronwerke.core.village.logic.ItemSpec;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * An item as the data names it (logic/ItemSpec) against the game's items, on the server and
 * in a game alike: whether a stack is the item a task or a condition asks for, the stack a
 * reward gives or the journal draws, and a data component's value as its codec writes it.
 * Everything that reads or writes a component for the village goes through here (tasks,
 * conditions, rewards, the journal's pictures, locks by component), so a value is compared
 * in one form everywhere.
 */
public final class ItemSpecs {
    /** The registries of the server a game is connected to; set by the game. A server uses its own. */
    public static volatile Supplier<HolderLookup.Provider> client = () -> null;

    private ItemSpecs() {
    }

    /** JSON with the registries at hand, so a component that names a registry entry (an enchantment, a potion) reads and writes. */
    private static DynamicOps<JsonElement> ops() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        HolderLookup.Provider lookup = server != null ? server.registryAccess() : client.get();
        return lookup == null ? JsonOps.INSTANCE : RegistryOps.create(JsonOps.INSTANCE, lookup);
    }

    /** The data component of that id, or null. */
    public static DataComponentType<?> type(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl == null ? null : BuiltInRegistries.DATA_COMPONENT_TYPE.get(rl);
    }

    /** A component's value as its codec writes it, or null for a component that is not written (or cannot be). */
    @SuppressWarnings("unchecked")
    public static <T> JsonElement write(DataComponentType<T> type, Object value) {
        if (value == null || type.codec() == null) return null;
        return type.codec().encodeStart(ops(), (T) value).result().orElse(null);
    }

    /** Sets a component on a stack from its written value; a value that does not read is left out. Returns whether it was set. */
    private static <T> boolean read(DataComponentType<T> type, JsonElement value, ItemStack stack) {
        if (type.codec() == null) return false;
        T read = type.codec().parse(ops(), value).result().orElse(null);
        if (read == null) return false;
        stack.set(type, read);
        return true;
    }

    /** Whether a stack is the item a spec names: the id or the #tag, and every component the spec asks for with that value. */
    public static boolean matches(ItemStack stack, String spec) {
        if (stack.isEmpty()) return false;
        ItemSpec s;
        try {
            s = ItemSpec.of(spec);
        } catch (IllegalArgumentException e) {
            return false;
        }
        if (s.tag()) {
            ResourceLocation tag = ResourceLocation.tryParse(s.id());
            if (tag == null || !stack.is(TagKey.create(Registries.ITEM, tag))) return false;
        } else if (!BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(s.id())) {
            return false;
        }
        for (Map.Entry<String, JsonElement> c : s.components().entrySet()) {
            DataComponentType<?> type = type(c.getKey());
            if (type == null || !ItemSpec.same(c.getValue(), write(type, stack.get(type)))) return false;
        }
        return true;
    }

    /**
     * One of the item a spec names, with the components it names set: what a reward gives and
     * what the journal draws and names. Null for a tag, for an item this game does not have
     * and for a spec that does not read. A component this game does not know is left out.
     */
    public static ItemStack stack(String spec) {
        ItemSpec s;
        try {
            s = ItemSpec.of(spec);
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (s.tag()) return null;
        ResourceLocation id = ResourceLocation.tryParse(s.id());
        Item item = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
        if (item == null) return null;
        ItemStack stack = new ItemStack(item);
        for (Map.Entry<String, JsonElement> c : s.components().entrySet()) {
            DataComponentType<?> type = type(c.getKey());
            if (type != null) read(type, c.getValue(), stack);
        }
        return stack;
    }

    /** What a spec that names components leaves unset on a stack made from it: for the log, when the data is read. Empty when all is well. */
    public static String unread(String spec) {
        ItemSpec s;
        try {
            s = ItemSpec.of(spec);
        } catch (IllegalArgumentException e) {
            return e.getMessage();
        }
        if (s.tag() || !s.hasComponents()) return "";
        ItemStack stack = stack(spec);
        if (stack == null) return "";
        for (Map.Entry<String, JsonElement> c : s.components().entrySet()) {
            DataComponentType<?> type = type(c.getKey());
            if (type == null) return "the data component " + c.getKey() + " is not known here";
            if (!ItemSpec.same(c.getValue(), write(type, stack.get(type)))) return "the value of " + c.getKey() + " does not read: " + c.getValue();
        }
        return "";
    }
}
