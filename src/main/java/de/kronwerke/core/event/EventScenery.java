package de.kronwerke.core.event;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import de.kronwerke.core.event.logic.EventData.Car;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.Vec3;

/**
 * The landscapes outside the train windows: real terrain, strips of the event world that stand
 * there as blocks (scenery.json, read from the world, below) or a strip taken where an admin
 * stands (/kw event scenery capture), kept as a structure file in
 * kronwerke/event/scenery/&lt;id&gt;.nbt. The server does nothing with them during the evening but
 * name one to the players of a train: every game fetches the files from the server like the
 * villagers' (npc/NpcStore) and draws the strip itself, sliding past the windows
 * (client/event/Scenery). No entity, no block, no tick on the server.
 *
 * Next to the structure the file keeps where the track lay in it ("kw_origin", the floor block
 * the admin stood on) and which way the train went ("kw_facing").
 */
public final class EventScenery {
    private EventScenery() {
    }

    /**
     * The strips that stand as real blocks in the event world (scenery.json: id to dimension,
     * min corner, size, the axis the train runs along, optionally the floor: the height of the
     * track's floor block above the min corner) are read from the world into scenery/&lt;id&gt;.nbt,
     * which the games then fetch: at the start of the server for a strip whose file is missing
     * or older than scenery.json, and all of them again with force (/kw event scenery refresh).
     * The track runs along the middle of the strip; without "floor" its height is where the
     * ground is under the middle line. Returns what was done, a line each.
     */
    static List<String> fromWorld(net.minecraft.server.MinecraftServer server, boolean force) {
        List<String> said = new ArrayList<>();
        String json = EventMode.eventFile("scenery.json");
        if (json == null) return said;
        boolean any = false;
        try {
            com.google.gson.JsonObject o = com.google.gson.JsonParser.parseString(json).getAsJsonObject();
            if (o.get("strips") instanceof com.google.gson.JsonObject st) o = st;
            for (var e : o.entrySet()) {
                String id = e.getKey();
                if (!id.matches("[a-z0-9_]+")) {
                    said.add(id + ": a name has small letters, digits and _ only");
                    continue;
                }
                Path out = dir().resolve(id + ".nbt"), src = dir().resolve(id + ".json");
                // read again when the strip's entry changed (the folder's or the datapack's scenery.json)
                String entry = e.getValue().toString();
                if (!force && Files.isRegularFile(out) && Files.isRegularFile(src) && Files.readString(src).equals(entry)) continue;
                try {
                    said.add(id + ": " + strip(server, id, e.getValue().getAsJsonObject(), out));
                    Files.writeString(src, entry);
                    any = true;
                } catch (RuntimeException ex) {
                    said.add(id + ": " + ex.getMessage());
                }
            }
        } catch (Exception ex) {
            said.add("scenery.json does not read: " + ex.getMessage());
        }
        for (String s : said) de.kronwerke.core.KronwerkeCore.LOGGER.info("event: scenery {}", s);
        if (any) de.kronwerke.core.npc.NpcStore.rescan();
        return said;
    }

    private static String strip(net.minecraft.server.MinecraftServer server, String id, com.google.gson.JsonObject o, Path out) throws java.io.IOException {
        String dim = o.has("dim") ? o.get("dim").getAsString() : de.kronwerke.core.event.logic.EventData.DEFAULT_DIM;
        ServerLevel level = EventTrains.level(server, dim);
        if (level == null) throw new IllegalArgumentException("no dimension " + dim);
        var min = o.getAsJsonArray("min");
        var size = o.getAsJsonArray("size");
        BlockPos lo = new BlockPos(min.get(0).getAsInt(), min.get(1).getAsInt(), min.get(2).getAsInt());
        Vec3i sz = new Vec3i(size.get(0).getAsInt(), size.get(1).getAsInt(), size.get(2).getAsInt());
        boolean alongX = !o.has("axis") || o.get("axis").getAsString().equalsIgnoreCase("x");
        // the strip's chunks are generated beforehand; they are loaded for the reading
        for (int x = lo.getX() >> 4; x <= (lo.getX() + sz.getX() - 1) >> 4; x++) {
            for (int z = lo.getZ() >> 4; z <= (lo.getZ() + sz.getZ() - 1) >> 4; z++) level.getChunk(x, z);
        }
        int cx = alongX ? sz.getX() / 2 : sz.getX() / 2, cz = sz.getZ() / 2;
        int floor;
        if (o.has("floor")) {
            floor = o.get("floor").getAsInt();
        } else if (o.has("train_eye_y")) {
            // a standing player's eye is 2.62 above the car's floor block
            floor = (int) Math.floor(o.get("train_eye_y").getAsDouble() - 2.62) - lo.getY();
        } else {
            // where the ground is under the middle line: the most common height of its top blocks
            java.util.Map<Integer, Integer> tops = new java.util.HashMap<>();
            int n = alongX ? sz.getX() : sz.getZ();
            for (int i = 0; i < n; i++) {
                int x = lo.getX() + (alongX ? i : cx), z = lo.getZ() + (alongX ? cz : i);
                for (int y = lo.getY() + sz.getY() - 1; y >= lo.getY(); y--) {
                    if (level.getBlockState(new BlockPos(x, y, z)).blocksMotion() || !level.getFluidState(new BlockPos(x, y, z)).isEmpty()) {
                        tops.merge(y - lo.getY(), 1, Integer::sum);
                        break;
                    }
                }
            }
            floor = tops.entrySet().stream().max(java.util.Map.Entry.comparingByValue()).map(java.util.Map.Entry::getKey).orElse(0);
        }
        StructureTemplate t = new StructureTemplate();
        t.fillFromWorld(level, lo, sz, false, net.minecraft.world.level.block.Blocks.AIR);
        CompoundTag tag = t.save(new CompoundTag());
        tag.putInt("kw_facing", alongX ? 3 : 0);
        tag.put("kw_origin", new IntArrayTag(new int[] {cx, floor, cz}));
        Files.createDirectories(dir());
        Path tmp = dir().resolve(id + ".nbt.tmp");
        NbtIo.writeCompressed(tag, tmp);
        Files.move(tmp, out, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        return String.format(java.util.Locale.ROOT, "read from %s %d %d %d, %dx%dx%d, along %s, floor %d above its foot, %d KiB", dim, lo.getX(), lo.getY(), lo.getZ(), sz.getX(),
                sz.getY(), sz.getZ(), alongX ? "x" : "z", floor, Files.size(out) / 1024);
    }

    static Path dir() {
        return EventMode.DIR.resolve("scenery");
    }

    /** The sceneries there are, by name, in order. */
    static List<String> ids() {
        List<String> out = new ArrayList<>();
        if (!Files.isDirectory(dir())) return out;
        try (Stream<Path> list = Files.list(dir())) {
            list.map(p -> p.getFileName().toString()).filter(n -> n.matches("[a-z0-9_]+\\.nbt")).sorted().forEach(n -> out.add(n.substring(0, n.length() - 4)));
        } catch (Exception e) {
            return out;
        }
        return out;
    }

    /**
     * Takes the strip around the floor block the admin stands on: length along their facing (the
     * train's way), width across, height above the floor and depth below it. Returns why not, or null.
     */
    static String capture(ServerLevel level, BlockPos floor, int facing, String id, int length, int width, int height, int depth) {
        Car c = new Car(new de.kronwerke.core.event.logic.EventData.Pos(level.dimension().location().toString(), floor.getX(), floor.getY(), floor.getZ()), facing);
        Vec3 a = EventTrains.world(c, -width / 2.0, -depth + 0.5, -length / 2.0), b = EventTrains.world(c, width / 2.0, height + 0.5, length / 2.0);
        BlockPos min = BlockPos.containing(Math.min(a.x, b.x), Math.min(a.y, b.y), Math.min(a.z, b.z));
        BlockPos max = BlockPos.containing(Math.max(a.x, b.x), Math.max(a.y, b.y), Math.max(a.z, b.z));
        if (!level.hasChunksAt(min, max)) return "Ein Teil des Streifens ist nicht geladen. Kürzer nehmen oder näher heran.";
        StructureTemplate t = new StructureTemplate();
        t.fillFromWorld(level, min, new Vec3i(max.getX() - min.getX() + 1, max.getY() - min.getY() + 1, max.getZ() - min.getZ() + 1), false, null);
        CompoundTag tag = t.save(new CompoundTag());
        tag.putInt("kw_facing", facing);
        tag.put("kw_origin", new IntArrayTag(new int[] {floor.getX() - min.getX(), floor.getY() - min.getY(), floor.getZ() - min.getZ()}));
        try {
            Files.createDirectories(dir());
            Path tmp = dir().resolve(id + ".nbt.tmp");
            NbtIo.writeCompressed(tag, tmp);
            Files.move(tmp, dir().resolve(id + ".nbt"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            return "Konnte nicht schreiben: " + e.getMessage();
        }
        de.kronwerke.core.npc.NpcStore.rescan();
        return null;
    }
}
