package de.kronwerke.core.perf;

import blusunrize.immersiveengineering.api.excavator.MineralVein;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.server.level.ColumnPos;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The mineral veins of a dimension by area, for Immersive Engineering's overlap check when a
 * chunk generates. Its check asks whether any vein lies within the larger of the two radii;
 * only veins in the cells around the new vein can, so handing the check those gives the same
 * answer. Built from the dimension's vein list as it grows (the list only gets longer while the
 * world runs; anything else rebuilds it). Only used under the lock Immersive Engineering holds
 * on its vein list.
 */
public final class VeinIndex {
    private static final int CELL = 64;
    // the largest radius a new vein can get (12 plus at most 31)
    private static final int NEW_RADIUS = 43;
    private static final Map<Object, Area> AREAS = new HashMap<>();

    private VeinIndex() {
    }

    private static final class Area {
        final Long2ObjectOpenHashMap<List<MineralVein>> cells = new Long2ObjectOpenHashMap<>();
        int indexed;
        Object last;
        int maxRadius;

        void add(MineralVein vein) {
            ColumnPos p = vein.getPos();
            cells.computeIfAbsent(key(Math.floorDiv(p.x(), CELL), Math.floorDiv(p.z(), CELL)), k -> new ArrayList<>()).add(vein);
            maxRadius = Math.max(maxRadius, vein.getRadius());
        }
    }

    private static long key(int cx, int cz) {
        return ((long) cx << 32) | (cz & 0xffffffffL);
    }

    /** The veins of {@code all} that can overlap a new vein at pos; {@code all} itself when it is not a list. */
    @SuppressWarnings("unchecked")
    public static Collection<?> near(Object dimension, Collection<?> all, ColumnPos pos) {
        if (!(all instanceof List<?> list) || pos == null) return all;
        List<MineralVein> veins = (List<MineralVein>) list;
        Area area = AREAS.get(dimension);
        int n = veins.size();
        if (area == null || n < area.indexed || (area.indexed > 0 && veins.get(area.indexed - 1) != area.last)) {
            area = new Area();
            AREAS.put(dimension, area);
        }
        for (int i = area.indexed; i < n; i++) area.add(veins.get(i));
        area.indexed = n;
        area.last = n > 0 ? veins.get(n - 1) : null;
        int reach = Math.max(area.maxRadius, NEW_RADIUS) + 1;
        List<MineralVein> out = new ArrayList<>();
        for (int cx = Math.floorDiv(pos.x() - reach, CELL); cx <= Math.floorDiv(pos.x() + reach, CELL); cx++) {
            for (int cz = Math.floorDiv(pos.z() - reach, CELL); cz <= Math.floorDiv(pos.z() + reach, CELL); cz++) {
                List<MineralVein> cell = area.cells.get(key(cx, cz));
                if (cell != null) out.addAll(cell);
            }
        }
        return out;
    }
}
