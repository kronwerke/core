package de.kronwerke.core.lock;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.google.gson.JsonElement;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;

import de.kronwerke.core.village.logic.LockRule;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/**
 * The locks of the village (village/locks.json) in the form they are asked in, on the server
 * and in a game alike: which locks catch an item is worked out once per item and kept, the
 * enchantments and data components are looked at on the stack. Asked for every item in a
 * hand five times a second and for every item a game draws, so an index without locks
 * answers at once.
 */
public final class LockIndex {
    public static final LockIndex EMPTY = new LockIndex(List.of());
    private static final LockRule[] NONE = new LockRule[0];
    /** Past this many written values the cache starts again: values of carrying components (containers) are many and do not repeat. */
    private static final int WRITTEN_MAX = 4096;

    /** The registries a component's codec may need (an enchantment inside a socketed gem); set by the server and by the game. */
    public static volatile java.util.function.Supplier<HolderLookup.Provider> registries = () -> null;

    private final List<LockRule> rules;
    private final List<LockRule> ofItems = new ArrayList<>(), ofEnchants = new ArrayList<>(), ofDimensions = new ArrayList<>(), ofComponents = new ArrayList<>();
    private final Map<Item, LockRule[]> byItem = new ConcurrentHashMap<>();
    /** A component's value as its codec writes it, by component and value: rarities and purities are a handful of objects, asked again and again. */
    private final Map<Written, JsonElement> written = new ConcurrentHashMap<>();
    private final Map<String, java.util.Optional<DataComponentType<?>>> types = new ConcurrentHashMap<>();

    public LockIndex(List<LockRule> rules) {
        this.rules = List.copyOf(rules);
        for (LockRule r : rules) {
            if (r.hasItems()) ofItems.add(r);
            if (r.hasEnchant()) ofEnchants.add(r);
            if (r.hasComponent()) ofComponents.add(r);
            if (!r.dimensions().isEmpty()) ofDimensions.add(r);
        }
    }

    public boolean empty() {
        return rules.isEmpty();
    }

    public List<LockRule> rules() {
        return rules;
    }

    /** The tags changed: which locks catch an item is worked out again when next asked. */
    public void forget() {
        byItem.clear();
    }

    private LockRule[] of(Item item) {
        if (ofItems.isEmpty()) return NONE;
        return byItem.computeIfAbsent(item, i -> {
            String id = BuiltInRegistries.ITEM.getKey(i).toString();
            Holder<Item> holder = i.builtInRegistryHolder();
            List<LockRule> found = new ArrayList<>();
            for (LockRule r : ofItems) {
                if (r.catchesItem(id, tag -> {
                    ResourceLocation t = ResourceLocation.tryParse(tag);
                    return t != null && holder.is(TagKey.create(Registries.ITEM, t));
                })) found.add(r);
            }
            return found.isEmpty() ? NONE : found.toArray(LockRule[]::new);
        });
    }

    /** How many of the game's items a lock catches by its items (not by an enchantment): 0 for a lock with items hints at a slip in the data. */
    public int caught(LockRule rule) {
        int n = 0;
        for (Item item : BuiltInRegistries.ITEM) {
            for (LockRule r : of(item)) if (r == rule) n++;
        }
        return n;
    }

    /** The first lock that catches the stack and is not lifted by these unlocks, or null. */
    public LockRule locking(ItemStack stack, Set<String> unlocks) {
        if (rules.isEmpty() || stack.isEmpty()) return null;
        for (LockRule r : of(stack.getItem())) if (!r.lifted(unlocks)) return r;
        for (LockRule r : ofComponents) if (!r.lifted(unlocks) && catchesComponent(r.component(), stack)) return r;
        if (ofEnchants.isEmpty()) return null;
        ItemEnchantments on = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        if (on.isEmpty()) return null;
        for (LockRule r : ofEnchants) {
            if (r.lifted(unlocks)) continue;
            for (Object2IntMap.Entry<Holder<Enchantment>> e : on.entrySet()) {
                Holder<Enchantment> h = e.getKey();
                String id = h.unwrapKey().map(k -> k.location().toString()).orElse("");
                if (r.catchesEnchant(id, e.getIntValue(), tag -> {
                    ResourceLocation t = ResourceLocation.tryParse(tag);
                    return t != null && h.is(TagKey.create(Registries.ENCHANTMENT, t));
                })) return r;
            }
        }
        return null;
    }

    /** Whether the stack's own component holds a locked value, or an item that a carrying component of it holds does. */
    private boolean catchesComponent(LockRule.Held held, ItemStack stack) {
        DataComponentType<?> own = type(held.id());
        if (own != null && stack.has(own) && held.catches(write(own, stack.get(own)))) return true;
        for (String inside : held.inside()) {
            DataComponentType<?> carrier = type(inside);
            if (carrier != null && stack.has(carrier) && held.catchesInside(write(carrier, stack.get(carrier)))) return true;
        }
        return false;
    }

    private DataComponentType<?> type(String id) {
        return types.computeIfAbsent(id, i -> {
            ResourceLocation rl = ResourceLocation.tryParse(i);
            return java.util.Optional.ofNullable(rl == null ? null : BuiltInRegistries.DATA_COMPONENT_TYPE.get(rl));
        }).orElse(null);
    }

    /** The value as the component's codec writes it, or null for a component that is not written (or cannot be). */
    @SuppressWarnings("unchecked")
    private <T> JsonElement write(DataComponentType<T> type, Object value) {
        if (value == null || type.codec() == null) return null;
        Written key = new Written(type, value);
        JsonElement known = written.get(key);
        if (known != null) return known;
        HolderLookup.Provider lookup = registries.get();
        DynamicOps<JsonElement> ops = lookup == null ? JsonOps.INSTANCE : RegistryOps.create(JsonOps.INSTANCE, lookup);
        JsonElement out = type.codec().encodeStart(ops, (T) value).result().orElse(com.google.gson.JsonNull.INSTANCE);
        if (written.size() >= WRITTEN_MAX) written.clear();
        written.put(key, out);
        return out;
    }

    private record Written(DataComponentType<?> type, Object value) {
    }

    /** Whether a lock that hides what it catches (show: hide) holds the item for somebody with these unlocks. */
    public boolean hidden(Item item, Set<String> unlocks) {
        if (rules.isEmpty()) return false;
        for (LockRule r : of(item)) if (r.hide() && !r.lifted(unlocks)) return true;
        return false;
    }

    /** The first lock on the cosmetic that is not lifted, or null: the mirror offers what this answers null for. */
    public LockRule lockingCosmetic(String cosmetic, Set<String> unlocks) {
        for (LockRule r : rules) if (r.catchesCosmetic(cosmetic) && !r.lifted(unlocks)) return r;
        return null;
    }

    /** The first lock on the dimension that is not lifted, or null. */
    public LockRule lockingDimension(ResourceLocation dimension, Set<String> unlocks) {
        if (ofDimensions.isEmpty()) return null;
        String id = dimension.toString();
        for (LockRule r : ofDimensions) if (r.catchesDimension(id) && !r.lifted(unlocks)) return r;
        return null;
    }
}
