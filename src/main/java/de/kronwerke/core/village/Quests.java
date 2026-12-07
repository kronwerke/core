package de.kronwerke.core.village;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.Text;
import de.kronwerke.core.link.Role;
import de.kronwerke.core.village.logic.Cond;
import de.kronwerke.core.village.logic.Fighters;
import de.kronwerke.core.village.logic.ItemSpec;
import de.kronwerke.core.village.logic.LockRule;
import de.kronwerke.core.village.logic.PlayerState;
import de.kronwerke.core.village.logic.QuestDef;
import de.kronwerke.core.village.logic.Seen;
import de.kronwerke.core.village.logic.Texts;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The quests of the villagers: taking one, counting its tasks as things happen in the world,
 * handing things over, finishing it and giving what it rewards. The quests themselves are
 * data (Village); what a player has done is the player's state (States). Everything is
 * decided here, on the server; a game is only told what to show (view).
 */
public final class Quests {
    private static final ResourceLocation BUFF = ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "village");

    /** Players whose game is to be told what it shows; sent once a second at most. */
    private static final Set<UUID> SHOW = new HashSet<>();
    /** What each game was last told, so nothing is sent that changes nothing. */
    private static final Map<UUID, String> SENT = new HashMap<>();
    /** The chunk each player was last seen in. */
    private static final Map<UUID, Long> CHUNK = new HashMap<>();
    /** Quests a player was told are ready to be handed in, so it is said once. */
    private static final Map<UUID, Set<String>> READY = new HashMap<>();

    private Quests() {
    }

    // ---- what conditions and tasks are asked against ----

    /** A player's state and inventory as the conditions and the tasks' arithmetic see them. */
    public static final class Facts implements Cond.Facts, QuestDef.Live {
        private final ServerPlayer p;
        private final PlayerState s;
        private final Village.Data data = Village.data();

        Facts(ServerPlayer p) {
            this.p = p;
            this.s = States.of(p);
        }

        @Override
        public boolean done(String quest) {
            return s.done(quest);
        }

        @Override
        public boolean active(String quest) {
            return s.active(quest);
        }

        @Override
        public boolean ready(String quest) {
            QuestDef def = data.quests().get(quest);
            return def != null && def.ready(s.quests.get(quest), this);
        }

        @Override
        public boolean available(String quest) {
            QuestDef def = data.quests().get(quest);
            return def != null && def.open(s.quests.get(quest), now(), data.clock()) && Cond.holds(def.requires(), this);
        }

        @Override
        public boolean unlock(String name) {
            return s.unlocks.contains(name);
        }

        @Override
        public int stage() {
            return de.kronwerke.core.mobs.MobStages.stageKnown() ? de.kronwerke.core.mobs.MobStages.stage() : 1;
        }

        @Override
        public int carried(String item) {
            int n = 0;
            for (ItemStack stack : p.getInventory().items) if (matches(stack, item)) n += stack.getCount();
            for (ItemStack stack : p.getInventory().offhand) if (matches(stack, item)) n += stack.getCount();
            return n;
        }

        @Override
        public boolean flag(String name) {
            return s.flags.contains(name);
        }

        @Override
        public long counter(String name) {
            return s.counter(name);
        }

        @Override
        public long points(String name) {
            return s.points(name);
        }

        @Override
        public boolean knows(String kind) {
            return s.known.contains(kind);
        }

        @Override
        public int seen(String dimension) {
            return s.seen(dimension);
        }

        @Override
        public java.time.LocalDate today() {
            return data.clock().day(now());
        }

        @Override
        public boolean exists(String item) {
            ResourceLocation id = ResourceLocation.tryParse(item);
            return id != null && BuiltInRegistries.ITEM.containsKey(id);
        }
    }

    /** Seconds since 1970. */
    static long now() {
        return System.currentTimeMillis() / 1000;
    }

    public static Facts facts(ServerPlayer p) {
        return new Facts(p);
    }

    /** Whether a stack is the item a spec names: an id, or a #tag, and the components the spec asks for (logic/ItemSpec). */
    static boolean matches(ItemStack stack, String spec) {
        if (stack.isEmpty()) return false;
        ItemSpec s;
        try {
            s = ItemSpec.of(spec);
        } catch (IllegalArgumentException e) {
            return false;
        }
        if (s.tag()) {
            ResourceLocation tag = ResourceLocation.tryParse(s.id());
            if (tag == null || !stack.is(TagKey.create(Registries.ITEM, tag))) return false;
        } else if (!BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().equals(s.id())) {
            return false;
        }
        for (Map.Entry<String, JsonElement> c : s.components().entrySet()) {
            DataComponentType<?> type = component(c.getKey());
            if (type == null || !ItemSpec.same(c.getValue(), encode(type, stack))) return false;
        }
        return true;
    }

    private static DataComponentType<?> component(String name) {
        ResourceLocation rl = ResourceLocation.tryParse(name);
        return rl == null ? null : BuiltInRegistries.DATA_COMPONENT_TYPE.get(rl);
    }

    /** A component's value on the stack as its codec writes it, or null when the stack has none. */
    private static <T> JsonElement encode(DataComponentType<T> type, ItemStack stack) {
        T value = stack.get(type);
        if (value == null || type.codec() == null) return null;
        return type.codec().encodeStart(ops(), value).result().orElse(null);
    }

    /** Sets a component the spec names on a stack made for a label; a value that does not read is left out. */
    private static <T> void decode(DataComponentType<T> type, JsonElement value, ItemStack stack) {
        if (type.codec() == null) return;
        type.codec().parse(ops(), value).result().ifPresent(v -> stack.set(type, v));
    }

    /** JSON with the server's registries, so a component that names a registry entry reads and writes. */
    private static com.mojang.serialization.DynamicOps<JsonElement> ops() {
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server == null ? com.mojang.serialization.JsonOps.INSTANCE : RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, server.registryAccess());
    }

    /** An item's name for the journal; one with components is named as the stack with them (an iron honeycomb, not a honeycomb). */
    private static MutableComponent itemName(String spec) {
        try {
            ItemSpec s = ItemSpec.of(spec);
            Item item = s.hasComponents() ? BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(s.id())).orElse(null) : null;
            if (item != null) {
                ItemStack stack = new ItemStack(item);
                for (Map.Entry<String, JsonElement> c : s.components().entrySet()) {
                    DataComponentType<?> type = component(c.getKey());
                    if (type != null) decode(type, c.getValue(), stack);
                }
                return stack.getHoverName().copy();
            }
        } catch (RuntimeException e) {
            // a spec that does not read is named as it is written
        }
        return Text.item(spec);
    }

    private static boolean matches(EntityType<?> type, String spec) {
        if (spec.startsWith("#")) {
            ResourceLocation tag = ResourceLocation.tryParse(spec.substring(1));
            return tag != null && type.is(TagKey.create(Registries.ENTITY_TYPE, tag));
        }
        return EntityType.getKey(type).toString().equals(spec);
    }

    /** The name chunks seen here are counted under: the dimension, or role/dimension on a side world whose ground is not the main world's. */
    static String world(ServerLevel level) {
        String dim = level.dimension().location().toString();
        return Role.main() || de.kronwerke.core.portal.Dimensions.dimensionServer() ? dim : Role.role() + "/" + dim;
    }

    // ---- a quest's life ----

    /** Takes a quest. Without force only one that can be taken (not taken yet, and what it requires holds). */
    public static boolean start(ServerPlayer p, String id, boolean force) {
        QuestDef def = Village.data().quests().get(id);
        if (def == null) return false;
        PlayerState s = States.of(p);
        Facts f = facts(p);
        if (!force && !f.available(id)) return false;
        if (s.active(id)) return false;
        PlayerState.Quest before = s.quests.get(id);
        PlayerState.Quest run = def.begin(f, now());
        // a quest taken again (one that repeats) keeps how often it was done, and is said to be ready anew
        if (before != null) run.runs = before.runs;
        s.quests.put(id, run);
        Set<String> told = READY.get(p.getUUID());
        if (told != null) told.remove(id);
        // a quest the player has just taken is the one they want to see; one an operator gives does not push the followed aside
        if (!force || s.followed.isEmpty() || !s.active(s.followed)) s.followed = id;
        States.changed(p);
        p.sendSystemMessage(Text.t("village.quest.started", "Neue Aufgabe: %s", title(def, p)).withStyle(ChatFormatting.GOLD));
        p.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.9f, 1f);
        check(p);
        return true;
    }

    /** Takes what the quest's give tasks still want out of the player's inventory. Returns how many items were taken. */
    public static int handIn(ServerPlayer p, String id) {
        QuestDef def = Village.data().quests().get(id);
        PlayerState s = States.of(p);
        PlayerState.Quest q = s.quests.get(id);
        if (def == null || q == null || !PlayerState.ACTIVE.equals(q.state)) return 0;
        int all = 0;
        for (QuestDef.Task t : def.tasks()) {
            if (!t.type().equals("give")) continue;
            long want = t.count() - q.tasks.getOrDefault(t.id(), 0L);
            List<ItemStack> from = new ArrayList<>(p.getInventory().items);
            from.addAll(p.getInventory().offhand);
            for (ItemStack stack : from) {
                if (want <= 0) break;
                if (!matches(stack, t.str("item"))) continue;
                int take = (int) Math.min(want, stack.getCount());
                stack.shrink(take);
                want -= take;
                all += take;
                QuestDef.add(t, q, take);
            }
        }
        if (all > 0) {
            p.inventoryMenu.broadcastChanges();
            States.changed(p);
            check(p);
        }
        return all;
    }

    /** Ends a quest and gives what it rewards. Without force only when every task is done. */
    public static boolean finish(ServerPlayer p, String id, boolean force) {
        QuestDef def = Village.data().quests().get(id);
        PlayerState s = States.of(p);
        PlayerState.Quest q = s.quests.get(id);
        if (def == null) return false;
        if (q == null) {
            if (!force) return false;
            q = def.begin(facts(p), now());
            s.quests.put(id, q);
        }
        if (PlayerState.DONE.equals(q.state)) return false;
        if (!force && !def.ready(q, facts(p))) return false;
        q.state = PlayerState.DONE;
        q.finished = now();
        q.runs++;
        if (s.followed.equals(id)) {
            s.followed = "";
            for (Map.Entry<String, PlayerState.Quest> e : s.quests.entrySet()) {
                if (PlayerState.ACTIVE.equals(e.getValue().state) && Village.data().quests().containsKey(e.getKey())) {
                    s.followed = e.getKey();
                    break;
                }
            }
        }
        p.sendSystemMessage(Text.t("village.quest.finished", "Abgeschlossen: %s", title(def, p)).withStyle(ChatFormatting.GREEN));
        p.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6f, 1.2f);
        String lang = Unlocks.lang(p);
        for (JsonObject r : def.rewards()) {
            Component label = rewardLabel(r, lang);
            if (label != null && !r.has("unlock")) p.sendSystemMessage(Component.literal("  + ").withStyle(ChatFormatting.GRAY).append(label.copy().withStyle(ChatFormatting.WHITE)));
            reward(p, s, r);
        }
        buffs(p);
        States.changed(p);
        return true;
    }

    /** Forgets a quest of a player, running or finished; what it gave stays. */
    public static boolean reset(ServerPlayer p, String id) {
        PlayerState s = States.of(p);
        if (s.quests.remove(id) == null) return false;
        if (s.followed.equals(id)) s.followed = "";
        Set<String> told = READY.get(p.getUUID());
        if (told != null) told.remove(id);
        States.changed(p);
        return true;
    }

    /** Counts a task of a running quest on by hand; without a task's name every counted task is set done. Returns whether anything changed. */
    public static boolean advance(ServerPlayer p, String id, String task, long amount) {
        QuestDef def = Village.data().quests().get(id);
        PlayerState.Quest q = States.of(p).quests.get(id);
        if (def == null || q == null || !PlayerState.ACTIVE.equals(q.state)) return false;
        boolean any = false;
        for (QuestDef.Task t : def.tasks()) {
            if (task != null && !t.id().equals(task)) continue;
            if (!t.counted()) continue;
            any |= QuestDef.add(t, q, task == null ? t.count() : amount) > 0;
        }
        if (any) {
            States.changed(p);
            check(p);
        }
        return any;
    }

    /** Raises a named counter (a negative amount lowers it, not below zero). */
    public static long counter(ServerPlayer p, String name, long add) {
        PlayerState s = States.of(p);
        long now = Math.max(0, s.counter(name) + add);
        s.counters.put(name, now);
        States.changed(p);
        check(p);
        return now;
    }

    public static long points(ServerPlayer p, String name, long add) {
        PlayerState s = States.of(p);
        long now = Math.max(0, s.points(name) + add);
        s.points.put(name, now);
        States.changed(p);
        return now;
    }

    /** The journal: the quest the tracker shows, or none. */
    static void follow(ServerPlayer p, String quest) {
        PlayerState s = States.of(p);
        String want = s.active(quest) ? quest : "";
        if (want.equals(s.followed)) return;
        s.followed = want;
        States.changed(p);
    }

    /** A conversation with a villager began. */
    static void talkedTo(ServerPlayer p, String kind) {
        PlayerState s = States.of(p);
        boolean any = s.known.add(kind);
        for (Map.Entry<String, PlayerState.Quest> e : s.quests.entrySet()) {
            QuestDef def = Village.data().quests().get(e.getKey());
            if (def == null || !PlayerState.ACTIVE.equals(e.getValue().state)) continue;
            for (QuestDef.Task t : def.tasks()) if (t.type().equals("talk") && t.str("npc").equals(kind)) any |= QuestDef.add(t, e.getValue(), 1) > 0;
        }
        if (any) States.changed(p);
    }

    private static void reward(ServerPlayer p, PlayerState s, JsonObject r) {
        try {
            int count = r.has("count") ? r.get("count").getAsInt() : 1;
            if (r.has("item")) {
                Item item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(r.get("item").getAsString())).orElse(null);
                if (item == null) {
                    KronwerkeCore.LOGGER.warn("village: a reward names the item {}, which does not exist", r.get("item").getAsString());
                    return;
                }
                while (count > 0) {
                    ItemStack stack = new ItemStack(item, Math.min(count, item.getDefaultMaxStackSize()));
                    count -= stack.getCount();
                    mark(stack, r, p);
                    p.getInventory().placeItemBackInInventory(stack);
                }
            } else if (r.has("unlock")) {
                Unlocks.grant(p, r.get("unlock").getAsString());
            } else if (r.has("points")) {
                s.points.merge(r.get("points").getAsString(), (long) count, Long::sum);
            } else if (r.has("effect")) {
                s.effects.merge(r.get("effect").getAsString(), r.has("level") ? Math.max(1, r.get("level").getAsInt()) : 1, Math::max);
            } else if (r.has("attribute")) {
                s.attributes.merge(r.get("attribute").getAsString(), r.has("amount") ? r.get("amount").getAsDouble() : 1.0, Double::sum);
            } else if (r.has("counter")) {
                s.counters.merge(r.get("counter").getAsString(), (long) count, Long::sum);
            } else if (r.has("command")) {
                command(p, r.get("command").getAsString());
            }
        } catch (RuntimeException e) {
            KronwerkeCore.LOGGER.warn("village: the reward {} could not be given to {}: {}", r, p.getGameProfile().getName(), e.toString());
        }
    }

    /**
     * A reward item that is a keepsake: its own name and lines under it in the player's language
     * (%player% and %date% are filled in), and the glint if asked for. Without these it stays
     * the plain item.
     */
    private static void mark(ItemStack stack, JsonObject r, ServerPlayer p) {
        String lang = Unlocks.lang(p);
        if (r.has("name")) stack.set(DataComponents.CUSTOM_NAME, Component.literal(fill(Texts.pick(r.get("name"), lang), p, lang)).withStyle(s -> s.withItalic(false)));
        if (r.get("lore") instanceof JsonArray lines) {
            List<Component> lore = new ArrayList<>();
            for (JsonElement line : lines) lore.add(Component.literal(fill(Texts.pick(line, lang), p, lang)).withStyle(s -> s.withItalic(true).withColor(ChatFormatting.GRAY)));
            stack.set(DataComponents.LORE, new ItemLore(lore));
        }
        if (r.has("glint") && r.get("glint").getAsBoolean()) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
    }

    private static String fill(String text, ServerPlayer p, String lang) {
        java.time.LocalDate today = java.time.LocalDate.now();
        String date = lang.equals("de") ? today.format(java.time.format.DateTimeFormatter.ofPattern("d.M.yyyy")) : today.toString();
        return text.replace("%player%", p.getGameProfile().getName()).replace("%date%", date);
    }

    static void command(ServerPlayer p, String command) {
        p.server.getCommands().performPrefixedCommand(p.server.createCommandSourceStack().withSuppressedOutput(), command.replace("%player%", p.getGameProfile().getName()));
    }

    // ---- lasting effects ----

    /** Puts the player's lasting effects and attribute changes back where they are missing: after death, milk, a move. */
    static void buffs(ServerPlayer p) {
        PlayerState s = States.of(p);
        for (Map.Entry<String, Integer> e : s.effects.entrySet()) {
            Holder<MobEffect> effect = effect(e.getKey());
            if (effect == null) continue;
            int level = e.getValue() - 1;
            MobEffectInstance has = p.getEffect(effect);
            if (has == null || has.getAmplifier() < level || (has.getAmplifier() == level && !has.isInfiniteDuration())) {
                p.addEffect(new MobEffectInstance(effect, MobEffectInstance.INFINITE_DURATION, level, true, false, true));
            }
        }
        for (Map.Entry<String, Double> e : s.attributes.entrySet()) {
            AttributeInstance inst = attribute(p, e.getKey());
            if (inst == null) continue;
            AttributeModifier has = inst.getModifier(BUFF);
            if (has == null || has.amount() != e.getValue()) inst.addOrReplacePermanentModifier(new AttributeModifier(BUFF, e.getValue(), AttributeModifier.Operation.ADD_VALUE));
        }
    }

    /** Takes from the player what a state gave that is given up (a reset). */
    static void takeBuffs(ServerPlayer p, PlayerState old) {
        for (String id : old.effects.keySet()) {
            Holder<MobEffect> effect = effect(id);
            MobEffectInstance has = effect == null ? null : p.getEffect(effect);
            if (has != null && has.isInfiniteDuration()) p.removeEffect(effect);
        }
        for (String id : old.attributes.keySet()) {
            AttributeInstance inst = attribute(p, id);
            if (inst != null) inst.removeModifier(BUFF);
        }
    }

    private static Holder<MobEffect> effect(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl == null ? null : BuiltInRegistries.MOB_EFFECT.getHolder(rl).orElse(null);
    }

    private static AttributeInstance attribute(ServerPlayer p, String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        Holder<Attribute> a = rl == null ? null : BuiltInRegistries.ATTRIBUTE.getHolder(rl).orElse(null);
        return a == null ? null : p.getAttribute(a);
    }

    // ---- what happens in the world ----

    static void killed(ServerPlayer p, EntityType<?> type) {
        count(p, "kill", t -> matches(type, t.str("entity")), 1);
    }

    /** Bosses as the tag of all mods and Core's own list of bosses that grow with the group name them. */
    private static final TagKey<EntityType<?>> BOSSES = TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath("c", "bosses"));
    private static final Fighters FIGHTERS = new Fighters();

    static boolean boss(LivingEntity e) {
        return e.getType().is(BOSSES) || de.kronwerke.core.boss.BossScaling.bossTypes().contains(e.getType());
    }

    /** Something was hurt: a player who hurts a boss is remembered as one of its fighters. */
    static void hurt(LivingEntity target, DamageSource source) {
        if (!(target.level() instanceof ServerLevel level) || !(source.getEntity() instanceof ServerPlayer p) || !Village.real(p) || !boss(target)) return;
        FIGHTERS.hurt(target.getUUID(), p.getUUID(), level.getGameTime());
    }

    /** Something died: it counts for whoever killed it, and a boss for everybody who fought it in the last minute, on this server. */
    static void died(LivingEntity dead, DamageSource source) {
        if (!(dead.level() instanceof ServerLevel level)) return;
        Set<ServerPlayer> credited = new java.util.LinkedHashSet<>();
        if (source.getEntity() instanceof ServerPlayer p && Village.real(p)) credited.add(p);
        if (boss(dead)) {
            for (UUID id : FIGHTERS.died(dead.getUUID(), level.getGameTime())) {
                ServerPlayer p = level.getServer().getPlayerList().getPlayer(id);
                if (p != null && Village.real(p)) credited.add(p);
            }
        }
        for (ServerPlayer p : credited) killed(p, dead.getType());
    }

    static void forgetFights(MinecraftServer server) {
        FIGHTERS.forgetOld(server.overworld().getGameTime());
    }

    static void crafted(ServerPlayer p, ItemStack made) {
        if (made.isEmpty()) return;
        count(p, "craft", t -> matches(made, t.str("item")), made.getCount());
    }

    /** Where an animal keeps the players it was caught by, in its own saved data. */
    private static final String CAUGHT = KronwerkeCore.MOD_ID + ":caught_by";

    /**
     * An animal was caught by the player (the item that catches calls this once, when the animal
     * goes in; docs/VILLAGE.md, "catch"). It counts for the player's catch tasks once per animal: the
     * animal keeps who caught it in its own data, which goes into the item with it and comes out on
     * release, so letting it go and catching it again counts nothing. Returns whether it counted.
     */
    public static boolean caught(ServerPlayer p, net.minecraft.world.entity.Entity animal) {
        if (p instanceof net.neoforged.neoforge.common.util.FakePlayer || animal == null) return false;
        net.minecraft.nbt.CompoundTag data = animal.getPersistentData();
        net.minecraft.nbt.ListTag by = data.getList(CAUGHT, net.minecraft.nbt.Tag.TAG_STRING);
        String who = p.getUUID().toString();
        for (int i = 0; i < by.size(); i++) if (by.getString(i).equals(who)) return false;
        by.add(net.minecraft.nbt.StringTag.valueOf(who));
        data.put(CAUGHT, by);
        EntityType<?> type = animal.getType();
        count(p, "catch", t -> matches(type, t.str("entity")), 1);
        return true;
    }

    private static void count(ServerPlayer p, String type, java.util.function.Predicate<QuestDef.Task> which, long amount) {
        PlayerState s = States.of(p);
        if (s.quests.isEmpty()) return;
        boolean any = false;
        for (Map.Entry<String, PlayerState.Quest> e : s.quests.entrySet()) {
            QuestDef def = Village.data().quests().get(e.getKey());
            if (def == null || !PlayerState.ACTIVE.equals(e.getValue().state)) continue;
            for (QuestDef.Task t : def.tasks()) if (t.type().equals(type) && which.test(t)) any |= QuestDef.add(t, e.getValue(), amount) > 0;
        }
        if (any) {
            States.changed(p);
            check(p);
        }
    }

    /** Once a second for every player: the chunks around are seen, places are reached, and a quest whose last task is done is said or ended. */
    static void second(ServerPlayer p) {
        if (p.isSpectator()) return;
        PlayerState s = States.of(p);
        Village.Data data = Village.data();
        ServerLevel level = p.serverLevel();
        ChunkPos at = p.chunkPosition();
        long here = at.toLong() ^ ((long) level.dimension().location().hashCode() << 17);
        Long last = CHUNK.put(p.getUUID(), here);
        if (!data.quests().isEmpty() && (last == null || last != here)) {
            String world = world(level);
            Seen seen = s.seen.computeIfAbsent(world, w -> new Seen());
            boolean fresh = false;
            int r = data.exploreRadius();
            for (int x = at.x - r; x <= at.x + r; x++) {
                for (int z = at.z - r; z <= at.z + r; z++) {
                    if (de.kronwerke.core.worldgen.WorldEdge.beyondChunk(level.dimension(), x, z)) continue;
                    fresh |= seen.mark(x, z);
                }
            }
            if (fresh) {
                States.touched(p);
                if (counts(s, data, "explore", world)) show(p);
            }
        }
        if (s.quests.isEmpty()) return;
        boolean any = false;
        for (Map.Entry<String, PlayerState.Quest> e : s.quests.entrySet()) {
            QuestDef def = data.quests().get(e.getKey());
            if (def == null || !PlayerState.ACTIVE.equals(e.getValue().state)) continue;
            for (QuestDef.Task t : def.tasks()) {
                if (t.type().equals("visit") && e.getValue().tasks.getOrDefault(t.id(), 0L) < 1 && at(p, level, t)) any |= QuestDef.add(t, e.getValue(), 1) > 0;
            }
        }
        if (any) States.changed(p);
        check(p);
    }

    /** Whether a running quest has a task of that kind that looks at this world. */
    private static boolean counts(PlayerState s, Village.Data data, String type, String world) {
        for (Map.Entry<String, PlayerState.Quest> e : s.quests.entrySet()) {
            QuestDef def = data.quests().get(e.getKey());
            if (def == null || !PlayerState.ACTIVE.equals(e.getValue().state)) continue;
            for (QuestDef.Task t : def.tasks()) if (t.type().equals(type) && t.str("dimension").equals(world)) return true;
        }
        return false;
    }

    private static boolean at(ServerPlayer p, ServerLevel level, QuestDef.Task t) {
        JsonObject d = t.def();
        try {
            if (d.has("dimension") && !world(level).equals(d.get("dimension").getAsString())) return false;
            if (d.has("pos")) {
                JsonArray pos = d.getAsJsonArray("pos");
                double r = d.has("radius") ? d.get("radius").getAsDouble() : 16;
                double dx = p.getX() - pos.get(0).getAsDouble(), dz = p.getZ() - pos.get(pos.size() - 1).getAsDouble();
                double dy = pos.size() >= 3 ? p.getY() - pos.get(1).getAsDouble() : 0;
                if (dx * dx + dy * dy + dz * dz > r * r) return false;
            }
            if (d.has("biome")) {
                String spec = d.get("biome").getAsString();
                Holder<Biome> biome = level.getBiome(p.blockPosition());
                ResourceLocation id = ResourceLocation.tryParse(spec.startsWith("#") ? spec.substring(1) : spec);
                if (id == null || !(spec.startsWith("#") ? biome.is(TagKey.create(Registries.BIOME, id)) : biome.is(id))) return false;
            }
            if (d.has("structure")) {
                String spec = d.get("structure").getAsString();
                ResourceLocation id = ResourceLocation.tryParse(spec.startsWith("#") ? spec.substring(1) : spec);
                if (id == null) return false;
                TagKey<Structure> tag = TagKey.create(Registries.STRUCTURE, id);
                if (!level.structureManager().getStructureWithPieceAt(p.blockPosition(), h -> spec.startsWith("#") ? h.is(tag) : h.is(id)).isValid()) return false;
            }
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** After anything that can finish a task: a quest that ends by itself ends, and one that is handed in at the villager is said to be ready, once. */
    static void check(ServerPlayer p) {
        PlayerState s = States.of(p);
        if (s.quests.isEmpty()) return;
        Facts f = facts(p);
        Set<String> told = READY.computeIfAbsent(p.getUUID(), id -> new HashSet<>());
        List<String> end = new ArrayList<>();
        boolean changed = false;
        for (Map.Entry<String, PlayerState.Quest> e : s.quests.entrySet()) {
            QuestDef def = Village.data().quests().get(e.getKey());
            if (def == null || !PlayerState.ACTIVE.equals(e.getValue().state)) continue;
            boolean ready = def.ready(e.getValue(), f);
            if (ready && def.auto()) {
                end.add(def.id());
            } else if (ready && told.add(def.id())) {
                p.sendSystemMessage(Text.t("village.quest.ready", "Alles erledigt: %s. Zurück zu: %s.", title(def, p),
                        Component.literal(Village.data().name(def.kind(), Unlocks.lang(p))).withStyle(ChatFormatting.GOLD)).withStyle(ChatFormatting.YELLOW));
                p.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.7f, 0.8f);
                changed = true;
            } else if (!ready && told.remove(def.id())) {
                changed = true;             // a carried item was put down again
            }
        }
        for (String id : end) finish(p, id, false);
        if (changed) show(p);
    }

    // ---- what a game shows ----

    /** The player's game is told what the journal and the tracker show, with the next second. */
    static void show(ServerPlayer p) {
        SHOW.add(p.getUUID());
    }

    static void reloaded(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) show(p);
    }

    static void flush(MinecraftServer server) {
        if (SHOW.isEmpty()) return;
        for (UUID id : SHOW) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) send(p);
        }
        SHOW.clear();
    }

    static void send(ServerPlayer p) {
        JsonObject view = view(p);
        String text = view.toString();
        if (text.equals(SENT.put(p.getUUID(), text))) return;
        PacketDistributor.sendToPlayer(p, new VillageNet.View(VillageNet.pack(view)));
    }

    static void joined(ServerPlayer p) {
        SENT.remove(p.getUUID());
        CHUNK.remove(p.getUUID());
        // what was ready before the player left is not announced again
        Set<String> told = new HashSet<>();
        PlayerState s = States.of(p);
        Facts f = facts(p);
        for (Map.Entry<String, PlayerState.Quest> e : s.quests.entrySet()) {
            QuestDef def = Village.data().quests().get(e.getKey());
            if (def != null && def.ready(e.getValue(), f)) told.add(def.id());
        }
        READY.put(p.getUUID(), told);
        buffs(p);
        send(p);
    }

    static void left(ServerPlayer p) {
        SENT.remove(p.getUUID());
        SHOW.remove(p.getUUID());
        CHUNK.remove(p.getUUID());
        READY.remove(p.getUUID());
    }

    private static MutableComponent title(QuestDef def, ServerPlayer p) {
        String t = Texts.pick(def.title(), Unlocks.lang(p));
        return Component.literal(t.isEmpty() ? def.id() : t);
    }

    /** Everything the journal and the tracker show, in the player's language (docs/VILLAGE.md, village_view). */
    static JsonObject view(ServerPlayer p) {
        PlayerState s = States.of(p);
        Village.Data data = Village.data();
        Facts f = facts(p);
        String lang = Unlocks.lang(p);
        var registries = p.registryAccess();
        JsonObject o = new JsonObject();
        JsonArray villagers = new JsonArray();
        for (String kind : s.known) {
            List<QuestDef> defs = data.byKind().getOrDefault(kind, List.of());
            if (!data.talks().containsKey(kind) && defs.isEmpty()) continue;         // a villager the data no longer has
            JsonObject v = new JsonObject();
            v.addProperty("kind", kind);
            v.addProperty("name", data.name(kind, lang));
            boolean offer = false;
            JsonArray quests = new JsonArray();
            // in the order the data gives them, as the journal lists them: what is done stays where it was in the story
            for (QuestDef def : defs) {
                PlayerState.Quest q = s.quests.get(def.id());
                // a finished quest that repeats is on offer again once its time has come
                if ((q == null || PlayerState.DONE.equals(q.state)) && f.available(def.id())) offer = true;
                if (q == null) continue;
                boolean done = PlayerState.DONE.equals(q.state);
                JsonObject qo = new JsonObject();
                qo.addProperty("id", def.id());
                qo.addProperty("title", Texts.pick(def.title(), lang));
                qo.addProperty("text", Texts.pick(def.text(), lang));
                qo.addProperty("state", q.state);
                qo.addProperty("ready", !done && def.ready(q, f));
                qo.addProperty("auto", def.auto());
                // a quest that repeats: how often it was done, and from when it can be taken again (seconds since 1970; 0: now or never)
                if (def.repeats()) {
                    qo.addProperty("runs", q.runs);
                    qo.addProperty("again", done && !def.open(q, now(), data.clock()) ? def.again(q, data.clock()) : 0);
                }
                JsonArray tasks = new JsonArray();
                for (QuestDef.Task t : def.tasks()) {
                    JsonObject to = new JsonObject();
                    to.addProperty("label", Component.Serializer.toJson(taskLabel(t, lang), registries));
                    long have = done ? t.count() : QuestDef.progress(t, q, f);
                    to.addProperty("have", have);
                    to.addProperty("need", t.count());
                    // what the journal draws beside it: the item it wants, or a sign for what it is
                    to.addProperty("type", t.type());
                    to.addProperty("icon", t.def().has("item") ? t.str("item") : "");
                    tasks.add(to);
                }
                qo.add("tasks", tasks);
                JsonArray rewards = new JsonArray();
                for (JsonObject r : def.rewards()) {
                    Component label = rewardLabel(r, lang);
                    if (label == null) continue;
                    JsonObject ro = new JsonObject();
                    ro.addProperty("label", Component.Serializer.toJson(label, registries));
                    ro.addProperty("icon", r.has("item") ? r.get("item").getAsString() : "");
                    ro.addProperty("kind", r.has("item") ? "item" : r.has("unlock") ? "unlock" : r.has("points") ? "points" : "buff");
                    rewards.add(ro);
                }
                qo.add("rewards", rewards);
                quests.add(qo);
            }
            v.add("quests", quests);
            v.addProperty("offer", offer);
            // what this villager can open for the player (the locks that name it), and whether it has
            JsonArray opens = new JsonArray();
            Set<String> seen = new HashSet<>();
            for (LockRule r : data.locks()) {
                if (!r.from().equals(kind) || !seen.add(r.unlock())) continue;
                JsonObject lo = new JsonObject();
                String name = Texts.pick(r.name(), lang);
                lo.addProperty("name", name.isEmpty() ? r.unlock() : name);
                lo.addProperty("text", Texts.pick(r.text(), lang));
                lo.addProperty("open", s.unlocks.contains(r.unlock()));
                opens.add(lo);
            }
            v.add("opens", opens);
            villagers.add(v);
        }
        o.add("villagers", villagers);
        JsonArray points = new JsonArray();
        for (Map.Entry<String, Long> e : s.points.entrySet()) {
            JsonObject po = new JsonObject();
            po.addProperty("name", data.pointName(e.getKey(), lang));
            po.addProperty("value", e.getValue());
            points.add(po);
        }
        o.add("points", points);
        JsonArray unlocks = new JsonArray();
        for (String name : s.unlocks) {
            LockRule r = data.lockOf(name);
            String label = r == null ? "" : Texts.pick(r.name(), lang);
            unlocks.add(label.isEmpty() ? name : label);
        }
        o.add("unlocks", unlocks);
        JsonArray buffs = new JsonArray();
        for (Map.Entry<String, Integer> e : s.effects.entrySet()) {
            JsonObject r = new JsonObject();
            r.addProperty("effect", e.getKey());
            r.addProperty("level", e.getValue());
            buffs.add(Component.Serializer.toJson(buffLabel(r), registries));
        }
        for (Map.Entry<String, Double> e : s.attributes.entrySet()) {
            JsonObject r = new JsonObject();
            r.addProperty("attribute", e.getKey());
            r.addProperty("amount", e.getValue());
            buffs.add(Component.Serializer.toJson(buffLabel(r), registries));
        }
        o.add("buffs", buffs);
        o.addProperty("followed", s.active(s.followed) && data.quests().containsKey(s.followed) ? s.followed : "");
        // the empty journal's title page names the season
        o.addProperty("season", de.kronwerke.core.config.KronwerkeConfig.SEASON_NAME.get());
        return o;
    }

    private static MutableComponent plain(MutableComponent c) {
        return c.setStyle(Style.EMPTY);
    }

    private static Component entityName(String spec) {
        if (spec.startsWith("#")) return Component.literal(spec.substring(spec.indexOf(':') + 1));
        ResourceLocation id = ResourceLocation.tryParse(spec);
        return id == null ? Component.literal(spec) : BuiltInRegistries.ENTITY_TYPE.getOptional(id).map(EntityType::getDescription).orElse(Component.literal(spec));
    }

    /** A task's line in the journal: the data's own text, or one put together from what the task wants. */
    static Component taskLabel(QuestDef.Task t, String lang) {
        if (t.def().has("text")) return Component.literal(Texts.pick(t.def().get("text"), lang));
        return switch (t.type()) {
            case "give" -> Text.t("village.task.give", "Abgeben: %s", plain(itemName(t.str("item"))));
            case "have" -> Text.t("village.task.have", "Dabei haben: %s", plain(itemName(t.str("item"))));
            case "craft" -> Text.t("village.task.craft", "Herstellen: %s", plain(itemName(t.str("item"))));
            case "kill" -> Text.t("village.task.kill", "Besiegen: %s", entityName(t.str("entity")));
            case "catch" -> Text.t("village.task.catch", "Fangen: %s", entityName(t.str("entity")));
            case "explore" -> Text.t("village.task.explore", "Erkunden: %s (Chunks)", de.kronwerke.core.lock.LockedDimensions.name(t.str("dimension")));
            case "talk" -> Text.t("village.task.talk", "Sprich mit: %s", Village.data().name(t.str("npc"), lang));
            case "visit" -> {
                JsonObject d = t.def();
                MutableComponent where = Component.empty();
                String sep = "";
                if (d.has("structure")) {
                    String st = d.get("structure").getAsString();
                    where.append(Component.literal(st.substring(st.indexOf(':') + 1).replace('_', ' ')));
                    sep = ", ";
                }
                if (d.has("biome") && !d.get("biome").getAsString().startsWith("#")) {
                    ResourceLocation b = ResourceLocation.tryParse(d.get("biome").getAsString());
                    if (b != null) where.append(sep).append(Component.translatableWithFallback("biome." + b.getNamespace() + "." + b.getPath(), b.getPath()));
                    sep = ", ";
                }
                if (d.has("pos")) {
                    JsonArray pos = d.getAsJsonArray("pos");
                    where.append(sep).append(Component.literal(pos.get(0).getAsInt() + ", " + pos.get(pos.size() - 1).getAsInt()));
                    sep = ", ";
                }
                if (d.has("dimension")) where.append(sep).append(de.kronwerke.core.lock.LockedDimensions.name(d.get("dimension").getAsString()));
                yield Text.t("village.task.visit", "Besuchen: %s", where);
            }
            default -> Component.literal(t.str("name"));
        };
    }

    private static MutableComponent buffLabel(JsonObject r) {
        if (r.has("effect")) {
            Holder<MobEffect> effect = effect(r.get("effect").getAsString());
            MutableComponent name = effect == null ? Component.literal(r.get("effect").getAsString()) : Component.translatable(effect.value().getDescriptionId());
            int level = r.has("level") ? r.get("level").getAsInt() : 1;
            if (level > 1) name.append(" ").append(Component.translatable("enchantment.level." + level));
            return name;
        }
        ResourceLocation id = ResourceLocation.tryParse(r.get("attribute").getAsString());
        Holder<Attribute> a = id == null ? null : BuiltInRegistries.ATTRIBUTE.getHolder(id).orElse(null);
        double amount = r.has("amount") ? r.get("amount").getAsDouble() : 1;
        String n = amount == Math.rint(amount) ? Long.toString((long) amount) : Double.toString(amount);
        return Component.literal((amount >= 0 ? "+" : "") + n + " ").append(a == null ? Component.literal(r.get("attribute").getAsString()) : Component.translatable(a.value().getDescriptionId()));
    }

    /** A reward's line in the journal, or null for one that shows nothing (a command without a text). */
    static Component rewardLabel(JsonObject r, String lang) {
        if (r.has("text")) return Component.literal(Texts.pick(r.get("text"), lang));
        int count = r.has("count") ? r.get("count").getAsInt() : 1;
        if (r.has("item") && r.has("name")) return Component.literal(count + "x " + Texts.pick(r.get("name"), lang).replace("%player%", "").replace("%date%", "").trim());
        if (r.has("item")) return Component.literal(count + "x ").append(plain(Text.item(r.get("item").getAsString())));
        if (r.has("unlock")) {
            LockRule lock = Village.data().lockOf(r.get("unlock").getAsString());
            String name = lock == null ? "" : Texts.pick(lock.name(), lang);
            return Text.t("village.reward.unlock", "Freischaltung: %s", name.isEmpty() ? r.get("unlock").getAsString() : name);
        }
        if (r.has("points")) return Component.literal(count + " " + Village.data().pointName(r.get("points").getAsString(), lang));
        if (r.has("effect") || r.has("attribute")) return Text.t("village.reward.lasting", "Dauerhaft: %s", buffLabel(r));
        return null;
    }

    static JsonElement json(Component c, ServerPlayer p) {
        return com.google.gson.JsonParser.parseString(Component.Serializer.toJson(c, p.registryAccess()));
    }
}
