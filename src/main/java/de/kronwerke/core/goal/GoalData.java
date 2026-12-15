package de.kronwerke.core.goal;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Persistent state of the community goals: per item progress and target, which goals are
 * activated, held, released or completed, who contributed how much, who already got a starter kit.
 */
public class GoalData extends SavedData {
    public static final String NAME = "kronwerke_goals";
    public static final Factory<GoalData> FACTORY = new Factory<>(GoalData::new, GoalData::load, null);

    /** "goal/item" -> deposited */
    private final Map<String, Long> progress = new HashMap<>();
    /** "goal/item" -> target after scaling */
    private final Map<String, Long> targets = new HashMap<>();
    /** goal -> scale factor used at activation */
    private final Map<String, Double> factors = new HashMap<>();
    private final Set<String> activated = new HashSet<>();
    private final Set<String> released = new HashSet<>();
    private final Set<String> completed = new HashSet<>();
    /** Completed goals whose stages, kits and commands went out (at the rite's reveal). */
    private final Set<String> revealed = new HashSet<>();
    /** Goals scaled before anyone played (a season start): scaled again after the first day. */
    private final Set<String> provisional = new HashSet<>();
    /** When the event that opens a held goal is planned (epoch ms), if the team set it. */
    private final Map<String, Long> eventAt = new HashMap<>();

    public long eventAt(String goal) {
        return eventAt.getOrDefault(goal, 0L);
    }

    public void setEventAt(String goal, long at) {
        if (at <= 0) eventAt.remove(goal);
        else eventAt.put(goal, at);
        setDirty();
    }
    /** goal -> (player -> contributed) */
    private final Map<String, Map<UUID, Long>> contributions = new HashMap<>();
    /** "goal/item" -> (player -> contributed), for the ledger and the pillar rankings */
    private final Map<String, Map<UUID, Long>> itemContributions = new HashMap<>();
    /** goal -> players who received the starter kit */
    private final Map<String, Set<UUID>> kits = new HashMap<>();
    /** goal -> players who received the goal's stages */
    private final Map<String, Set<UUID>> staged = new HashMap<>();
    /** players who have every stage for testing, see BypassCommand */
    private final Set<UUID> bypass = new HashSet<>();
    /** players whose bypass was turned off while they were not on main: their extra stages close at their next join */
    private final Set<UUID> closing = new HashSet<>();

    private static String key(String goal, String item) {
        return goal + "/" + item;
    }

    public long progress(String goal, String item) {
        return progress.getOrDefault(key(goal, item), 0L);
    }

    public long target(String goal, String item) {
        return targets.getOrDefault(key(goal, item), 0L);
    }

    public double factor(String goal) {
        return factors.getOrDefault(goal, 1.0);
    }

    public boolean isActivated(String goal) {
        return activated.contains(goal);
    }

    public boolean isReleased(String goal) {
        return released.contains(goal);
    }

    public boolean isCompleted(String goal) {
        return completed.contains(goal);
    }

    public Map<UUID, Long> contributions(String goal) {
        return contributions.computeIfAbsent(goal, k -> new HashMap<>());
    }

    /** Who gave how much of one item of a goal. */
    public Map<UUID, Long> itemContributions(String goal, String item) {
        return itemContributions.computeIfAbsent(key(goal, item), k -> new HashMap<>());
    }

    /** What one player gave of one item of a goal. */
    public long contributed(String goal, String item, UUID player) {
        Map<UUID, Long> m = itemContributions.get(key(goal, item));
        return m == null ? 0 : m.getOrDefault(player, 0L);
    }

    public boolean hasKit(String goal, UUID player) {
        return kits.getOrDefault(goal, Set.of()).contains(player);
    }

    public void markKit(String goal, UUID player) {
        kits.computeIfAbsent(goal, k -> new HashSet<>()).add(player);
        setDirty();
    }

    public boolean hasStages(String goal, UUID player) {
        return staged.getOrDefault(goal, Set.of()).contains(player);
    }

    public void markStages(String goal, UUID player) {
        staged.computeIfAbsent(goal, k -> new HashSet<>()).add(player);
        setDirty();
    }

    public boolean hasBypass(UUID player) {
        return bypass.contains(player);
    }

    public Set<UUID> bypassing() {
        return Set.copyOf(bypass);
    }

    public void setBypass(UUID player, boolean on) {
        if (on ? bypass.add(player) : bypass.remove(player)) setDirty();
        if (on && closing.remove(player)) setDirty();
    }

    /** The bypass of somebody who is not on main now: off, and what it gave is taken back when they join. */
    public void closeBypass(UUID player) {
        setBypass(player, false);
        if (closing.add(player)) setDirty();
    }

    /** Whether the stages a bypass gave this player are to be taken back now; asked once. */
    public boolean takeClosing(UUID player) {
        if (!closing.remove(player)) return false;
        setDirty();
        return true;
    }

    public void activate(String goal, double factor, Map<String, Long> itemTargets) {
        activated.add(goal);
        factors.put(goal, factor);
        itemTargets.forEach((item, t) -> targets.put(key(goal, item), t));
        setDirty();
    }

    public long add(String goal, String item, UUID player, long amount) {
        long now = progress(goal, item) + amount;
        progress.put(key(goal, item), now);
        contributions(goal).merge(player, amount, Long::sum);
        itemContributions(goal, item).merge(player, amount, Long::sum);
        setDirty();
        return now;
    }

    /** Takes back a deposit (an undo within seconds): progress and the giver's counts. */
    public void subtract(String goal, String item, UUID player, long amount) {
        progress.put(key(goal, item), Math.max(0, progress(goal, item) - amount));
        contributions(goal).computeIfPresent(player, (u, v) -> v - amount <= 0 ? null : v - amount);
        itemContributions(goal, item).computeIfPresent(player, (u, v) -> v - amount <= 0 ? null : v - amount);
        setDirty();
    }

    public void setProgress(String goal, String item, long amount) {
        progress.put(key(goal, item), amount);
        setDirty();
    }

    public void setTarget(String goal, String item, long amount) {
        targets.put(key(goal, item), amount);
        setDirty();
    }

    public boolean isRevealed(String goal) {
        return revealed.contains(goal);
    }

    public void markRevealed(String goal) {
        revealed.add(goal);
        setDirty();
    }

    public boolean isProvisional(String goal) {
        return provisional.contains(goal);
    }

    public void setProvisional(String goal, boolean on) {
        if (on ? provisional.add(goal) : provisional.remove(goal)) setDirty();
    }

    /** A target for an item that has none yet (added to the goal file after activation). */
    public boolean ensureTarget(String goal, String item, long amount) {
        if (targets.containsKey(key(goal, item))) return false;
        targets.put(key(goal, item), amount);
        setDirty();
        return true;
    }

    public void release(String goal) {
        released.add(goal);
        setDirty();
    }

    public void markCompleted(String goal) {
        completed.add(goal);
        setDirty();
    }

    public void reset(String goal) {
        progress.keySet().removeIf(k -> k.startsWith(goal + "/"));
        targets.keySet().removeIf(k -> k.startsWith(goal + "/"));
        factors.remove(goal);
        activated.remove(goal);
        released.remove(goal);
        completed.remove(goal);
        revealed.remove(goal);
        provisional.remove(goal);
        contributions.remove(goal);
        itemContributions.keySet().removeIf(k -> k.startsWith(goal + "/"));
        kits.remove(goal);
        staged.remove(goal);
        setDirty();
    }

    /** Everything but the bypass list: a new season. */
    public void resetAll() {
        progress.clear();
        targets.clear();
        factors.clear();
        activated.clear();
        released.clear();
        completed.clear();
        revealed.clear();
        provisional.clear();
        contributions.clear();
        itemContributions.clear();
        kits.clear();
        staged.clear();
        setDirty();
    }

    // ---- nbt ----

    private static void putLongMap(CompoundTag tag, String name, Map<String, Long> m) {
        CompoundTag t = new CompoundTag();
        m.forEach(t::putLong);
        tag.put(name, t);
    }

    private static void getLongMap(CompoundTag tag, String name, Map<String, Long> m) {
        CompoundTag t = tag.getCompound(name);
        for (String k : t.getAllKeys()) m.put(k, t.getLong(k));
    }

    private static void putSet(CompoundTag tag, String name, Set<String> s) {
        CompoundTag t = new CompoundTag();
        s.forEach(k -> t.putBoolean(k, true));
        tag.put(name, t);
    }

    private static void getSet(CompoundTag tag, String name, Set<String> s) {
        s.addAll(tag.getCompound(name).getAllKeys());
    }

    public static GoalData load(CompoundTag tag, HolderLookup.Provider provider) {
        GoalData d = new GoalData();
        getLongMap(tag, "progress", d.progress);
        getLongMap(tag, "targets", d.targets);
        CompoundTag f = tag.getCompound("factors");
        for (String k : f.getAllKeys()) d.factors.put(k, f.getDouble(k));
        getSet(tag, "activated", d.activated);
        getSet(tag, "released", d.released);
        getSet(tag, "completed", d.completed);
        if (tag.contains("revealed")) getSet(tag, "revealed", d.revealed);
        else d.revealed.addAll(d.completed); // before 0.27: everything completed went out at once
        getSet(tag, "provisional", d.provisional);
        getLongMap(tag, "eventAt", d.eventAt);
        CompoundTag contrib = tag.getCompound("contributions");
        for (String goal : contrib.getAllKeys()) {
            CompoundTag per = contrib.getCompound(goal);
            Map<UUID, Long> m = d.contributions(goal);
            for (String u : per.getAllKeys()) m.put(UUID.fromString(u), per.getLong(u));
        }
        CompoundTag itemContrib = tag.getCompound("itemContributions");
        for (String k : itemContrib.getAllKeys()) {
            CompoundTag per = itemContrib.getCompound(k);
            Map<UUID, Long> m = d.itemContributions.computeIfAbsent(k, x -> new HashMap<>());
            for (String u : per.getAllKeys()) m.put(UUID.fromString(u), per.getLong(u));
        }
        CompoundTag kits = tag.getCompound("kits");
        for (String goal : kits.getAllKeys()) {
            Set<UUID> s = d.kits.computeIfAbsent(goal, k -> new HashSet<>());
            for (String u : kits.getCompound(goal).getAllKeys()) s.add(UUID.fromString(u));
        }
        CompoundTag staged = tag.getCompound("staged");
        for (String goal : staged.getAllKeys()) {
            Set<UUID> s = d.staged.computeIfAbsent(goal, k -> new HashSet<>());
            for (String u : staged.getCompound(goal).getAllKeys()) s.add(UUID.fromString(u));
        }
        for (String u : tag.getCompound("bypass").getAllKeys()) d.bypass.add(UUID.fromString(u));
        for (String u : tag.getCompound("bypass_closing").getAllKeys()) d.closing.add(UUID.fromString(u));
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        putLongMap(tag, "progress", progress);
        putLongMap(tag, "targets", targets);
        CompoundTag f = new CompoundTag();
        factors.forEach(f::putDouble);
        tag.put("factors", f);
        putSet(tag, "activated", activated);
        putSet(tag, "released", released);
        putSet(tag, "completed", completed);
        putSet(tag, "revealed", revealed);
        putSet(tag, "provisional", provisional);
        putLongMap(tag, "eventAt", eventAt);
        CompoundTag contrib = new CompoundTag();
        contributions.forEach((goal, per) -> {
            CompoundTag t = new CompoundTag();
            per.forEach((u, a) -> t.putLong(u.toString(), a));
            contrib.put(goal, t);
        });
        tag.put("contributions", contrib);
        CompoundTag itemContrib = new CompoundTag();
        itemContributions.forEach((k, per) -> {
            CompoundTag t = new CompoundTag();
            per.forEach((u, a) -> t.putLong(u.toString(), a));
            itemContrib.put(k, t);
        });
        tag.put("itemContributions", itemContrib);
        CompoundTag kitsTag = new CompoundTag();
        kits.forEach((goal, s) -> {
            CompoundTag t = new CompoundTag();
            s.forEach(u -> t.putBoolean(u.toString(), true));
            kitsTag.put(goal, t);
        });
        tag.put("kits", kitsTag);
        CompoundTag stagedTag = new CompoundTag();
        staged.forEach((goal, s) -> {
            CompoundTag t = new CompoundTag();
            s.forEach(u -> t.putBoolean(u.toString(), true));
            stagedTag.put(goal, t);
        });
        tag.put("staged", stagedTag);
        CompoundTag bypassTag = new CompoundTag();
        bypass.forEach(u -> bypassTag.putBoolean(u.toString(), true));
        tag.put("bypass", bypassTag);
        CompoundTag closingTag = new CompoundTag();
        closing.forEach(u -> closingTag.putBoolean(u.toString(), true));
        tag.put("bypass_closing", closingTag);
        return tag;
    }
}
