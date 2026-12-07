package de.kronwerke.core.perf;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.config.KronwerkeConfig;
import net.minecraft.world.entity.Entity;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * ServerCore's activation range lets a mob far from every player skip most of its ticks, but
 * NeoForge fires its entity tick events around the tick either way, so every mod listening to
 * them ran for every sleeping mob on every tick. With this the two events are left out on the
 * ticks ServerCore skips. ServerCore's own decision is asked for that: it depends only on the
 * entity and the server tick, so asking it before ServerCore does gives the same answer.
 */
public final class InactiveEvents {
    private static final MethodHandle CHECK, CONFIG, RANGE, ENABLED;
    private static Entity skipped; // the entity whose Pre event was left out, for its Post event

    static {
        MethodHandle check = null, config = null, range = null, enabled = null;
        try {
            MethodHandles.Lookup l = MethodHandles.publicLookup();
            Class<?> ar = Class.forName("me.wesley1808.servercore.common.activation_range.ActivationRange");
            Class<?> cfg = Class.forName("me.wesley1808.servercore.common.config.Config");
            Class<?> main = Class.forName("me.wesley1808.servercore.common.config.MainConfig");
            Class<?> arc = Class.forName("me.wesley1808.servercore.common.config.data.activation_range.ActivationRangeConfig");
            check = l.findStatic(ar, "checkIfActive", MethodType.methodType(boolean.class, Entity.class, int.class));
            config = l.findStatic(cfg, "get", MethodType.methodType(main));
            range = l.findVirtual(main, "activationRange", MethodType.methodType(arc));
            enabled = l.findVirtual(arc, "enabled", MethodType.methodType(boolean.class));
        } catch (Throwable t) {
            KronwerkeCore.LOGGER.info("Tick events of sleeping mobs: ServerCore's activation range not found, events stay as they are ({})", t.toString());
            check = null;
        }
        CHECK = check;
        CONFIG = config;
        RANGE = range;
        ENABLED = enabled;
    }

    private InactiveEvents() {
    }

    private static boolean on() {
        if (CHECK == null) return false;
        try {
            if (!KronwerkeConfig.INACTIVE_TICK_EVENTS.get()) return false;
            return (boolean) ENABLED.invoke(RANGE.invoke(CONFIG.invoke()));
        } catch (Throwable t) {
            return false;
        }
    }

    /** True when the Pre event of this entity is to be left out on this tick. */
    public static boolean skipPre(Entity entity, int serverTick) {
        skipped = null;
        if (entity instanceof net.minecraft.world.entity.player.Player || !on()) return false;
        boolean active;
        try {
            active = (boolean) CHECK.invokeExact(entity, serverTick);
        } catch (Throwable t) {
            return false;
        }
        if (!active) skipped = entity;
        return !active;
    }

    /** True when the Post event of this entity is to be left out (its Pre event was). */
    public static boolean skipPost(Entity entity) {
        boolean skip = skipped == entity;
        skipped = null;
        return skip;
    }
}
