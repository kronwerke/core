package de.kronwerke.core.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import de.kronwerke.core.boss.BossGate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.commands.SummonCommand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;

/** /summon and /execute summon make their entity here; a boss made so passes the boss gate. */
@Mixin(SummonCommand.class)
public abstract class CommandSummonMixin {
    @WrapMethod(method = "createEntity", require = 1)
    private static Entity kronwerke$asCommand(CommandSourceStack source, Holder.Reference<EntityType<?>> type, Vec3 pos, CompoundTag tag,
                                              boolean randomize, Operation<Entity> original) {
        return BossGate.byCommand(() -> original.call(source, type, pos, tag, randomize));
    }
}
