package de.kronwerke.core.mixin;

import net.minecraft.server.level.DistanceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The simulation distance that applies in a dimension, which ServerCore may have lowered. */
@Mixin(DistanceManager.class)
public interface BenchDistanceAccessor {
    @Accessor("simulationDistance")
    int kronwerke$simulationDistance();
}
