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
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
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
 * Spectators pass freely.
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
