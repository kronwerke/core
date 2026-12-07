package de.kronwerke.core.mixin;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** The block entities a dimension ticks. */
@Mixin(Level.class)
public interface BenchLevelAccessor {
    @Accessor("blockEntityTickers")
    List<TickingBlockEntity> kronwerke$blockEntityTickers();
}
