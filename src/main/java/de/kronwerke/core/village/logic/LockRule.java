package de.kronwerke.core.village.logic;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * One lock of village/locks.json: what it catches (items by id, by mod or by tag, but for
 * its exceptions; dimensions; enchantments above a level) and the unlock that lifts it. The matching is
 * plain text against text, so the server, the game and the tests use the same.
 *
 * A feature catches nothing here: its unlock is read by name elsewhere (a cosmetic, an
 * ability), and the entry gives that unlock its name and its sentence.
 */
public record LockRule(String id, String unlock, String from, JsonElement name, JsonElement text, List<String> items, List<String> except, List<String> dimensions,
        int enchantAbove, List<String> enchantOf, boolean hide, boolean feature) {

    /** Reads a lock; throws IllegalArgumentException with what is wrong. */
    public static LockRule parse(JsonObject o, int place) {
        String id = o.has("id") ? o.get("id").getAsString() : "lock" + place;
        if (!o.has("unlock") || o.get("unlock").getAsString().isBlank()) throw new IllegalArgumentException("lock " + id + " names no unlock");
        List<String> items = strings(o.get("items")), except = strings(o.get("except")), dims = strings(o.get("dimensions"));
        List<String> named = new ArrayList<>(items);
        named.addAll(except);
        for (String i : named) {
            String body = i.startsWith("#") || i.startsWith("@") ? i.substring(1) : i;
            if (body.isEmpty() || (!i.startsWith("@") && !body.contains(":"))) throw new IllegalArgumentException("lock " + id + ": \"" + i + "\" is no item id, @mod or #tag");
        }
        int above = -1;
        List<String> of = List.of();
        if (o.get("enchant") instanceof JsonObject e) {
            if (!e.has("above")) throw new IllegalArgumentException("lock " + id + ": enchant needs \"above\"");
            above = Math.max(0, e.get("above").getAsInt());
            of = strings(e.get("of"));
        }
        boolean feature = o.has("feature") && o.get("feature").getAsBoolean();
        boolean catches = !items.isEmpty() || !dims.isEmpty() || above >= 0;
        if (!catches && !feature) throw new IllegalArgumentException("lock " + id + " catches nothing");
        if (catches && feature) throw new IllegalArgumentException("lock " + id + " is a feature and catches nothing, but names what it would catch");
        String show = o.has("show") ? o.get("show").getAsString() : "mark";
        if (!show.equals("mark") && !show.equals("hide")) throw new IllegalArgumentException("lock " + id + ": show is \"mark\" or \"hide\"");
        return new LockRule(id, o.get("unlock").getAsString(), o.has("from") ? o.get("from").getAsString() : "", o.get("name"), o.get("text"), items, except, dims, above, of,
                show.equals("hide"), feature);
    }

    /** Whether the lock is lifted for somebody with these unlocks. */
    public boolean lifted(Set<String> unlocks) {
        return unlocks.contains(unlock);
    }

    /** Whether the item (its id, "mod:name") is one of the lock's items and none of its exceptions; inTag answers for a tag's id. */
    public boolean catchesItem(String item, Predicate<String> inTag) {
        return among(items, item, inTag) && !among(except, item, inTag);
    }

    private static boolean among(List<String> list, String item, Predicate<String> inTag) {
        int colon = item.indexOf(':');
        String mod = colon < 0 ? "minecraft" : item.substring(0, colon);
        for (String i : list) {
            if (i.startsWith("@")) {
                if (i.substring(1).equals(mod)) return true;
            } else if (i.startsWith("#")) {
                if (inTag.test(i.substring(1))) return true;
            } else if (i.equals(item)) {
                return true;
            }
        }
        return false;
    }

    public boolean catchesDimension(String dimension) {
        return dimensions.contains(dimension);
    }

    /** Whether an enchantment of that level on an item is above what the lock allows; inTag answers for an enchantment tag's id. */
    public boolean catchesEnchant(String enchantment, int level, Predicate<String> inTag) {
        if (enchantAbove < 0 || level <= enchantAbove) return false;
        if (enchantOf.isEmpty()) return true;
        for (String e : enchantOf) {
            if (e.startsWith("#") ? inTag.test(e.substring(1)) : e.equals(enchantment)) return true;
        }
        return false;
    }

    public boolean hasItems() {
        return !items.isEmpty();
    }

    public boolean hasEnchant() {
        return enchantAbove >= 0;
    }

    private static List<String> strings(JsonElement e) {
        List<String> out = new ArrayList<>();
        if (e instanceof JsonArray a) for (JsonElement x : a) out.add(x.getAsString());
        else if (e != null && e.isJsonPrimitive()) out.add(e.getAsString());
        return List.copyOf(out);
    }

    public JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        o.addProperty("unlock", unlock);
        o.addProperty("from", from);
        if (name != null) o.add("name", name);
        if (text != null) o.add("text", text);
        JsonArray i = new JsonArray();
        items.forEach(i::add);
        o.add("items", i);
        JsonArray x = new JsonArray();
        except.forEach(x::add);
        o.add("except", x);
        JsonArray d = new JsonArray();
        dimensions.forEach(d::add);
        o.add("dimensions", d);
        if (enchantAbove >= 0) {
            JsonObject e = new JsonObject();
            e.addProperty("above", enchantAbove);
            JsonArray of = new JsonArray();
            enchantOf.forEach(of::add);
            e.add("of", of);
            o.add("enchant", e);
        }
        o.addProperty("show", hide ? "hide" : "mark");
        if (feature) o.addProperty("feature", true);
        return o;
    }
}
