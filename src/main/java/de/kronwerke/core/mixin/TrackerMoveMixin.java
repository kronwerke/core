package de.kronwerke.core.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import de.kronwerke.core.perf.TrackerRefresh;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectCollection;
import it.unimi.dsi.fastutil.objects.ObjectLists;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * ChunkMap.move walks every tracked entity of the dimension for the moving player. When the
 * player's check is not due (TrackerRefresh), only its own entry is walked: the others still
 * learn where it is.
 */
@Mixin(ChunkMap.class)
public abstract class TrackerMoveMixin {

    @WrapOperation(method = "move", at = @At(value = "INVOKE",
            target = "Lit/unimi/dsi/fastutil/ints/Int2ObjectMap;values()Lit/unimi/dsi/fastutil/objects/ObjectCollection;"))
    @SuppressWarnings({"rawtypes", "unchecked"})
    private ObjectCollection kronwerke$onlyWhenDue(Int2ObjectMap map, Operation<ObjectCollection> original, @Local(argsOnly = true) ServerPlayer player) {
        if (TrackerRefresh.due(player)) return original.call(map);
        Object own = map.get(player.getId());
        return own == null ? ObjectLists.emptyList() : ObjectLists.singleton(own);
    }
}
