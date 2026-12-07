package de.kronwerke.core.boss;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.config.KronwerkeConfig;
import de.kronwerke.core.lock.LockedDimensions;
import de.kronwerke.core.lock.LockedItems;
import de.kronwerke.core.mobs.MobStages;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Bosses that wait for a stage (bosses.gate). The wither waits for the Nether: its skulls can
 * be had before (Hostile Neural Networks), and locking the skull does not stop a dispenser,
 * which places the last skull itself while a hopper fills it from a chest.
 *
 * The wither is stopped in its own check of the pattern (mixin/WitherSummonGateMixin), after
 * the pattern is found and before the skulls and the soul sand are cleared, so they stay
 * where they are, whoever placed the last skull: a player, a dispenser, a deployer. Every
 * other boss of the list, and a wither some mod makes by itself, is stopped when it enters
 * the world. A boss that enters by a command passes, as does one loaded with its chunk, and
 * one that came while it was allowed carries a mark, so it may travel or sit in a mob jar
 * and come out again.
 */
public final class BossGate {
    private static final String AWAKE = "kronwerke_awake";
    private static final int TELL_RANGE = 32;
    private static final Map<String, String> FALLBACK_NAMES = Map.of("minecraft:wither", "Der Wither");
    private static final ThreadLocal<Boolean> COMMAND = ThreadLocal.withInitial(() -> false);

    private static final int LOG_EVERY = 20 * 60;
    private static long loggedAt = -LOG_EVERY;

    private static List<? extends String> readFrom;
    private static Map<EntityType<?>, GateRules.Wait> table = Map.of();

    private BossGate() {
    }

    /** The list as entity types; read again whenever the config's list is another one (a reload, an override). */
    private static Map<EntityType<?>, GateRules.Wait> table() {
        List<? extends String> lines = KronwerkeConfig.BOSS_GATE.get();
        if (lines != readFrom) {
            List<String> problems = new ArrayList<>();
            Map<EntityType<?>, GateRules.Wait> m = new IdentityHashMap<>();
            GateRules.parse(lines, problems).forEach((id, wait) -> {
                var type = BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.parse(id));
                if (type.isPresent()) m.put(type.get(), wait);
                else problems.add(id + ": no such entity in this game");
            });
            for (String p : problems) KronwerkeCore.LOGGER.warn("bosses.gate: {}; skipped", p);
            table = m;
            readFrom = lines;
        }
        return table;
    }

    /** What the boss still waits for, or null when it may come. */
    private static GateRules.Wait waiting(EntityType<?> type) {
        GateRules.Wait w = table().get(type);
        if (w == null) return null;
        boolean open = GateRules.open(w, MobStages.stage(), dim -> {
            ResourceLocation rl = ResourceLocation.tryParse(dim);
            return rl == null || LockedDimensions.openForAll(rl);
        });
        return open ? null : w;
    }

    /**
     * A boss's pattern is complete at pos: true when the boss has to wait, after the players
     * nearby were told why. The caller leaves the blocks as they are.
     */
    public static boolean refuse(Level level, BlockPos pos, EntityType<?> type) {
        if (!(level instanceof ServerLevel server)) return false;
        GateRules.Wait w = waiting(type);
        if (w == null) return false;
        tell(server, pos, type, w);
        return true;
    }

    /** Every boss of the list that enters a world fresh, by whatever way: by a command, or when its wait is over. */
    public static void onJoin(EntityJoinLevelEvent e) {
        if (!(e.getLevel() instanceof ServerLevel level)) return;
        Entity entity = e.getEntity();
        if (!table().containsKey(entity.getType())) return;
        if (e.loadedFromDisk() || entity.getPersistentData().getBoolean(AWAKE)) return;
        GateRules.Wait w = COMMAND.get() ? null : waiting(entity.getType());
        if (w == null) {
            entity.getPersistentData().putBoolean(AWAKE, true);
            return;
        }
        e.setCanceled(true);
        // a spawner tries again every few seconds: the log hears of it once a minute
        long now = level.getServer().getTickCount();
        if (now - loggedAt >= LOG_EVERY || now < loggedAt) {
            loggedAt = now;
            KronwerkeCore.LOGGER.info("bosses.gate: {} at {} waits for {}", EntityType.getKey(entity.getType()),
                    entity.blockPosition().toShortString(), w.isDimension() ? w.dimension() : w.stage());
        }
        tell(level, entity.blockPosition(), entity.getType(), w);
    }

    /** Runs a command's summon: what it makes passes the gate. */
    public static <T> T byCommand(Supplier<T> summon) {
        boolean before = COMMAND.get();
        COMMAND.set(true);
        try {
            return summon.get();
        } finally {
            COMMAND.set(before);
        }
    }

    private static void tell(ServerLevel level, BlockPos pos, EntityType<?> type, GateRules.Wait w) {
        Component what = w.isDimension() ? LockedDimensions.name(w.dimension()) : LockedItems.stageName(ResourceLocation.tryParse(w.stage()));
        String id = EntityType.getKey(type).toString();
        Component boss = FALLBACK_NAMES.containsKey(id)
                ? Component.translatableWithFallback("kronwerke.boss.name." + id.replace(':', '.'), FALLBACK_NAMES.get(id))
                : type.getDescription();
        // white, not grey: over stone or snow the grey of other hints is lost
        Component line = Component.translatableWithFallback("kronwerke.boss.asleep", "%s ist noch nicht offen. %s erwacht erst dann.",
                what.copy().withStyle(ChatFormatting.GOLD), boss.copy().withStyle(ChatFormatting.RED)).withStyle(ChatFormatting.WHITE);
        for (ServerPlayer p : level.players()) {
            if (p.blockPosition().distSqr(pos) <= TELL_RANGE * TELL_RANGE) p.displayClientMessage(line, true);
        }
    }
}
