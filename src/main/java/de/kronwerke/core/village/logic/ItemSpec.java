package de.kronwerke.core.village.logic;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

/**
 * What a task or a condition names as an item: an id, a #tag, or an id with components that
 * the item must carry, written as in the game's commands:
 * {@code productivebees:configurable_honeycomb[productivebees:bee_type="productivebees:iron"]}.
 * Several components are parted by commas; a value is JSON (a bare word is a string). One
 * item id stands for many kinds this way (the honeycombs of Productive Bees are one item).
 */
public record ItemSpec(String id, boolean tag, Map<String, JsonElement> components) {
    private static final Map<String, ItemSpec> READ = new ConcurrentHashMap<>();

    /** Reads a spec, once; throws IllegalArgumentException with what is wrong. */
    public static ItemSpec of(String spec) {
        ItemSpec known = READ.get(spec);
        if (known != null) return known;
        ItemSpec read = parse(spec);
        READ.put(spec, read);
        return read;
    }

    static ItemSpec parse(String spec) {
        String s = spec.trim();
        boolean tag = s.startsWith("#");
        int open = s.indexOf('[');
        String id = (open < 0 ? s : s.substring(0, open)).substring(tag ? 1 : 0).trim();
        if (id.isEmpty() || !id.contains(":")) throw new IllegalArgumentException("\"" + spec + "\" names no item id or #tag");
        Map<String, JsonElement> components = new LinkedHashMap<>();
        if (open >= 0) {
            if (tag) throw new IllegalArgumentException("\"" + spec + "\": a tag carries no components");
            if (!s.endsWith("]")) throw new IllegalArgumentException("\"" + spec + "\": the components end with ]");
            String body = s.substring(open + 1, s.length() - 1);
            for (String part : split(body)) {
                int eq = part.indexOf('=');
                if (eq <= 0) throw new IllegalArgumentException("\"" + spec + "\": a component is name=value (" + part + ")");
                String name = part.substring(0, eq).trim();
                if (!name.contains(":")) throw new IllegalArgumentException("\"" + spec + "\": a component's name has a namespace (" + name + ")");
                components.put(name, value(part.substring(eq + 1).trim(), spec));
            }
            if (components.isEmpty()) throw new IllegalArgumentException("\"" + spec + "\": [] names no component");
        }
        return new ItemSpec(id, tag, Map.copyOf(components));
    }

    /** The parts between commas that are not inside quotes, braces or brackets. */
    private static java.util.List<String> split(String body) {
        java.util.List<String> parts = new java.util.ArrayList<>();
        int depth = 0;
        boolean quoted = false;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);
            if (quoted) {
                if (c == '\\' && i + 1 < body.length()) {
                    b.append(c).append(body.charAt(++i));
                    continue;
                }
                if (c == '"') quoted = false;
            } else if (c == '"') {
                quoted = true;
            } else if (c == '{' || c == '[') {
                depth++;
            } else if (c == '}' || c == ']') {
                depth--;
            } else if (c == ',' && depth == 0) {
                if (!b.toString().isBlank()) parts.add(b.toString().trim());
                b.setLength(0);
                continue;
            }
            b.append(c);
        }
        if (!b.toString().isBlank()) parts.add(b.toString().trim());
        return parts;
    }

    private static JsonElement value(String text, String spec) {
        if (text.isEmpty()) throw new IllegalArgumentException("\"" + spec + "\": a component has no value");
        char c = text.charAt(0);
        if (c == '"' || c == '{' || c == '[' || c == '-' || Character.isDigit(c) || text.equals("true") || text.equals("false")) {
            try {
                return JsonParser.parseString(text);
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("\"" + spec + "\": the value " + text + " is no JSON");
            }
        }
        return new JsonPrimitive(text);
    }

    public boolean hasComponents() {
        return !components.isEmpty();
    }

    /** Whether a component's value, as its codec writes it, is the one asked for. */
    public static boolean same(JsonElement wanted, JsonElement has) {
        if (has == null) return false;
        if (wanted.equals(has)) return true;
        // a number written 2 and read 2.0, or a string the data wrote without quotes
        if (wanted.isJsonPrimitive() && has.isJsonPrimitive()) return wanted.getAsString().equals(has.getAsString());
        return false;
    }
}
