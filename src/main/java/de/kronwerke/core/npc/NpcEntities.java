package de.kronwerke.core.npc;

import de.kronwerke.core.KronwerkeCore;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The one entity type every villager of the spawn is an instance of; which of them one is, is the entity's kind. */
public final class NpcEntities {
    public static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, KronwerkeCore.MOD_ID);
    public static final DeferredHolder<EntityType<?>, EntityType<NpcEntity>> NPC = TYPES.register("npc",
            () -> EntityType.Builder.<NpcEntity>of(NpcEntity::new, MobCategory.MISC).sized(0.7f, 2.0f).eyeHeight(1.75f).clientTrackingRange(8).updateInterval(20)
                    .fireImmune().build(KronwerkeCore.MOD_ID + ":npc"));

    private NpcEntities() {
    }

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
    }
}
