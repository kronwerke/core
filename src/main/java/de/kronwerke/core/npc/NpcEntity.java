package de.kronwerke.core.npc;

import java.util.function.Consumer;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * A villager of the spawn: stands where it was put, cannot be hurt or pushed, and plays what
 * the server tells it to. The figure, its movements and its lines are resources of the
 * client (assets/kronwerke/npc/&lt;kind&gt;, written by tools/npc/export.py); the server only
 * says which of them plays since when, so everybody near sees and hears the same.
 *
 * What plays is "line:&lt;name&gt;" (a spoken line with its movement) or "anim:&lt;name&gt;"; empty
 * means the figure stands at rest.
 */
public class NpcEntity extends Entity {
    private static final EntityDataAccessor<String> KIND = SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> ACT = SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> ACT_START = SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.INT);

    /** Set by the client: called there when a figure starts something, so its voice and its speech box can start with it. */
    public static Consumer<NpcEntity> onAct = e -> {
    };

    /** Where the head has turned to on this client, in degrees; the renderer eases it towards whoever looks. */
    public float lookTurn, lookNod;

    public NpcEntity(EntityType<? extends NpcEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(KIND, "sorceress");
        builder.define(ACT, "");
        builder.define(ACT_START, 0);
    }

    public String kind() {
        return entityData.get(KIND);
    }

    public void kind(String kind) {
        entityData.set(KIND, kind);
    }

    public String act() {
        return entityData.get(ACT);
    }

    /** Game time at which the act began. */
    public int actStart() {
        return entityData.get(ACT_START);
    }

    /** Starts a line or an animation for everybody who sees the figure. */
    public void act(String act) {
        entityData.set(ACT, act);
        entityData.set(ACT_START, (int) level().getGameTime());
    }

    /** Seconds since the act began, on this side's clock. */
    public float actSeconds(float partialTick) {
        return ((int) level().getGameTime() - actStart() + partialTick) / 20f;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (level().isClientSide && ACT_START.equals(key)) onAct.accept(this);
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (!level().isClientSide && hand == InteractionHand.MAIN_HAND) act("line:greeting");
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    /** What the figure is called where the game names an entity: by its kind, not by the one type they all share. */
    @Override
    protected Component getTypeName() {
        return Component.translatable("kronwerke.npc." + kind());
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean skipAttackInteraction(Entity attacker) {
        return true;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("Kind")) kind(tag.getString("Kind"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putString("Kind", kind());
    }
}
