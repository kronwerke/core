package de.kronwerke.core.edge;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.net.KwNetwork;
import de.kronwerke.core.worldgen.WorldEdge;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * What happens to somebody who walks over the edge of the world (worldgen/WorldEdge).
 *
 * Out there is nothing to stand on, and nobody falls: the server takes the weight off the
 * player and holds them within a few blocks of the edge, whatever carried them (legs, wings,
 * a boat, a mount, a teleport). How deep they have gone is a number of its own, the depth: the
 * client counts it from the keys held and draws the way in from it (client/EdgeTrip), while
 * the body stays where it is. Walking back out counts it down again. At DEEP the player is
 * back at the spawn; so is anybody who stays out there too long.
 *
 * Spectators pass freely. Out there nothing hurts a player. Animals and monsters that end up
 * past the edge are set back onto the last ground of the world, so nobody loses a horse to
 * it; things (items, boats, arrows) fall, as into any void.
 */
public final class EdgeWatch {
    /** The depth at which the world gives the player back. */
    public static final float DEEP = 40f;
    /** How far past the edge the body may be, in blocks. */
    public static final double REACH = 3.0;
    private static final int LONGEST = 20 * 120;
    private static final String MARK = "kronwerke_edge";

    private static final class Trip {
        double x, y, z;      // where the player is held
        float depth;
        int ticks;
    }

    private static final Map<UUID, Trip> TRIPS = new HashMap<>();

    private EdgeWatch() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EdgeWatch::onTick);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) PacketDistributor.sendToPlayer(p, new KwNetwork.EdgePayload(WorldEdge.text(), 0));
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> TRIPS.remove(e.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener((LivingIncomingDamageEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p && TRIPS.containsKey(p.getUUID())) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(EdgeWatch::onLevelTick);
    }

    /** Once a second: what lives and is past the edge comes back onto the rim. */
    private static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % 20 != 0) return;
        WorldEdge.Box box = WorldEdge.of(level.dimension());
        if (box == null) return;
        java.util.List<LivingEntity> out = null;
        for (Entity e : level.getAllEntities()) {
            if (e instanceof LivingEntity living && !(e instanceof Player) && !box.holds(e.getX(), e.getZ())) {
                if (out == null) out = new java.util.ArrayList<>();
                out.add(living);
            }
        }
        if (out == null) return;
        for (LivingEntity e : out) {
            double x = Mth.clamp(e.getX(), box.minX() + 1.5, box.maxX() - 1.5), z = Mth.clamp(e.getZ(), box.minZ() + 1.5, box.maxZ() - 1.5);
            if (!level.hasChunk(Mth.floor(x) >> 4, Mth.floor(z) >> 4)) continue;
            int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
            if (e.isPassenger()) e.stopRiding();
            // what flies keeps its height; what walks stands on the ground, not above a drop
            boolean flies = e.isNoGravity() || e instanceof net.minecraft.world.entity.FlyingMob || e instanceof net.minecraft.world.entity.animal.FlyingAnimal
                    || e instanceof net.minecraft.world.entity.Mob m && m.getNavigation() instanceof net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
            e.teleportTo(x, flies ? Math.max(e.getY(), ground) : ground, z);
            e.setDeltaMovement(0, 0, 0);
            e.resetFallDistance();
        }
    }

    private static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        WorldEdge.Box box = WorldEdge.of(p.level().dimension());
        boolean out = box != null && !p.isSpectator() && !box.holds(p.getX(), p.getZ());
        Trip t = TRIPS.get(p.getUUID());
        if (!out) {
            if (t != null || p.getPersistentData().getBoolean(MARK)) end(p);
            return;
        }
        if (t == null) t = begin(p, box);
        t.ticks++;
        if (p.isPassenger()) p.stopRiding();
        if (p.isFallFlying()) p.stopFallFlying();
        p.resetFallDistance();
        // hanging in the air out there is no flying: vanilla's "floating too long" must not throw the player out
        ((de.kronwerke.core.mixin.FloatGraceAccessor) p.connection).kronwerke$setAboveGroundTicks(0);
        if (box.over(p.getX(), p.getZ()) > REACH + 1.5 || Math.abs(p.getY() - t.y) > 2.5) p.teleportTo((ServerLevel) p.level(), t.x, t.y, t.z, p.getYRot(), p.getXRot());
        if (t.depth >= DEEP || t.ticks > LONGEST) back(p);
    }

    private static Trip begin(ServerPlayer p, WorldEdge.Box box) {
        Trip t = new Trip();
        // held a step past the nearest place of the edge, at the height the player came with
        double inX = Mth.clamp(p.getX(), box.minX(), box.maxX()), inZ = Mth.clamp(p.getZ(), box.minZ(), box.maxZ());
        double dx = p.getX() - inX, dz = p.getZ() - inZ, len = Math.max(1e-4, Math.sqrt(dx * dx + dz * dz));
        t.x = inX + dx / len * 1.5;
        t.y = p.getY();
        t.z = inZ + dz / len * 1.5;
        TRIPS.put(p.getUUID(), t);
        p.setNoGravity(true);
        p.getPersistentData().putBoolean(MARK, true);
        return t;
    }

    private static void end(ServerPlayer p) {
        TRIPS.remove(p.getUUID());
        p.setNoGravity(false);
        p.getPersistentData().remove(MARK);
    }

    /** The world gives the player back: at the spawn, as if nothing had been. */
    private static void back(ServerPlayer p) {
        end(p);
        ServerLevel world = p.server.overworld();
        BlockPos at = world.getSharedSpawnPos();
        p.teleportTo(world, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, world.getSharedSpawnAngle(), 0f);
        p.setDeltaMovement(0, 0, 0);
        p.resetFallDistance();
        PacketDistributor.sendToPlayer(p, new KwNetwork.EdgePayload(WorldEdge.text(), 1));
        KronwerkeCore.LOGGER.info("{} went over the edge of the world and is back at the spawn", p.getGameProfile().getName());
    }

    /** The client says how deep its player has gone; no more than a walk allows since the last word. */
    public static void depth(ServerPlayer p, float depth) {
        Trip t = TRIPS.get(p.getUUID());
        if (t != null && depth >= 0) t.depth = Math.min(depth, t.depth + 2.5f);
    }
}
