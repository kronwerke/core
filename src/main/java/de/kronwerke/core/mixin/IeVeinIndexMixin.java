package de.kronwerke.core.mixin;

import com.google.common.collect.Multimap;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import de.kronwerke.core.perf.VeinIndex;
import de.kronwerke.core.perf.WorldgenSkips;
import net.minecraft.server.level.ColumnPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Collection;

/** Immersive Engineering's vein overlap check looks only at nearby veins, see VeinIndex. */
@Pseudo
@Mixin(targets = "blusunrize.immersiveengineering.api.excavator.ExcavatorHandler", remap = false)
public abstract class IeVeinIndexMixin {

    @WrapOperation(method = "generatePotentialVein", at = @At(value = "INVOKE",
            target = "Lcom/google/common/collect/Multimap;get(Ljava/lang/Object;)Ljava/util/Collection;"), require = 0)
    private static Collection<?> kronwerke$nearbyVeins(Multimap<?, ?> veins, Object dimension, Operation<Collection<?>> original,
                                                     @Local(ordinal = 0) ColumnPos pos) {
        Collection<?> all = original.call(veins, dimension);
        return WorldgenSkips.veinIndex() ? VeinIndex.near(dimension, all, pos) : all;
    }
}
