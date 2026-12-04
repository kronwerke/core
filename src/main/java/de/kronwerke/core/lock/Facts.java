package de.kronwerke.core.lock;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonWriter;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.config.KronwerkeConfig;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;

/**
 * Writes out what this server knows about how things are made, after every mod, script and
 * lock has had its say: every recipe (the ones held back for a later stage too), every tag,
 * every item, block, fluid and entity type, the stage of everything, the loot tables, where
 * the world generation puts which block and which mob, what the villagers trade and what the
 * quest book asks for and gives. The files are what {@code tools/trees} in this repository
 * works with; nothing here judges anything. (What stands in the structures the tool reads
 * from the mods' files itself: a server with the whole pack has no memory to spare for it.)
 * <p>
 * {@code /kw admin dumpfacts} writes to {@code kronwerke-dump/facts} in the server's folder.
 * A server started with {@code -Dkronwerke.dumpfacts=<folder>} writes there as soon as it is
 * up and then stops. The work is cut into slices between ticks, so a server with players on
 * it keeps running while it writes.
 */
public final class Facts {
    private static final String ASKED = System.getProperty("kronwerke.dumpfacts", "");
    /** Parts to leave out, should one of them stand in the way: trades, quests. */
    private static final Set<String> SKIP = new java.util.HashSet<>(List.of(System.getProperty("kronwerke.dumpfacts.skip", "").split(",")));
    private static final Gson GSON = new Gson();

    private interface Step {
        /** One slice of work; true when the step is finished. */
        boolean run() throws IOException;
    }

    private static Deque<Step> steps;
    private static Consumer<String> report;
    private static long startedAt;

    private Facts() {
    }

    /** Whether this server was started to write the facts and stop. */
    public static boolean atStart() {
        return !ASKED.isBlank();
    }

    public static boolean running() {
        return steps != null;
    }

    public static Path defaultFolder() {
        return FMLPaths.GAMEDIR.get().resolve("kronwerke-dump").resolve("facts");
    }

    public static void onServerStarted(MinecraftServer server) {
        if (!atStart()) return;
        Path folder = Path.of(ASKED);
        start(server, folder.isAbsolute() ? folder : FMLPaths.GAMEDIR.get().resolve(folder), line -> {
            KronwerkeCore.LOGGER.info("Facts: {}; stopping the server, as asked with -Dkronwerke.dumpfacts", line);
            server.halt(false);
        });
    }

    /** Starts writing; the answer goes to {@code done} when everything is written or something failed. */
    public static boolean start(MinecraftServer server, Path folder, Consumer<String> done) {
        if (steps != null) return false;
        try {
            Files.createDirectories(folder);
        } catch (IOException e) {
            done.accept("could not create " + folder + ": " + e);
            return true;
        }
        Run run = new Run(server, folder);
        steps = run.steps();
        report = done;
        startedAt = System.nanoTime();
        KronwerkeCore.LOGGER.info("Facts: writing to {}", folder);
        return true;
    }

    /** Once a tick: the next slices, for 40 ms with players on and for most of a second without. */
    public static void tick(MinecraftServer server) {
        Deque<Step> todo = steps;
        if (todo == null) return;
        long until = System.nanoTime() + (server.getPlayerCount() > 0 ? 40_000_000L : 800_000_000L);
        try {
            while (!todo.isEmpty() && System.nanoTime() < until) {
                if (todo.peek().run()) todo.poll();
            }
            if (!todo.isEmpty()) return;
            finish("written in " + (System.nanoTime() - startedAt) / 1_000_000_000L + " s");
        } catch (IOException | RuntimeException | LinkageError e) {
            KronwerkeCore.LOGGER.error("Facts: the dump failed", e);
            finish("failed: " + e);
        }
    }

    private static void finish(String line) {
        Consumer<String> tell = report;
        steps = null;
        report = null;
        if (tell != null) tell.accept(line);
    }

    /** One dump: the server it reads, the folder it writes and what it counted on the way. */
    private static final class Run {
        private final MinecraftServer server;
        private final Path folder;
        private final RegistryAccess registries;
        private final DynamicOps<JsonElement> ops;
        private final FactsScan scan;
        private final JsonObject counts = new JsonObject();
        private final JsonObject seconds = new JsonObject();

        Run(MinecraftServer server, Path folder) {
            this.server = server;
            this.folder = folder;
            this.registries = server.registryAccess();
            this.ops = registries.createSerializationContext(JsonOps.INSTANCE);
            this.scan = new FactsScan(ops);
        }

        Deque<Step> steps() {
            Deque<Step> list = new ArrayDeque<>();
            list.add(timed("registries", this::registries));
            list.add(timed("things", this::things));
            list.add(timed("stages", this::stages));
            list.add(new Recipes());
            list.add(timed("loot", this::loot));
            list.add(timed("data", this::data));
            list.add(timed("worldgen", this::worldgen));
            if (!SKIP.contains("trades")) list.add(timed("trades", this::trades));
            if (ModList.get().isLoaded("ftbquests") && !SKIP.contains("quests")) list.add(timed("quests", this::quests));
            list.add(this::meta);
            return list;
        }

        private interface Part {
            void write() throws IOException;
        }

        private Step timed(String name, Part part) {
            return () -> {
                long t0 = System.nanoTime();
                part.write();
                done(name, System.nanoTime() - t0);
                return true;
            };
        }

        private void done(String name, long nanos) {
            seconds.addProperty(name, Math.round(nanos / 1e7) / 100.0);
            Runtime rt = Runtime.getRuntime();
            KronwerkeCore.LOGGER.info("Facts: {} in {} s ({} of {} MB heap in use)", name, Math.round(nanos / 1e8) / 10.0,
                    (rt.totalMemory() - rt.freeMemory()) >> 20, rt.maxMemory() >> 20);
        }

        private JsonWriter json(String file) throws IOException {
            return new JsonWriter(Files.newBufferedWriter(folder.resolve(file), StandardCharsets.UTF_8));
        }

        private <T> JsonElement encode(Codec<T> codec, T value) {
            try {
                DataResult<JsonElement> r = codec.encodeStart(ops, value);
                if (r.result().isPresent()) return r.result().get();
                JsonObject o = new JsonObject();
                o.addProperty("error", r.error().map(DataResult.Error::message).orElse("?"));
                return o;
            } catch (RuntimeException | LinkageError e) {
                JsonObject o = new JsonObject();
                o.addProperty("error", e.toString());
                return o;
            }
        }

        // ---- every registry's ids and tags ----

        private void registries() throws IOException {
            int tags = 0;
            try (JsonWriter ids = json("ids.json"); JsonWriter tagsOut = json("tags.json")) {
                ids.beginObject();
                tagsOut.beginObject();
                List<RegistryAccess.RegistryEntry<?>> all = registries.registries().toList();
                for (RegistryAccess.RegistryEntry<?> e : all) {
                    Registry<?> reg = e.value();
                    String name = e.key().location().toString();
                    ids.name(name).beginArray();
                    for (ResourceLocation id : new TreeSet<>(reg.keySet())) ids.value(id.toString());
                    ids.endArray();
                    tags += tags(tagsOut, name, reg);
                }
                ids.endObject();
                tagsOut.endObject();
                counts.addProperty("registries", all.size());
                counts.addProperty("tags", tags);
            }
        }

        private <T> int tags(JsonWriter w, String name, Registry<T> reg) throws IOException {
            Map<String, List<String>> out = new TreeMap<>();
            reg.getTags().forEach(pair -> {
                List<String> members = new ArrayList<>();
                for (Holder<T> h : pair.getSecond()) h.unwrapKey().ifPresent(k -> members.add(k.location().toString()));
                out.put(pair.getFirst().location().toString(), members);
            });
            if (out.isEmpty()) return 0;
            w.name(name).beginObject();
            for (Map.Entry<String, List<String>> t : out.entrySet()) {
                w.name(t.getKey()).beginArray();
                for (String m : t.getValue()) w.value(m);
                w.endArray();
            }
            w.endObject();
            return out.size();
        }

        // ---- items, blocks, fluids, entity types: what belongs to what ----

        private void things() throws IOException {
            try (JsonWriter w = json("things.json")) {
                w.beginObject();
                w.name("items").beginObject();
                for (Map.Entry<ResourceKey<Item>, Item> e : BuiltInRegistries.ITEM.entrySet()) {
                    Item item = e.getValue();
                    w.name(e.getKey().location().toString()).beginObject();
                    try {
                        w.name("name").value(item.getDescription().getString());
                    } catch (RuntimeException ex) {
                        // an item without a name
                    }
                    if (item instanceof BlockItem bi) w.name("block").value(BuiltInRegistries.BLOCK.getKey(bi.getBlock()).toString());
                    if (item instanceof BucketItem bucket && bucket.content != net.minecraft.world.level.material.Fluids.EMPTY) {
                        w.name("holds").value(BuiltInRegistries.FLUID.getKey(bucket.content).toString());
                    }
                    if (item instanceof SpawnEggItem egg) {
                        try {
                            w.name("egg").value(BuiltInRegistries.ENTITY_TYPE.getKey(egg.getType(new ItemStack(item))).toString());
                        } catch (RuntimeException ex) {
                            // an egg that only knows its mob with data on it
                        }
                    }
                    Item rest = item.getCraftingRemainingItem();
                    if (rest != null) w.name("remains").value(BuiltInRegistries.ITEM.getKey(rest).toString());
                    ItemStack one = new ItemStack(item);
                    if (one.getMaxStackSize() != 64) w.name("stack").value(one.getMaxStackSize());
                    if (one.isDamageableItem()) w.name("durability").value(one.getMaxDamage());
                    String target = unifiedTarget(item);
                    if (target != null) w.name("unified_to").value(target);
                    w.endObject();
                }
                w.endObject();
                w.name("blocks").beginObject();
                for (Map.Entry<ResourceKey<Block>, Block> e : BuiltInRegistries.BLOCK.entrySet()) {
                    Block block = e.getValue();
                    w.name(e.getKey().location().toString()).beginObject();
                    Item item = block.asItem();
                    if (item != net.minecraft.world.item.Items.AIR) w.name("item").value(BuiltInRegistries.ITEM.getKey(item).toString());
                    ResourceKey<LootTable> loot = block.getLootTable();
                    if (loot != null && !loot.equals(net.minecraft.world.level.storage.loot.BuiltInLootTables.EMPTY)) w.name("loot").value(loot.location().toString());
                    if (block instanceof LiquidBlock liquid) w.name("fluid").value(BuiltInRegistries.FLUID.getKey(liquid.fluid).toString());
                    Set<String> grows = grows(block);
                    if (!grows.isEmpty()) {
                        w.name("grows").beginArray();
                        for (String f : grows) w.value(f);
                        w.endArray();
                    }
                    w.endObject();
                }
                w.endObject();
                w.name("fluids").beginObject();
                for (Map.Entry<ResourceKey<Fluid>, Fluid> e : BuiltInRegistries.FLUID.entrySet()) {
                    Fluid fluid = e.getValue();
                    w.name(e.getKey().location().toString()).beginObject();
                    Item bucket = fluid.getBucket();
                    if (bucket != null && bucket != net.minecraft.world.item.Items.AIR) w.name("bucket").value(BuiltInRegistries.ITEM.getKey(bucket).toString());
                    if (fluid instanceof FlowingFluid flowing) {
                        try {
                            Fluid source = flowing.getSource();
                            if (source != fluid) w.name("source").value(BuiltInRegistries.FLUID.getKey(source).toString());
                        } catch (RuntimeException ex) {
                            // a fluid that is registered without its other half
                        }
                    }
                    w.endObject();
                }
                w.endObject();
                w.name("entities").beginObject();
                for (Map.Entry<ResourceKey<EntityType<?>>, EntityType<?>> e : BuiltInRegistries.ENTITY_TYPE.entrySet()) {
                    EntityType<?> type = e.getValue();
                    w.name(e.getKey().location().toString()).beginObject();
                    w.name("category").value(type.getCategory().getName());
                    ResourceKey<LootTable> loot = type.getDefaultLootTable();
                    if (loot != null && !loot.equals(net.minecraft.world.level.storage.loot.BuiltInLootTables.EMPTY)) w.name("loot").value(loot.location().toString());
                    w.endObject();
                }
                w.endObject();
                w.endObject();
            }
            counts.addProperty("items", BuiltInRegistries.ITEM.size());
            counts.addProperty("blocks", BuiltInRegistries.BLOCK.size());
            counts.addProperty("fluids", BuiltInRegistries.FLUID.size());
            counts.addProperty("entities", BuiltInRegistries.ENTITY_TYPE.size());
        }

        /**
         * The configured features a block grows into: a sapling's trees, a fungus, a mushroom.
         * The game keeps them in code (a {@link TreeGrower}, a key in a field), so they are read
         * from the block's fields; a block that picks its feature in a method is not seen.
         */
        private Set<String> grows(Block block) {
            Set<String> out = new TreeSet<>();
            for (Object v : fieldValues(block)) {
                if (v instanceof TreeGrower) {
                    for (Object g : fieldValues(v)) featureKeys(g, out);
                } else {
                    featureKeys(v, out);
                }
            }
            return out;
        }

        private static void featureKeys(Object v, Set<String> out) {
            if (v instanceof java.util.Optional<?> o) v = o.orElse(null);
            if (v instanceof Holder<?> h) v = h.unwrapKey().orElse(null);
            if (v instanceof ResourceKey<?> k && k.isFor(Registries.CONFIGURED_FEATURE)) out.add(k.location().toString());
        }

        private static List<Object> fieldValues(Object o) {
            List<Object> out = new ArrayList<>();
            for (Class<?> c = o.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                java.lang.reflect.Field[] fields;
                try {
                    fields = c.getDeclaredFields();
                } catch (LinkageError | RuntimeException e) {
                    continue; // a class that names another one that is not on this side
                }
                for (java.lang.reflect.Field f : fields) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                    try {
                        f.setAccessible(true);
                        Object v = f.get(o);
                        if (v != null) out.add(v);
                    } catch (RuntimeException | IllegalAccessException e) {
                        // a module that does not open its fields
                    }
                }
            }
            return out;
        }

        private Object unified;
        private java.lang.reflect.Method unifiedTarget;

        /** The item Almost Unified turns this one into, or null: it is not unified away, or the mod is not there. */
        private String unifiedTarget(Item item) {
            try {
                if (unifiedTarget == null) {
                    if (!ModList.get().isLoaded("almostunified")) return null;
                    Class<?> api = Class.forName("com.almostreliable.unified.api.AlmostUnified");
                    Object instance = api.getField("INSTANCE").get(null);
                    if (!(Boolean) api.getMethod("isRuntimeLoaded").invoke(instance)) return null;
                    unifiedTarget = api.getMethod("getVariantItemTarget", net.minecraft.world.level.ItemLike.class);
                    unified = instance;
                }
                Object t = unifiedTarget.invoke(unified, item);
                return t instanceof Item target && target != item ? BuiltInRegistries.ITEM.getKey(target).toString() : null;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                return null;
            }
        }

        // ---- the stages, as the locks read them ----

        private void stages() throws IOException {
            ResourceManager rm = server.getResourceManager();
            Map<ResourceLocation, Integer> items = MachineLocks.itemStages(rm);
            Map<ResourceLocation, Integer> fluids = MachineLocks.fluidStages(items);
            try (JsonWriter w = json("stages.json")) {
                w.beginObject();
                w.name("items").beginObject();
                for (Map.Entry<String, Integer> e : sorted(items).entrySet()) w.name(e.getKey()).value(e.getValue());
                w.endObject();
                w.name("fluids").beginObject();
                for (Map.Entry<String, Integer> e : sorted(fluids).entrySet()) w.name(e.getKey()).value(e.getValue());
                w.endObject();
                // the doors Core keeps shut (dimensions.locked), and what the stage files say for the record
                w.name("dimensions").beginObject();
                for (String entry : KronwerkeConfig.LOCKED_DIMENSIONS.get()) {
                    int i = entry.indexOf('=');
                    if (i > 0) w.name(entry.substring(0, i).trim()).value(entry.substring(i + 1).trim());
                }
                w.endObject();
                w.name("dimensions_in_files").beginObject();
                for (Map.Entry<ResourceLocation, Resource> e : new TreeMap<>(rm.listResources("chapters/stages", id -> id.getPath().endsWith(".json"))).entrySet()) {
                    try (Reader r = e.getValue().openAsReader()) {
                        if (JsonParser.parseReader(r) instanceof JsonObject o && o.has("dimensions")) w.name(e.getKey().toString()).jsonValue(o.get("dimensions").toString());
                    } catch (RuntimeException ex) {
                        // the locks said so already
                    }
                }
                w.endObject();
                w.name("fluids_in_config").beginArray();
                for (String entry : KronwerkeConfig.LOCKED_FLUIDS.get()) w.value(entry);
                w.endArray();
                w.name("machine_locks").value(MachineLocks.on());
                w.name("open_stage").value(MachineLocks.appliedStage());
                w.name("held_now").value(MachineLocks.heldCount());
                w.endObject();
            }
            counts.addProperty("items_with_stage", items.size());
        }

        private static Map<String, Integer> sorted(Map<ResourceLocation, Integer> map) {
            Map<String, Integer> out = new TreeMap<>();
            for (Map.Entry<ResourceLocation, Integer> e : map.entrySet()) out.put(e.getKey().toString(), e.getValue());
            return out;
        }

        // ---- the recipes ----

        private final class Recipes implements Step {
            private Iterator<RecipeHolder<?>> it;
            private Map<RecipeHolder<?>, Integer> held;
            private BufferedWriter w;
            private int written, noJson, heldAtOne;
            private long spent, inJson, inInterface, inScan;

            @Override
            public boolean run() throws IOException {
                long t0 = System.nanoTime();
                if (it == null) {
                    it = MachineLocks.everyRecipe(server).iterator();
                    held = MachineLocks.heldStages();
                    w = Files.newBufferedWriter(folder.resolve("recipes.jsonl"), StandardCharsets.UTF_8);
                }
                // a slice is some hundred recipes: tick() looks at the clock between slices
                for (int i = 0; i < 400 && it.hasNext(); i++) one(it.next());
                spent += System.nanoTime() - t0;
                if (it.hasNext()) return false;
                w.close();
                try (JsonWriter sets = json("itemsets.json")) {
                    sets.beginArray();
                    for (List<String> set : scan.sets()) {
                        sets.beginArray();
                        for (String s : set) sets.value(s);
                        sets.endArray();
                    }
                    sets.endArray();
                }
                counts.addProperty("recipes", written);
                counts.addProperty("recipes_without_json", noJson);
                counts.addProperty("recipes_held_at_stage_1", heldAtOne);
                counts.addProperty("itemsets", scan.sets().size());
                done("recipes", spent);
                seconds.addProperty("recipes_json", Math.round(inJson / 1e7) / 100.0);
                seconds.addProperty("recipes_interface", Math.round(inInterface / 1e7) / 100.0);
                seconds.addProperty("recipes_scan", Math.round(inScan / 1e7) / 100.0);
                return true;
            }

            private void one(RecipeHolder<?> holder) throws IOException {
                Recipe<?> recipe = holder.value();
                JsonObject o = new JsonObject();
                o.addProperty("id", holder.id().toString());
                o.addProperty("type", String.valueOf(BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType())));
                o.addProperty("serializer", String.valueOf(BuiltInRegistries.RECIPE_SERIALIZER.getKey(recipe.getSerializer())));
                o.addProperty("class", recipe.getClass().getName());
                // the stage that holds the recipe back, 0 for none; held back while the open stage is lower
                int stage = held.getOrDefault(holder, 0);
                o.addProperty("hold", stage);
                if (stage > 1) heldAtOne++;
                List<String> named = MachineLocks.namedResults(holder.id());
                if (named != null) {
                    JsonArray a = new JsonArray();
                    for (String s : named) a.add(s);
                    o.add("lock_ids", a);
                }
                try {
                    if (recipe.isSpecial()) o.addProperty("special", true);
                } catch (RuntimeException | LinkageError e) {
                    // only a hint
                }
                long t0 = System.nanoTime();
                JsonElement json = encode(Recipe.CODEC, recipe);
                if (json instanceof JsonObject j && j.size() == 1 && j.has("error")) {
                    o.addProperty("json_error", j.get("error").getAsString());
                    noJson++;
                } else {
                    o.add("json", json);
                }
                long t1 = System.nanoTime();
                inJson += t1 - t0;
                // what the vanilla interface answers
                try {
                    JsonArray in = new JsonArray();
                    int slot = 0;
                    for (Ingredient ing : recipe.getIngredients()) {
                        if (ing != Ingredient.EMPTY && (ing.isCustom() || ing.getValues().length > 0)) in.add(scan.ingredient(ing, Integer.toString(slot), 1));
                        slot++;
                    }
                    o.add("v_in", in);
                } catch (RuntimeException | LinkageError e) {
                    o.addProperty("v_in_error", e.toString());
                }
                try {
                    ItemStack result = recipe.getResultItem(registries);
                    if (result != null && !result.isEmpty()) o.add("v_out", scan.stack(result, ""));
                } catch (RuntimeException | LinkageError e) {
                    o.addProperty("v_out_error", e.toString());
                }
                long t2 = System.nanoTime();
                inInterface += t2 - t1;
                // and what the recipe itself holds
                try {
                    o.add("scan", scan.scan(recipe));
                    JsonObject own = scan.primitives(recipe);
                    if (own.size() > 0) o.add("own", own);
                } catch (RuntimeException | LinkageError e) {
                    o.addProperty("scan_error", e.toString());
                }
                inScan += System.nanoTime() - t2;
                w.write(o.toString());
                w.write('\n');
                written++;
            }
        }

        // ---- loot ----

        private void loot() throws IOException {
            Registry<LootTable> tables = server.reloadableRegistries().get().registryOrThrow(Registries.LOOT_TABLE);
            int n = 0;
            try (BufferedWriter w = Files.newBufferedWriter(folder.resolve("loot_tables.jsonl"), StandardCharsets.UTF_8)) {
                for (Map.Entry<ResourceKey<LootTable>, LootTable> e : tables.entrySet()) {
                    JsonObject o = new JsonObject();
                    o.addProperty("id", e.getKey().location().toString());
                    o.add("json", encode(LootTable.DIRECT_CODEC, e.getValue()));
                    w.write(o.toString());
                    w.write('\n');
                    n++;
                }
            }
            counts.addProperty("loot_tables", n);
        }

        // ---- data files the tool reads as they are ----

        /** Loot modifiers, data maps, Occultism's pentacles, Productive Bees' bees, Forbidden Arcanus' forge rituals, Hostile Neural Networks' data models: files of mods with no registry to ask. */
        private void data() throws IOException {
            ResourceManager rm = server.getResourceManager();
            int n = 0;
            try (BufferedWriter w = Files.newBufferedWriter(folder.resolve("data_files.jsonl"), StandardCharsets.UTF_8)) {
                for (String dir : List.of("loot_modifiers", "data_maps", "modonomicon/multiblocks", "productivebees", "forbidden_arcanus/hephaestus_forge", "data_models")) {
                    for (Map.Entry<ResourceLocation, Resource> e : new TreeMap<>(rm.listResources(dir, id -> id.getPath().endsWith(".json"))).entrySet()) {
                        JsonObject o = new JsonObject();
                        o.addProperty("file", e.getKey().toString());
                        try (Reader r = e.getValue().openAsReader()) {
                            o.add("json", JsonParser.parseReader(r));
                        } catch (RuntimeException | IOException ex) {
                            o.addProperty("error", ex.toString());
                        }
                        w.write(o.toString());
                        w.write('\n');
                        n++;
                    }
                }
            }
            counts.addProperty("data_files", n);
        }

        // ---- where the world generation puts what ----

        private void worldgen() throws IOException {
            try (JsonWriter w = json("worldgen.json")) {
                w.beginObject();
                w.name("dimensions").beginObject();
                Registry<LevelStem> stems = registries.registryOrThrow(Registries.LEVEL_STEM);
                for (Map.Entry<ResourceKey<LevelStem>, LevelStem> e : stems.entrySet()) {
                    w.name(e.getKey().location().toString()).beginObject();
                    var generator = e.getValue().generator();
                    w.name("generator").value(generator.getClass().getName());
                    if (generator instanceof NoiseBasedChunkGenerator noise) {
                        noise.generatorSettings().unwrapKey().ifPresent(k -> name(w, "noise_settings", k.location().toString()));
                    }
                    w.name("biomes").beginArray();
                    Set<String> biomes = new TreeSet<>();
                    try {
                        for (Holder<Biome> b : generator.getBiomeSource().possibleBiomes()) b.unwrapKey().ifPresent(k -> biomes.add(k.location().toString()));
                    } catch (RuntimeException ex) {
                        KronwerkeCore.LOGGER.warn("Facts: the biomes of {} could not be read: {}", e.getKey().location(), ex.toString());
                    }
                    for (String b : biomes) w.value(b);
                    w.endArray();
                    w.endObject();
                }
                w.endObject();
                counts.addProperty("dimensions", stems.size());

                // with the biome modifiers of the mods applied: what a biome really gets
                w.name("biomes").beginObject();
                Registry<Biome> biomes = registries.registryOrThrow(Registries.BIOME);
                for (Map.Entry<ResourceKey<Biome>, Biome> e : biomes.entrySet()) {
                    w.name(e.getKey().location().toString()).beginObject();
                    w.name("features").beginArray();
                    for (HolderSet<PlacedFeature> step : e.getValue().getGenerationSettings().features()) {
                        for (Holder<PlacedFeature> f : step) {
                            if (f.unwrapKey().isPresent()) w.value(f.unwrapKey().get().location().toString());
                            else w.jsonValue(encode(PlacedFeature.DIRECT_CODEC, f.value()).toString());
                        }
                    }
                    w.endArray();
                    w.name("spawns").beginArray();
                    Set<String> mobs = new TreeSet<>();
                    MobSpawnSettings spawns = e.getValue().getMobSettings();
                    for (MobCategory c : MobCategory.values()) {
                        for (MobSpawnSettings.SpawnerData d : spawns.getMobs(c).unwrap()) mobs.add(BuiltInRegistries.ENTITY_TYPE.getKey(d.type).toString());
                    }
                    for (String m : mobs) w.value(m);
                    w.endArray();
                    w.endObject();
                }
                w.endObject();
                counts.addProperty("biomes", biomes.size());

                all(w, "placed_features", Registries.PLACED_FEATURE, PlacedFeature.DIRECT_CODEC);
                all(w, "configured_features", Registries.CONFIGURED_FEATURE, ConfiguredFeature.DIRECT_CODEC);
                all(w, "noise_settings", Registries.NOISE_SETTINGS, NoiseGeneratorSettings.DIRECT_CODEC);
                all(w, "structures", Registries.STRUCTURE, Structure.DIRECT_CODEC);
                all(w, "template_pools", Registries.TEMPLATE_POOL, StructureTemplatePool.DIRECT_CODEC);
                w.endObject();
            }
        }

        private static void name(JsonWriter w, String name, String value) {
            try {
                w.name(name).value(value);
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        }

        private <T> void all(JsonWriter w, String name, ResourceKey<Registry<T>> key, Codec<T> codec) throws IOException {
            Registry<T> reg = registries.registryOrThrow(key);
            w.name(name).beginObject();
            for (Map.Entry<ResourceKey<T>, T> e : reg.entrySet()) {
                w.name(e.getKey().location().toString()).jsonValue(encode(codec, e.getValue()).toString());
            }
            w.endObject();
            counts.addProperty(name, reg.size());
        }

        // ---- what the villagers trade ----

        /**
         * A trade is made by code and by chance, so every offer is asked for a few times, as each
         * kind of villager. Offers that look for a place in the world (maps) are left out: the
         * search would load the world.
         */
        private void trades() throws IOException {
            Villager villager = EntityType.VILLAGER.create(server.overworld());
            if (villager == null) return;
            long until = System.nanoTime() + 20_000_000_000L;
            int offers = 0, failed = 0;
            try (JsonWriter w = json("trades.json")) {
                w.beginObject();
                Map<String, it.unimi.dsi.fastutil.ints.Int2ObjectMap<VillagerTrades.ItemListing[]>> all = new LinkedHashMap<>();
                for (Map.Entry<VillagerProfession, it.unimi.dsi.fastutil.ints.Int2ObjectMap<VillagerTrades.ItemListing[]>> e : VillagerTrades.TRADES.entrySet()) {
                    all.put(String.valueOf(BuiltInRegistries.VILLAGER_PROFESSION.getKey(e.getKey())), e.getValue());
                }
                all.put("wandering_trader", VillagerTrades.WANDERING_TRADER_TRADES);
                for (Map.Entry<String, it.unimi.dsi.fastutil.ints.Int2ObjectMap<VillagerTrades.ItemListing[]>> e : all.entrySet()) {
                    Set<String> lines = new LinkedHashSet<>();
                    VillagerProfession profession = BuiltInRegistries.VILLAGER_PROFESSION.getOptional(ResourceLocation.tryParse(e.getKey())).orElse(VillagerProfession.NONE);
                    for (var level : e.getValue().int2ObjectEntrySet()) {
                        for (VillagerTrades.ItemListing listing : level.getValue()) {
                            if (listing == null || listing.getClass().getName().contains("Map")) continue;
                            for (VillagerType type : BuiltInRegistries.VILLAGER_TYPE) {
                                if (System.nanoTime() > until) break;
                                try {
                                    villager.setVillagerData(villager.getVillagerData().setType(type).setProfession(profession).setLevel(Math.max(1, Math.min(5, level.getIntKey()))));
                                    for (int i = 0; i < 2; i++) {
                                        MerchantOffer offer = listing.getOffer(villager, villager.getRandom());
                                        if (offer == null) continue;
                                        JsonObject o = new JsonObject();
                                        o.addProperty("level", level.getIntKey());
                                        o.add("a", scan.stack(offer.getBaseCostA(), ""));
                                        if (!offer.getCostB().isEmpty()) o.add("b", scan.stack(offer.getCostB(), ""));
                                        o.add("out", scan.stack(offer.getResult(), ""));
                                        // the same offer with other enchantments is the same offer here
                                        for (String part : List.of("a", "b", "out")) if (o.has(part)) o.getAsJsonObject(part).remove("c");
                                        lines.add(o.toString());
                                    }
                                } catch (RuntimeException | LinkageError ex) {
                                    failed++;
                                }
                            }
                        }
                    }
                    w.name(e.getKey()).beginArray();
                    for (String line : lines) w.jsonValue(line);
                    w.endArray();
                    offers += lines.size();
                }
                w.endObject();
            } finally {
                villager.discard();
            }
            counts.addProperty("trade_offers", offers);
            counts.addProperty("trade_offers_failed", failed);
            counts.addProperty("trades_cut_short", System.nanoTime() > until);
            // a villager takes a profession only at its job site block
            try (JsonWriter w = json("professions.json")) {
                w.beginObject();
                for (Map.Entry<ResourceKey<VillagerProfession>, VillagerProfession> e : BuiltInRegistries.VILLAGER_PROFESSION.entrySet()) {
                    Set<String> blocks = new TreeSet<>();
                    BuiltInRegistries.POINT_OF_INTEREST_TYPE.holders().forEach(poi -> {
                        if (e.getValue().heldJobSite().test(poi)) {
                            for (var state : poi.value().matchingStates()) blocks.add(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
                        }
                    });
                    w.name(e.getKey().location().toString()).beginArray();
                    for (String b : blocks) w.value(b);
                    w.endArray();
                }
                w.endObject();
            }
        }

        private void quests() throws IOException {
            try {
                counts.addProperty("quests", FactsQuests.write(folder, scan));
            } catch (RuntimeException | LinkageError e) {
                // another version of the quest book than this was built against: the rest of the dump stands
                KronwerkeCore.LOGGER.warn("Facts: the quest book could not be read: {}", e.toString());
                counts.addProperty("quests", -1);
            }
        }

        // ---- what was written, last ----

        private boolean meta() throws IOException {
            JsonObject o = new JsonObject();
            o.addProperty("format", 1);
            o.addProperty("minecraft", net.minecraft.SharedConstants.getCurrentVersion().getName());
            o.addProperty("core", ModList.get().getModContainerById(KronwerkeCore.MOD_ID).map(c -> c.getModInfo().getVersion().toString()).orElse("?"));
            o.addProperty("lock_ids_from", MachineLocks.keepsNamedResults() ? "files" : "none");
            JsonArray mods = new JsonArray();
            ModList.get().forEachModContainer((id, c) -> {
                JsonObject m = new JsonObject();
                m.addProperty("id", id);
                m.addProperty("name", c.getModInfo().getDisplayName());
                m.addProperty("version", c.getModInfo().getVersion().toString());
                mods.add(m);
            });
            o.add("mods", mods);
            o.add("counts", counts);
            o.add("seconds", seconds);
            Files.writeString(folder.resolve("meta.json"), GSON.toJson(o), StandardCharsets.UTF_8);
            KronwerkeCore.LOGGER.info("Facts: {}", counts);
            return true;
        }
    }
}
