package de.kronwerke.core.npc;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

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
 * the server tells it to. The figure, its movements and its lines are files on the server
 * (NpcStore; written by tools/npc/export.py) which the games fetch; the entity only says
 * which of them plays since when, so everybody near sees and hears the same.
 *
 * What plays is "line:&lt;name&gt;" (a spoken line with its movement) or "anim:&lt;name&gt;"; empty
 * means the figure stands at rest. A line without a movement of its own (a phrase) does not
 * take the place of what plays: it is said over it (say), on a channel of its own. A click
 * opens the villager's conversation (village/Talks).
 *
 * Left alone it does things by itself, but only while somebody is within 32 blocks to see
 * them: a small moment every now and then, and every few minutes a big number if somebody
 * stands within 12 blocks. Never the same twice in a row.
 */
public class NpcEntity extends Entity {
    private static final EntityDataAccessor<String> KIND = SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> ACT = SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> ACT_START = SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> SAY = SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> SAY_START = SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.INT);

    /** Set by the client: called there when a figure starts something, so its voice and its speech box can start with it. */
    public static Consumer<NpcEntity> onAct = e -> {
    };
    /** Set by the client: what a kind is called in the game's language, from the figure's files; null while they have not come. */
    public static Function<String, String> nameHere = kind -> null;
    /** Set by the client: called there when a figure starts to say a line over what it does. */
    public static Consumer<NpcEntity> onSay = e -> {
    };

    /** Where the head has turned to on this client, in degrees; the renderer eases it towards whoever looks. */
    public float lookTurn, lookNod;
    /** The renderer's memory on this client: what it drew last, what before that, and the game time of the change. */
    public String drawnAct = "", fromAct = "";
    public int drawnStart, fromStart, changed;

    private static final int SEEN = 32, CLOSE = 12;                 // blocks: somebody is there to see her; somebody stands before her
    private static final int APPROACH = 6;                          // blocks: somebody comes up to her
    private long busyUntil, sayingUntil, nextSmall, nextBig;        // game time; the server's
    private boolean alone = true;
    private String lastIdle = "", lastGesture = "", lastPhrase = "";
    private long nextApproach;                                      // game time before which coming close says nothing
    private boolean wasClose;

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
        builder.define(SAY, "");
        builder.define(SAY_START, 0);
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

    /** The line it says over what it does, or empty; it may have ended (see sayStart). */
    public String said() {
        return entityData.get(SAY);
    }

    /** Game time at which it began to say that line. */
    public int sayStart() {
        return entityData.get(SAY_START);
    }

    /** Starts a line or an animation for everybody who sees the figure. A line without a movement of its own is said over what plays. */
    public void act(String act) {
        if (act.startsWith("line:") && NpcActs.ticks(kind(), act) == 0 && NpcActs.saidTicks(kind(), act.substring(5)) > 0) {
            say(act.substring(5));
            return;
        }
        entityData.set(ACT, act);
        entityData.set(ACT_START, (int) level().getGameTime());
        busyUntil = level().getGameTime() + NpcActs.ticks(kind(), act);
    }

    /** Says a line over whatever the figure does, for everybody near; its movement goes on. */
    public void say(String line) {
        entityData.set(SAY, line);
        entityData.set(SAY_START, (int) level().getGameTime());
        sayingUntil = level().getGameTime() + NpcActs.saidTicks(kind(), line);
    }

    /**
     * A moment of a conversation (approach, greet, give, done, refuse, farewell): the figure plays
     * one of its gestures for it, unless a line with its own movement runs, and says one of its
     * recorded phrases for it over that, unless something is being said. Each picks another than
     * last time where there are several. Returns whether a phrase was said.
     */
    public boolean moment(String moment) {
        List<String> gestures = NpcActs.gestures(kind(), moment);
        if (!gestures.isEmpty() && !(act().startsWith("line:") && busy())) {
            String g = other(gestures, lastGesture);
            lastGesture = g;
            act("anim:" + g);
        }
        List<String> phrases = NpcActs.phrases(kind(), moment);
        if (phrases.isEmpty() || speaking()) return false;
        String p = other(phrases, lastPhrase);
        lastPhrase = p;
        say(p);
        return true;
    }

    private String other(List<String> from, String not) {
        if (from.size() == 1) return from.get(0);
        String pick;
        do {
            pick = from.get(random.nextInt(from.size()));
        } while (pick.equals(not));
        return pick;
    }

    /** Whether a line is being spoken, with its movement or over another. */
    public boolean speaking() {
        long now = level().getGameTime();
        return (act().startsWith("line:") && now < busyUntil) || now < sayingUntil;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide || tickCount % 10 != 0) return;
        long now = level().getGameTime();
        Player near = level().getNearestPlayer(this, SEEN);
        if (near == null) {
            alone = true;
            return;
        }
        // somebody comes close after nobody was near for a while: a word and a gesture for them
        boolean close = near.distanceToSqr(this) < APPROACH * APPROACH && !near.isSpectator();
        if (close && !wasClose && now >= nextApproach) {
            moment("approach");
            nextApproach = now + 1200;
        }
        if (close) nextApproach = Math.max(nextApproach, now + 600);
        wasClose = close;
        if (alone) {                                                // somebody has come: not at once, and the big number not for a while
            alone = false;
            nextSmall = Math.max(nextSmall, now + 60 + random.nextInt(120));
            nextBig = Math.max(nextBig, now + 500 + random.nextInt(700));
        }
        if (now < busyUntil) return;
        boolean big = now >= nextBig && near.distanceToSqr(this) < CLOSE * CLOSE;
        if (!big && now < nextSmall) return;
        NpcActs.Idle idle = NpcActs.pick(kind(), big, lastIdle, random);
        if (idle == null) {
            nextSmall = now + 200;
            return;
        }
        lastIdle = idle.name();
        act("anim:" + idle.name());
        nextSmall = busyUntil + 160 + random.nextInt(240);
        if (big) nextBig = busyUntil + 2400 + random.nextInt(2400);
    }

    /** Whether what the figure plays has not run out yet. */
    public boolean busy() {
        return level().getGameTime() < busyUntil;
    }

    /** Somebody talks to the figure: it does nothing by itself for that many ticks. */
    public void attend(int ticks) {
        long until = level().getGameTime() + ticks;
        nextSmall = Math.max(nextSmall, until);
        nextBig = Math.max(nextBig, until + 400);
    }

    /** Seconds since the act began, on this side's clock. */
    public float actSeconds(float partialTick) {
        return ((int) level().getGameTime() - actStart() + partialTick) / 20f;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (level().isClientSide && ACT_START.equals(key)) onAct.accept(this);
        if (level().isClientSide && SAY_START.equals(key)) onSay.accept(this);
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (level().isClientSide || hand != InteractionHand.MAIN_HAND) return InteractionResult.sidedSuccess(level().isClientSide);
        // a villager with a conversation (village/Talks) talks with whoever clicked
        if (player instanceof net.minecraft.server.level.ServerPlayer sp && de.kronwerke.core.village.Talks.open(sp, this)) return InteractionResult.SUCCESS;
        // one without: a click starts the greeting, also in the middle of something done by itself; a line that is said is not started again
        if (!speaking()) act("line:greeting");
        return InteractionResult.SUCCESS;
    }

    /**
     * What the figure is called where the game names an entity: by its kind, not by the one type they all share. The name
     * comes with the figure's files (lines.json), so a new figure or a new name needs no update of any game. A game names
     * it in its own language from there; the language files hold the names of the first figures for a game that has not
     * fetched the files yet, or files written before they named it. What the server says itself goes to games in any
     * language: the key, with the name from the server's files for a game that does not know the key.
     */
    @Override
    protected Component getTypeName() {
        String key = "kronwerke.npc." + kind();
        String name = level().isClientSide ? nameHere.apply(kind()) : null;
        if (name != null) return Component.literal(name);
        if (level().isClientSide) return Component.translatable(key);
        name = NpcActs.name(kind());
        return name == null ? Component.translatable(key) : Component.translatableWithFallback(key, name);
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
