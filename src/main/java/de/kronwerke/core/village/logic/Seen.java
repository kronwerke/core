package de.kronwerke.core.village.logic;

import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * The chunks of one dimension a player has seen: a bit per chunk, kept in blocks of 32 by 32
 * chunks (a region), so a long walk costs a few hundred bytes and a wide world a few
 * thousand.
 */
public final class Seen {
    private static final int BYTES = 128;                       // 32 * 32 bits
    private final Map<Long, byte[]> regions = new HashMap<>();
    private int count;

    private static long key(int rx, int rz) {
        return ((long) rx << 32) | (rz & 0xFFFFFFFFL);
    }

    /** Marks a chunk. True when it was not seen before. */
    public boolean mark(int chunkX, int chunkZ) {
        byte[] bits = regions.computeIfAbsent(key(chunkX >> 5, chunkZ >> 5), k -> new byte[BYTES]);
        int i = ((chunkZ & 31) << 5) | (chunkX & 31);
        int mask = 1 << (i & 7);
        if ((bits[i >> 3] & mask) != 0) return false;
        bits[i >> 3] |= (byte) mask;
        count++;
        return true;
    }

    public boolean has(int chunkX, int chunkZ) {
        byte[] bits = regions.get(key(chunkX >> 5, chunkZ >> 5));
        int i = ((chunkZ & 31) << 5) | (chunkX & 31);
        return bits != null && (bits[i >> 3] & (1 << (i & 7))) != 0;
    }

    /** How many chunks are marked. */
    public int count() {
        return count;
    }

    public JsonObject toJson() {
        JsonObject o = new JsonObject();
        for (Map.Entry<Long, byte[]> e : regions.entrySet()) {
            long k = e.getKey();
            o.addProperty((int) (k >> 32) + "," + (int) k, Base64.getEncoder().withoutPadding().encodeToString(e.getValue()));
        }
        return o;
    }

    public static Seen fromJson(JsonObject o) {
        Seen s = new Seen();
        for (Map.Entry<String, JsonElement> e : o.entrySet()) {
            try {
                String[] at = e.getKey().split(",");
                byte[] bits = Base64.getDecoder().decode(e.getValue().getAsString());
                if (at.length != 2 || bits.length != BYTES) continue;
                s.regions.put(key(Integer.parseInt(at[0].trim()), Integer.parseInt(at[1].trim())), bits);
                for (byte b : bits) s.count += Integer.bitCount(b & 0xFF);
            } catch (RuntimeException ex) {
                // a block that does not read is left out; the rest counts
            }
        }
        return s;
    }
}
