package de.kronwerke.core.village.logic;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * A villager's conversation as the data describes it (docs/VILLAGE.md): where it starts,
 * its nodes, and what the player can answer.
 */
public record TalkDef(String kind, JsonElement name, List<Start> start, Map<String, Node> nodes) {
    public static final Set<String> EFFECTS = Set.of("start", "hand_in", "finish", "give", "unlock", "anim", "flag", "unflag", "counter", "points", "command");

    public record Start(JsonElement cond, String go) {
    }

    public record Choice(JsonElement text, JsonElement cond, List<JsonObject> effects, String go, boolean journal) {
    }

    public record Node(String id, String line, JsonElement text, String anim, List<JsonObject> effects, List<Choice> choices, String next) {
    }

    /** Reads a conversation; throws IllegalArgumentException with what is wrong. */
    public static TalkDef parse(String kind, JsonObject o) {
        Map<String, Node> nodes = new LinkedHashMap<>();
        if (!(o.get("nodes") instanceof JsonObject ns) || ns.size() == 0) throw new IllegalArgumentException(kind + "/talk.json has no nodes");
        for (Map.Entry<String, JsonElement> e : ns.entrySet()) {
            if (!(e.getValue() instanceof JsonObject n)) throw new IllegalArgumentException(kind + ": node " + e.getKey() + " is no object");
            String line = str(n, "line");
            if (line.isEmpty() && !n.has("text")) throw new IllegalArgumentException(kind + ": node " + e.getKey() + " has neither a line nor a text");
            List<Choice> choices = new ArrayList<>();
            if (n.get("choices") instanceof JsonArray a) {
                for (JsonElement ce : a) {
                    if (!(ce instanceof JsonObject c) || !c.has("text")) throw new IllegalArgumentException(kind + ": a choice of node " + e.getKey() + " has no text");
                    choices.add(new Choice(c.get("text"), c.get("if"), effects(kind, c.get("do")), str(c, "go"), c.has("journal") && c.get("journal").getAsBoolean()));
                }
            }
            nodes.put(e.getKey(), new Node(e.getKey(), line, n.get("text"), str(n, "anim"), effects(kind, n.get("do")), List.copyOf(choices), str(n, "next")));
        }
        List<Start> start = new ArrayList<>();
        if (o.get("start") instanceof JsonArray a) {
            for (JsonElement se : a) {
                if (!(se instanceof JsonObject s) || str(s, "go").isEmpty()) throw new IllegalArgumentException(kind + ": an entry of start names no node");
                start.add(new Start(s.get("if"), str(s, "go")));
            }
        } else if (o.has("start") && o.get("start").isJsonPrimitive()) {
            start.add(new Start(null, o.get("start").getAsString()));
        }
        if (start.isEmpty()) start.add(new Start(null, nodes.keySet().iterator().next()));
        for (Start s : start) if (!nodes.containsKey(s.go())) throw new IllegalArgumentException(kind + ": start leads to " + s.go() + ", which is no node");
        for (Node n : nodes.values()) {
            if (!n.next().isEmpty() && !nodes.containsKey(n.next())) throw new IllegalArgumentException(kind + ": node " + n.id() + " leads to " + n.next() + ", which is no node");
            for (Choice c : n.choices()) {
                if (!c.go().isEmpty() && !nodes.containsKey(c.go())) throw new IllegalArgumentException(kind + ": a choice of node " + n.id() + " leads to " + c.go() + ", which is no node");
            }
        }
        return new TalkDef(kind, o.get("name"), List.copyOf(start), nodes);
    }

    private static List<JsonObject> effects(String kind, JsonElement e) {
        List<JsonObject> out = new ArrayList<>();
        if (e == null) return out;
        if (!(e instanceof JsonArray a)) throw new IllegalArgumentException(kind + ": \"do\" is a list of effects");
        for (JsonElement x : a) {
            if (!(x instanceof JsonObject fx) || fx.size() != 1 || !EFFECTS.contains(fx.keySet().iterator().next())) {
                throw new IllegalArgumentException(kind + ": no known effect: " + x);
            }
            out.add(fx);
        }
        return List.copyOf(out);
    }

    private static String str(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : "";
    }
}
