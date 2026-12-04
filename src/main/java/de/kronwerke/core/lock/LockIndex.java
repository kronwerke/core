package de.kronwerke.core.lock;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import de.kronwerke.core.village.logic.LockRule;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/**
 * The locks of the village (village/locks.json) in the form they are asked in, on the server
 * and in a game alike: which locks catch an item is worked out once per item and kept, the
 * enchantments are looked at on the stack. Asked for every item in a hand five times a
 * second and for every item a game draws, so an index without locks answers at once.
 */
public final class LockIndex {
    public static final LockIndex EMPTY = new LockIndex(List.of());
    private static final LockRule[] NONE = new LockRule[0];

    private final List<LockRule> rules;
    private final List<LockRule> ofItems = new ArrayList<>(), ofEnchants = new ArrayList<>(), ofDimensions = new ArrayList<>();
    private final Map<Item, LockRule[]> byItem = new ConcurrentHashMap<>();

    public LockIndex(List<LockRule> rules) {
        this.rules = List.copyOf(rules);
        for (LockRule r : rules) {
            if (r.hasItems()) ofItems.add(r);
            if (r.hasEnchant()) ofEnchants.add(r);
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

    /** Whether a lock that hides what it catches (show: hide) holds the item for somebody with these unlocks. */
    public boolean hidden(Item item, Set<String> unlocks) {
        if (rules.isEmpty()) return false;
        for (LockRule r : of(item)) if (r.hide() && !r.lifted(unlocks)) return true;
        return false;
    }

    /** The first lock on the dimension that is not lifted, or null. */
    public LockRule lockingDimension(ResourceLocation dimension, Set<String> unlocks) {
        if (ofDimensions.isEmpty()) return null;
        String id = dimension.toString();
        for (LockRule r : ofDimensions) if (r.catchesDimension(id) && !r.lifted(unlocks)) return r;
        return null;
    }
}
