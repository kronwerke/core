package de.kronwerke.core.perf;

import de.kronwerke.core.config.KronwerkeConfig;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.RecipeUnlockedTrigger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.storage.loot.LootContext;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Every recipe a player learns fires the recipe unlocked trigger, and vanilla tests it against
 * every listener of the player: one for each recipe advancement not yet done, thousands in the
 * pack. An advancement that rewards a handful of recipes (picking up an item does that) costs a
 * handful of such walks. Here the listeners are also kept by the recipe they wait for, and the
 * trigger looks only at those. The result is the same listeners run in the same way.
 */
public final class RecipeTriggers {
    private static final Map<PlayerAdvancements, Map<ResourceLocation, Set<CriterionTrigger.Listener<RecipeUnlockedTrigger.TriggerInstance>>>> BY_RECIPE = new IdentityHashMap<>();

    private RecipeTriggers() {
    }

    public static boolean on() {
        try {
            return KronwerkeConfig.RECIPE_TRIGGER_INDEX.get();
        } catch (IllegalStateException e) {
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    public static void add(PlayerAdvancements player, CriterionTrigger.Listener<?> listener) {
        var l = (CriterionTrigger.Listener<RecipeUnlockedTrigger.TriggerInstance>) listener;
        BY_RECIPE.computeIfAbsent(player, p -> new HashMap<>()).computeIfAbsent(l.trigger().recipe(), r -> new HashSet<>()).add(l);
    }

    @SuppressWarnings("unchecked")
    public static void remove(PlayerAdvancements player, CriterionTrigger.Listener<?> listener) {
        var byRecipe = BY_RECIPE.get(player);
        if (byRecipe == null) return;
        var l = (CriterionTrigger.Listener<RecipeUnlockedTrigger.TriggerInstance>) listener;
        var set = byRecipe.get(l.trigger().recipe());
        if (set == null) return;
        set.remove(l);
        if (set.isEmpty()) byRecipe.remove(l.trigger().recipe());
        if (byRecipe.isEmpty()) BY_RECIPE.remove(player);
    }

    public static void removeAll(PlayerAdvancements player) {
        BY_RECIPE.remove(player);
    }

    /** Vanilla's SimpleCriterionTrigger.trigger, for the listeners of this one recipe. */
    public static void trigger(ServerPlayer player, RecipeHolder<?> recipe) {
        PlayerAdvancements advancements = player.getAdvancements();
        var byRecipe = BY_RECIPE.get(advancements);
        if (byRecipe == null) return;
        var set = byRecipe.get(recipe.id());
        if (set == null || set.isEmpty()) return;
        LootContext context = EntityPredicate.createContext(player, player);
        List<CriterionTrigger.Listener<RecipeUnlockedTrigger.TriggerInstance>> due = null;
        for (var listener : set) {
            var predicate = listener.trigger().player();
            if (predicate.isEmpty() || predicate.get().matches(context)) {
                if (due == null) due = new ArrayList<>();
                due.add(listener);
            }
        }
        if (due != null) for (var listener : due) listener.run(advancements);
    }
}
