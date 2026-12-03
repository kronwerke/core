package de.kronwerke.core.worldgen;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import de.kronwerke.core.KronwerkeCore;
import net.minecraft.resources.ResourceLocation;

/**
 * Puts TerraBlender's regions into one fixed order before a server starts.
 *
 * Mods that add biomes through TerraBlender register a region each while they set up. Which
 * region gets which place in the list decides where its biomes lie in a world, and the mods
 * set up side by side: on 03.12.2026 the same pack with the same seed gave Biomes O' Plenty the
 * places 1 to 3 in one start and Ars Nouveau place 1 in the next, and the two worlds had the
 * same hills under different biomes. A world whose server restarts would get new chunks that
 * do not fit the old ones.
 *
 * The order here is the one the world of the season was looked at in. Regions it does not
 * name follow, sorted by name, so a mod added later cannot bring the race back. TerraBlender
 * reads its list when the server is about to start, at the lowest priority; this runs before.
 */
public final class RegionOrder {
    private static final List<String> FIRST = List.of(
            "minecraft:overworld", "biomesoplenty:overworld_primary", "biomesoplenty:overworld_secondary", "biomesoplenty:overworld_rare",
            "ars_nouveau:overworld", "hexerei:overworld", "integrateddynamics:overworld", "ars_elemental:overworld",
            "minecraft:nether", "biomesoplenty:nether_common", "biomesoplenty:nether_rare");

    private RegionOrder() {
    }

    private static int place(ResourceLocation name) {
        int i = FIRST.indexOf(name.toString());
        return i < 0 ? FIRST.size() : i;
    }

    @SuppressWarnings("unchecked")
    public static void apply() {
        Class<?> regions;
        try {
            regions = Class.forName("terrablender.api.Regions");
        } catch (ClassNotFoundException e) {
            return;                                    // no TerraBlender, nothing to order
        }
        try {
            Field lists = regions.getDeclaredField("regions"), places = regions.getDeclaredField("indices");
            lists.setAccessible(true);
            places.setAccessible(true);
            Map<Object, LinkedHashMap<ResourceLocation, Object>> byType = (Map<Object, LinkedHashMap<ResourceLocation, Object>>) lists.get(null);
            Map<Object, Map<ResourceLocation, Integer>> indices = (Map<Object, Map<ResourceLocation, Integer>>) places.get(null);
            for (Map.Entry<Object, LinkedHashMap<ResourceLocation, Object>> type : byType.entrySet()) {
                LinkedHashMap<ResourceLocation, Object> list = type.getValue();
                List<ResourceLocation> names = new ArrayList<>(list.keySet());
                List<ResourceLocation> before = List.copyOf(names);
                names.sort(Comparator.<ResourceLocation>comparingInt(RegionOrder::place).thenComparing(ResourceLocation::toString));
                Map<ResourceLocation, Object> kept = new LinkedHashMap<>(list);
                list.clear();
                for (ResourceLocation name : names) list.put(name, kept.get(name));
                Map<ResourceLocation, Integer> index = indices.get(type.getKey());
                index.clear();
                for (int i = 0; i < names.size(); i++) index.put(names.get(i), i);
                KronwerkeCore.LOGGER.info("Regions of {} in fixed order{}: {}", type.getKey(), names.equals(before) ? "" : " (they came as " + before + ")", names);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            KronwerkeCore.LOGGER.error("Regions could not be put in order; the biomes of new chunks may not fit the old ones", e);
        }
    }
}
