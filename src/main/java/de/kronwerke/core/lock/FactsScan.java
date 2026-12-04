package de.kronwerke.core.lock;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.DynamicOps;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.FluidIngredient;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

/**
 * Reads what a recipe object holds, whatever mod it is from: every ingredient, stack, fluid,
 * block, entity type and entry of a mod's own registry (Mekanism's chemicals) that can be
 * reached from the recipe's fields, each with the path of field names that leads to it.
 * <p>
 * A recipe's JSON names things by id and leaves open what a key means. The object knows the
 * kind: an {@link Ingredient} is always something a recipe takes, and the game itself says
 * which items it accepts (tags, differences, a mod's own ingredient types, all resolved as
 * they are on this server). Stacks and plain registry entries are told apart by their path.
 * <p>
 * Only fields are read. Nothing is called on a mod's object, so no lazy value is forced and
 * no recipe is changed.
 */
final class FactsScan {
    private static final int MAX_DEPTH = 8, MAX_NODES = 4000, MAX_ELEMENTS = 1024, MAX_PATCH = 4000;

    /** Kinds of leaves, short because they are written some hundred thousand times. */
    static final String ING = "ing", STACK = "stack", FLUID_ING = "fluid_ing", FLUID = "fluid", ITEM = "item", BLOCK = "block",
            FLUID_REF = "fluid_ref", ENTITY = "entity", TAG = "tag", KEY = "key", REG = "reg";

    private final DynamicOps<JsonElement> ops;
    /** Lists of accepted items, each written once and named by its number. */
    private final Map<List<String>, Integer> sets = new HashMap<>();
    private final List<List<String>> setList = new ArrayList<>();
    private final Map<Class<?>, Field[]> fields = new HashMap<>();
    /** The registry a class's objects are entries of, empty when they are none. */
    private final Map<Class<?>, Optional<Registry<Object>>> registryOf = new HashMap<>();

    private JsonArray out;
    private Map<Object, Boolean> seen;
    private Object root;
    private int nodes;

    FactsScan(DynamicOps<JsonElement> ops) {
        this.ops = ops;
    }

    List<List<String>> sets() {
        return setList;
    }

    /** Everything reachable from the recipe's fields. */
    JsonArray scan(Object recipe) {
        out = new JsonArray();
        seen = new IdentityHashMap<>();
        nodes = 0;
        root = recipe;
        seen.put(recipe, Boolean.TRUE);
        fieldsOf(recipe, "", 0);
        return out;
    }

    /** The recipe's own numbers and flags (times, energy, chances that sit on the recipe itself). */
    JsonObject primitives(Object o) {
        JsonObject p = new JsonObject();
        for (Field f : fields(o.getClass())) {
            Class<?> t = f.getType();
            try {
                if (t == boolean.class) p.addProperty(f.getName(), f.getBoolean(o));
                else if (t == int.class || t == long.class || t == short.class || t == byte.class) p.addProperty(f.getName(), ((Number) f.get(o)).longValue());
                else if (t == float.class || t == double.class) {
                    double d = ((Number) f.get(o)).doubleValue();
                    if (!Double.isNaN(d) && !Double.isInfinite(d)) p.addProperty(f.getName(), d);
                } else if (t.isEnum() && f.get(o) != null) p.addProperty(f.getName(), f.get(o).toString());
            } catch (IllegalAccessException | RuntimeException e) {
                // a field the module does not open
            }
        }
        return p;
    }

    // ---- leaves, also used for what the vanilla interface answers ----

    JsonObject ingredient(Ingredient ing, String path, int count) {
        JsonObject o = leaf(ING, path);
        if (count != 1) o.addProperty("n", count);
        List<String> entries = new ArrayList<>();
        try {
            Set<String> distinct = new LinkedHashSet<>();
            for (ItemStack s : ing.getItems()) if (!s.isEmpty() && !emptyTag(s)) distinct.add(entry(s));
            entries.addAll(distinct);
        } catch (RuntimeException | LinkageError e) {
            o.addProperty("error", e.toString());
        }
        put(o, entries);
        JsonArray tags = new JsonArray();
        try {
            if (ing.isCustom()) {
                ResourceLocation type = net.neoforged.neoforge.registries.NeoForgeRegistries.INGREDIENT_TYPES.getKey(ing.getCustomIngredient().getType());
                o.addProperty("custom", String.valueOf(type));
            } else {
                for (Ingredient.Value v : ing.getValues()) if (v instanceof Ingredient.TagValue t) tags.add(t.tag().location().toString());
            }
        } catch (RuntimeException | LinkageError e) {
            // the items are what counts
        }
        if (!tags.isEmpty()) o.add("tags", tags);
        return o;
    }

    /** NeoForge's stand-in for a tag with nothing in it: a barrier named after the tag. */
    private static boolean emptyTag(ItemStack s) {
        if (!s.is(net.minecraft.world.item.Items.BARRIER)) return false;
        net.minecraft.network.chat.Component name = s.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
        return name != null && name.getString().startsWith("Empty Tag: ");
    }

    JsonObject stack(ItemStack s, String path) {
        JsonObject o = leaf(STACK, path);
        o.addProperty("id", BuiltInRegistries.ITEM.getKey(s.getItem()).toString());
        if (s.getCount() != 1) o.addProperty("n", s.getCount());
        JsonElement patch = patch(s.getComponentsPatch());
        if (patch != null) o.add("c", patch);
        return o;
    }

    private JsonObject fluidIngredient(FluidIngredient ing, String path, int amount) {
        JsonObject o = leaf(FLUID_ING, path);
        if (amount > 0) o.addProperty("n", amount);
        List<String> entries = new ArrayList<>();
        try {
            Set<String> distinct = new LinkedHashSet<>();
            for (FluidStack s : ing.getStacks()) if (!s.isEmpty()) distinct.add(BuiltInRegistries.FLUID.getKey(s.getFluid()).toString());
            entries.addAll(distinct);
        } catch (RuntimeException | LinkageError e) {
            o.addProperty("error", e.toString());
        }
        put(o, entries);
        return o;
    }

    private JsonObject fluidStack(FluidStack s, String path) {
        JsonObject o = leaf(FLUID, path);
        o.addProperty("id", BuiltInRegistries.FLUID.getKey(s.getFluid()).toString());
        o.addProperty("n", s.getAmount());
        return o;
    }

    private static JsonObject leaf(String kind, String path) {
        JsonObject o = new JsonObject();
        o.addProperty("k", kind);
        o.addProperty("p", path);
        return o;
    }

    /** One accepted item: its id, and its components after it when it has any (a bee's kind, a potion). */
    private String entry(ItemStack s) {
        String id = BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
        JsonElement patch = patch(s.getComponentsPatch());
        return patch == null ? id : id + patch;
    }

    private JsonElement patch(DataComponentPatch patch) {
        if (patch.isEmpty()) return null;
        try {
            JsonElement j = DataComponentPatch.CODEC.encodeStart(ops, patch).result().orElse(null);
            if (j == null || j.toString().length() > MAX_PATCH) return new com.google.gson.JsonPrimitive("?");
            return j;
        } catch (RuntimeException e) {
            return new com.google.gson.JsonPrimitive("?");
        }
    }

    private void put(JsonObject o, List<String> entries) {
        if (entries.isEmpty()) {
            o.addProperty("none", true);
        } else if (entries.size() == 1) {
            o.addProperty("i", entries.get(0));
        } else {
            Integer n = sets.get(entries);
            if (n == null) {
                n = setList.size();
                List<String> kept = List.copyOf(entries);
                sets.put(kept, n);
                setList.add(kept);
            }
            o.addProperty("s", n);
        }
    }

    // ---- the walk ----

    private void fieldsOf(Object o, String path, int depth) {
        for (Field f : fields(o.getClass())) {
            if (f.getType().isPrimitive()) continue;
            Object v;
            try {
                v = f.get(o);
            } catch (IllegalAccessException | RuntimeException e) {
                continue;
            }
            visit(v, path.isEmpty() ? f.getName() : path + "." + f.getName(), depth + 1, o);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void visit(Object v, String path, int depth, Object owner) {
        if (v == null || depth > MAX_DEPTH || ++nodes > MAX_NODES) return;
        if (v instanceof String || v instanceof Number || v instanceof Boolean || v instanceof Character || v instanceof Enum<?> || v instanceof Class<?>) return;
        if (v instanceof Ingredient ing) {
            if (ing != Ingredient.EMPTY && (ing.isCustom() || ing.getValues().length > 0)) add(ingredient(ing, path, 1), owner);
        } else if (v instanceof SizedIngredient si) {
            add(ingredient(si.ingredient(), path, si.count()), owner);
        } else if (v instanceof ItemStack s) {
            if (!s.isEmpty()) add(stack(s, path), owner);
        } else if (v instanceof FluidIngredient fi) {
            if (!fi.isEmpty()) add(fluidIngredient(fi, path, 0), owner);
        } else if (v instanceof SizedFluidIngredient sfi) {
            add(fluidIngredient(sfi.ingredient(), path, sfi.amount()), owner);
        } else if (v instanceof FluidStack fs) {
            if (!fs.isEmpty()) add(fluidStack(fs, path), owner);
        } else if (v instanceof Item i) {
            add(named(ITEM, path, BuiltInRegistries.ITEM.getKey(i)), owner);
        } else if (v instanceof Block b) {
            add(named(BLOCK, path, BuiltInRegistries.BLOCK.getKey(b)), owner);
        } else if (v instanceof BlockState bs) {
            add(named(BLOCK, path, BuiltInRegistries.BLOCK.getKey(bs.getBlock())), owner);
        } else if (v instanceof Fluid fl) {
            add(named(FLUID_REF, path, BuiltInRegistries.FLUID.getKey(fl)), owner);
        } else if (v instanceof FluidState st) {
            add(named(FLUID_REF, path, BuiltInRegistries.FLUID.getKey(st.getType())), owner);
        } else if (v instanceof EntityType<?> et) {
            add(named(ENTITY, path, BuiltInRegistries.ENTITY_TYPE.getKey(et)), owner);
        } else if (v instanceof TagKey<?> tag) {
            JsonObject o = named(TAG, path, tag.location());
            o.addProperty("reg", tag.registry().location().toString());
            add(o, owner);
        } else if (v instanceof ResourceKey<?> key) {
            JsonObject o = named(KEY, path, key.location());
            o.addProperty("reg", key.registry().toString());
            add(o, owner);
        } else if (v instanceof HolderSet<?> set) {
            Optional<? extends TagKey<?>> tag = set.unwrapKey();
            if (tag.isPresent()) visit(tag.get(), path, depth, owner);
            else each(set, path, depth, owner);
        } else if (v instanceof Holder<?> h) {
            if (h.isBound()) visit(h.value(), path, depth, owner);
            else h.unwrapKey().ifPresent(k -> visit(k, path, depth, owner));
        } else if (v instanceof Optional<?> opt) {
            opt.ifPresent(x -> visit(x, path, depth, owner));
        } else if (v instanceof Either<?, ?> e) {
            e.left().ifPresent(x -> visit(x, path, depth, owner));
            e.right().ifPresent(x -> visit(x, path, depth, owner));
        } else if (v instanceof Pair<?, ?> p) {
            visit(p.getFirst(), path + ".first", depth + 1, v);
            visit(p.getSecond(), path + ".second", depth + 1, v);
        } else if (v instanceof Map<?, ?> m) {
            if (seen.put(v, Boolean.TRUE) != null) return;
            int i = 0;
            try {
                for (Map.Entry<?, ?> e : ((Map<Object, Object>) m).entrySet()) {
                    if (i >= MAX_ELEMENTS) break;
                    Object k = e.getKey();
                    String name = k instanceof String || k instanceof Number || k instanceof Character || k instanceof Enum<?> || k instanceof ResourceLocation ? k.toString() : "#" + i;
                    if (name.startsWith("#")) visit(k, path + "{" + name + "}.key", depth + 1, v);
                    visit(e.getValue(), path + "{" + name + "}", depth + 1, v);
                    i++;
                }
            } catch (RuntimeException e) {
                // a map that answers no entries
            }
        } else if (v instanceof Iterable<?> it) {
            if (seen.put(v, Boolean.TRUE) != null) return;
            each(it, path, depth, v);
        } else if (v instanceof Object[] arr) {
            if (seen.put(v, Boolean.TRUE) != null) return;
            for (int i = 0; i < arr.length && i < MAX_ELEMENTS; i++) visit(arr[i], path + "[" + i + "]", depth + 1, v);
        } else {
            Class<?> c = v.getClass();
            Optional<Registry<Object>> reg = registryOf.get(c);
            if (reg == null) {
                reg = findRegistry(v);
                registryOf.put(c, reg);
            }
            if (reg.isPresent()) {
                reg.get().getResourceKey(v).ifPresent(k -> {
                    JsonObject o = named(REG, path, k.location());
                    o.addProperty("reg", k.registry().toString());
                    add(o, owner);
                });
                return;
            }
            if (!walkable(c) || seen.put(v, Boolean.TRUE) != null) return;
            fieldsOf(v, path, depth);
        }
    }

    private void each(Iterable<?> it, String path, int depth, Object owner) {
        int i = 0;
        try {
            for (Object x : it) {
                if (i >= MAX_ELEMENTS) break;
                visit(x, path + "[" + i + "]", depth + 1, owner);
                i++;
            }
        } catch (RuntimeException e) {
            // a collection that cannot be read
        }
    }

    private static JsonObject named(String kind, String path, ResourceLocation id) {
        JsonObject o = leaf(kind, path);
        o.addProperty("id", String.valueOf(id));
        return o;
    }

    /** A leaf that sits in an object of a mod carries that object's numbers: a stack's chance, an ingredient's amount. */
    private void add(JsonObject leaf, Object owner) {
        // the recipe's own numbers are written once, with the recipe
        if (owner != null && owner != root && walkable(owner.getClass())) {
            JsonObject p = primitives(owner);
            if (p.size() > 0) leaf.add("of", p);
        }
        out.add(leaf);
    }

    /** The registry the object is an entry of: only the kinds a recipe can take or give, and every registry a mod made. */
    @SuppressWarnings("unchecked")
    private static Optional<Registry<Object>> findRegistry(Object v) {
        for (Registry<?> r : BuiltInRegistries.REGISTRY) {
            ResourceLocation name = r.key().location();
            boolean vanilla = name.getNamespace().equals("minecraft") || name.getNamespace().equals("neoforge");
            if (vanilla && !WANTED.contains(name.getPath())) continue;
            try {
                if (((Registry<Object>) r).getResourceKey(v).isPresent()) return Optional.of((Registry<Object>) r);
            } catch (RuntimeException e) {
                // a registry of another kind of object
            }
        }
        return Optional.empty();
    }

    private static final Set<String> WANTED = Set.of("potion", "mob_effect", "villager_profession", "block_entity_type");

    private static boolean walkable(Class<?> c) {
        if (c.isPrimitive() || c.isEnum() || c.isArray() || c.isSynthetic() || c.isHidden()) return false;
        String n = c.getName();
        if (n.contains("$$Lambda")) return false;
        for (String p : CLOSED) if (n.startsWith(p)) return false;
        if (n.startsWith("net.minecraft.")) return n.startsWith("net.minecraft.world.item.crafting.");
        if (n.startsWith("net.neoforged.")) return n.startsWith("net.neoforged.neoforge.common.crafting.") || n.startsWith("net.neoforged.neoforge.fluids.crafting.");
        return true;
    }

    /** Libraries: nothing of a recipe is in there, and much that leads away from it. */
    private static final String[] CLOSED = {"java.", "javax.", "jdk.", "sun.", "com.sun.", "com.google.", "com.mojang.", "it.unimi.", "io.netty.", "kotlin.",
            "kotlinx.", "scala.", "org.apache.", "org.slf4j.", "org.spongepowered.", "org.joml.", "org.objectweb.", "org.lwjgl.", "org.jetbrains.", "com.electronwill.",
            "cpw.mods.", "net.neoforged.fml.", "net.neoforged.bus."};

    private Field[] fields(Class<?> c) {
        Field[] known = fields.get(c);
        if (known != null) return known;
        List<Field> list = new ArrayList<>();
        List<Class<?>> chain = new ArrayList<>();
        for (Class<?> k = c; k != null && k != Object.class; k = k.getSuperclass()) chain.add(k);
        Collections.reverse(chain);
        for (Class<?> k : chain) {
            Field[] declared;
            try {
                declared = k.getDeclaredFields();
            } catch (LinkageError | RuntimeException e) {
                continue; // a class that names another one that is not on this side
            }
            for (Field f : declared) {
                if (Modifier.isStatic(f.getModifiers()) || f.isSynthetic()) continue;
                try {
                    f.setAccessible(true);
                    list.add(f);
                } catch (RuntimeException e) {
                    // a module that does not open its fields
                }
            }
        }
        Field[] arr = list.toArray(new Field[0]);
        fields.put(c, arr);
        return arr;
    }
}
