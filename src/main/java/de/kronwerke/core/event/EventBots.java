package de.kronwerke.core.event;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;


import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.event.logic.Hunt;
import de.kronwerke.core.event.logic.Hunt.Runner;
import de.kronwerke.core.loadtest.LoadBot;
import de.kronwerke.core.loadtest.LoadTest;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Stand-in players for a test of the hunt (/kw event test bots): the load test's bots, who stand
 * where the trains put them (they count as in the car as soon as their train waits). At a
 * station a pair of bots solves its puzzle after half a minute to a minute and a half (an
 * answer now and then wrong first, the buttons, plates, item or conditions as if done); a bot
 * with a real player leaves the puzzle to the player for five minutes.
 */
public final class EventBots {
    private static final Map<UUID, Bot> bots = new LinkedHashMap<>();
    private static final Random random = new Random();

    private static final class Bot {
        final LoadBot entity;
        int meeting = -1, fulfilled = -1;
        long answerAt;
        boolean wrongFirst;

        Bot(LoadBot entity) {
            this.entity = entity;
        }
    }

    private EventBots() {
    }

    static boolean is(ServerPlayer p) {
        return bots.containsKey(p.getUUID());
    }

    public static int count() {
        bots.values().removeIf(b -> b.entity.isRemoved());
        return bots.size();
    }

    /** n bots around the given place, who join the hunt at once. */
    public static int add(MinecraftServer server, ServerLevel level, Vec3 at, int n) {
        for (int i = 0; i < n; i++) {
            double x = at.x + random.nextDouble() * 6 - 3, z = at.z + random.nextDouble() * 6 - 3;
            LoadBot b = LoadTest.guided(server, level, "Jaeger", x, at.y, z, 0.2, e -> null);
            bots.put(b.getUUID(), new Bot(b));
            // its login came before it was known as one of the hunt's bots
            EventMode.joined(b);
        }
        return n;
    }

    public static int clear(MinecraftServer server) {
        List<Bot> all = new ArrayList<>(bots.values());
        bots.clear();
        for (Bot b : all) LoadTest.remove(server, b.entity);
        return all.size();
    }

    /** Once a second: what the bots decide. */
    static void second(Hunt hunt, long clock) {
        if (bots.isEmpty()) return;
        for (Bot b : List.copyOf(bots.values())) {
            if (b.entity.isRemoved()) continue;
            Runner r = hunt.runner(b.entity.getUUID().toString());
            if (r == null) continue;
            // a bot looks about now and then, so it does not count as away from the keyboard
            b.entity.setYRot(b.entity.getYRot() + 7);
            Hunt.Meeting m = r.meeting();
            if (m == null || !m.together()) continue;
            if (m.number != b.meeting) {
                b.meeting = m.number;
                boolean human = false;
                for (Runner x : m.members()) if (!bots.containsKey(UUID.fromString(x.id))) human = true;
                b.answerAt = clock + (human ? 300_000 : 30_000 + random.nextInt(60_000));
                b.wrongFirst = random.nextInt(5) == 0;
            }
            if (clock < b.answerAt) continue;
            String station = m.place().def.id();
            switch (m.riddle().type()) {
                case ANSWER -> {
                    if (m.riddle().answers().isEmpty()) continue;
                    if (b.wrongFirst) {
                        b.wrongFirst = false;
                        b.answerAt = clock + 10_000;
                        EventMode.answer(b.entity, "keine Ahnung");
                        continue;
                    }
                    EventMode.answer(b.entity, m.puzzle().fill(m.riddle().answers().get(0)));
                }
                case BUTTONS -> {
                    for (String a : m.puzzle().wanted()) hunt.press(station, a, clock);
                }
                case PLATES -> hunt.plates(station, new HashSet<>(m.puzzle().chosen()), clock);
                case ITEM -> hunt.delivered(station, clock);
                case CONDITIONS -> {
                    // first as players would: the conditions made true in the box, and the box's own check decides
                    if (b.fulfilled != m.number) {
                        b.fulfilled = m.number;
                        ServerLevel level = EventTrains.level(b.entity.getServer(), m.place().def.origin().dim());
                        int left = level == null ? 1 : EventPuzzles.fulfil(level, m.place().def, m, m.puzzle().conditions(), bots::containsKey);
                        KronwerkeCore.LOGGER.info("event: bot {} made the conditions of {} true ({} could not be)", b.entity.getGameProfile().getName(), station, left);
                        b.answerAt = clock + 60_000;
                        if (left == 0) continue;
                    } else {
                        KronwerkeCore.LOGGER.warn("event: the conditions of {} did not hold within a minute after the bot made them true", station);
                    }
                    hunt.held(station, clock);
                }
            }
            EventMode.notesNow();
        }
    }

}
