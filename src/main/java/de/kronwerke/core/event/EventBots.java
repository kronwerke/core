package de.kronwerke.core.event;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import de.kronwerke.core.event.logic.EventData.Pos;
import de.kronwerke.core.event.logic.Hunt;
import de.kronwerke.core.event.logic.Hunt.Runner;
import de.kronwerke.core.loadtest.LoadBot;
import de.kronwerke.core.loadtest.LoadTest;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Stand-in players for a test of the hunt (/kw event test bots): the load test's bots, walking
 * on the ground at a player's pace wherever the hunt sends them. At a station they wait for
 * their partner; a pair of bots answers after half a minute to a minute and a half, now and
 * then wrong first; a bot with a real player leaves the riddle to the player for five
 * minutes. A little task's spot is looked for a while before the bot walks onto it.
 */
public final class EventBots {
    private static final double SPEED = 0.22; // blocks per tick, a player walking
    private static final Map<UUID, Bot> bots = new LinkedHashMap<>();
    private static final Random random = new Random();

    private static final class Bot {
        final LoadBot entity;
        final int index;
        int meeting = -1;
        long answerAt;
        boolean wrongFirst;
        String solo = "";
        long searchUntil;

        Bot(LoadBot entity, int index) {
            this.entity = entity;
            this.index = index;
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
            double x = at.x + random.nextDouble() * 12 - 6, z = at.z + random.nextDouble() * 12 - 6;
            LoadBot b = LoadTest.guided(server, level, "Jaeger", x, at.y + 1, z, SPEED, EventBots::target);
            bots.put(b.getUUID(), new Bot(b, bots.size()));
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

    /** Where a bot walks now: to its target, but not onto a task's spot before it has looked a while, and not onto its partner. */
    private static Vec3 target(LoadBot entity) {
        Hunt hunt = EventMode.hunt();
        Bot b = bots.get(entity.getUUID());
        if (hunt == null || b == null) return null;
        Runner r = hunt.runner(entity.getUUID().toString());
        if (r == null) return null;
        Pos t = hunt.target(r);
        if (t == null || !t.dim().equals(entity.level().dimension().location().toString())) return null;
        if (r.solo() != null && System.currentTimeMillis() < b.searchUntil) return null;
        if (r.solo() != null) return new Vec3(t.x(), t.y(), t.z());
        // a little apart from each other at the station
        double a = b.index * 2.1;
        return new Vec3(t.x() + Math.cos(a) * 2, t.y(), t.z() + Math.sin(a) * 2);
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
            if (r.solo() != null && !r.solo().id().equals(b.solo)) {
                b.solo = r.solo().id();
                b.searchUntil = System.currentTimeMillis() + 30_000 + random.nextInt(50_000);
            }
            Hunt.Meeting m = r.meeting();
            if (m == null || !m.together()) continue;
            if (m.number != b.meeting) {
                b.meeting = m.number;
                boolean human = false;
                for (Runner x : m.members()) if (!bots.containsKey(UUID.fromString(x.id))) human = true;
                b.answerAt = clock + (human ? 300_000 : 30_000 + random.nextInt(60_000));
                b.wrongFirst = random.nextInt(5) == 0;
            }
            if (clock < b.answerAt || m.riddle().answers().isEmpty()) continue;
            if (b.wrongFirst) {
                b.wrongFirst = false;
                b.answerAt = clock + 10_000;
                EventMode.answer(b.entity, "keine Ahnung");
                continue;
            }
            EventMode.answer(b.entity, m.riddle().answers().get(0));
        }
    }
}
