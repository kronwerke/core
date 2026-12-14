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
 * The landscapes outside the train windows: real terrain, a strip of the generated world taken
 * where an admin stands (/kw event scenery capture), kept as a structure file in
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
