package de.kronwerke.core.event.logic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import de.kronwerke.core.event.logic.EventData.Anchor;
import de.kronwerke.core.event.logic.EventData.Riddle;
import de.kronwerke.core.event.logic.EventData.Station;
import de.kronwerke.core.event.logic.EventData.Type;

/**
 * One visit's puzzle at a station: the riddle as it is played this time. What may change from
 * visit to visit is drawn when the pair is formed, so a stream that showed one visit gives
 * away nothing of the next: the code's digits, which button belongs to whom, which plates
 * count, where the item is hidden. Each member sees a piece of their own, in which
 * {code}, {c1} to {c9} (the code's digits), {mine} (the anchors that are this member's),
 * {partner} (the others'), {hidden} and {target} are filled in.
 *
 * A riddle may have variants: each visit draws one, whose words ({color1}, any name) go into
 * the pieces and the conditions, and whose commands set the box up when the group arrives
 * and put it back when it leaves.
 *
 * Whether it is solved is decided here from what the server saw in the box: an answer, the
 * buttons pressed and when, the plates that are down, the item brought; the conditions of the
 * generic kind are looked at by the server (event/EventPuzzles), which says when they held.
 */
public final class Puzzle {
    public final Station station;
    public final Riddle riddle;
    public final String code;
    /** The anchors that belong to each role (buttons: one each; plates: a share of the chosen ones). */
    private final Map<Integer, List<String>> mine = new HashMap<>();
    /** The plates that have to be down this time. */
    private final List<String> chosen = new ArrayList<>();
    public final String hidden;
    /** The variant this visit drew (its words and its commands). */
    public final EventData.Variant variant;
    private final Map<String, Long> pressed = new HashMap<>();
    private final int roles;

    public Puzzle(Station station, Riddle riddle, int roles, Random random) {
        this.station = station;
        this.riddle = riddle;
        this.roles = Math.max(1, roles);
        StringBuilder c = new StringBuilder();
        for (int i = 0; i < riddle.code(); i++) c.append((char) ('0' + random.nextInt(10)));
        this.code = c.toString();
        if (riddle.type() == Type.BUTTONS) {
            List<String> b = new ArrayList<>(riddle.buttons());
            Collections.shuffle(b, random);
            for (int r = 0; r < this.roles; r++) mine.put(r, List.of(b.get(r % b.size())));
        } else if (riddle.type() == Type.PLATES) {
            List<String> p = new ArrayList<>(riddle.plates());
            Collections.shuffle(p, random);
            int n = riddle.count() > 0 ? riddle.count() : Math.min(p.size(), this.roles);
            chosen.addAll(p.subList(0, Math.min(n, p.size())));
            for (int i = 0; i < chosen.size(); i++) mine.computeIfAbsent(i % this.roles, k -> new ArrayList<>()).add(chosen.get(i));
        }
        this.hidden = riddle.type() == Type.ITEM ? riddle.hide().get(random.nextInt(riddle.hide().size())) : "";
        this.variant = riddle.variants().isEmpty() ? EventData.Variant.NONE : riddle.variants().get(random.nextInt(riddle.variants().size()));
    }

    /** What to fill in for {name}: the variant's words, then the code. */
    public String fill(String s) {
        for (var e : variant.vars().entrySet()) s = s.replace("{" + e.getKey() + "}", e.getValue());
        s = s.replace("{code}", code);
        for (int i = 0; i < 9; i++) s = s.replace("{c" + (i + 1) + "}", i < code.length() ? String.valueOf(code.charAt(i)) : "");
        return s;
    }

    /** The commands that set the box up for this visit (the riddle's, then the variant's), with the words filled in. */
    public List<String> setup() {
        List<String> out = new ArrayList<>();
        for (String c : riddle.setup()) out.add(fill(c));
        for (String c : variant.setup()) out.add(fill(c));
        return out;
    }

    /** The commands that put the box back when the visit ends. */
    public List<String> reset() {
        List<String> out = new ArrayList<>();
        for (String c : variant.reset()) out.add(fill(c));
        for (String c : riddle.reset()) out.add(fill(c));
        return out;
    }

    /** The commands run when the puzzle is solved (a celebration), with the words filled in. */
    public List<String> onSolve() {
        List<String> out = new ArrayList<>();
        for (String c : riddle.onSolve()) out.add(fill(c));
        return out;
    }

    /** The conditions with this visit's words filled into every text in them. */
    public List<JsonObject> conditions() {
        List<JsonObject> out = new ArrayList<>();
        for (JsonObject c : riddle.conditions()) out.add(fillJson(c.deepCopy()).getAsJsonObject());
        return out;
    }

    private JsonElement fillJson(JsonElement e) {
        if (e instanceof JsonObject o) {
            for (var en : o.entrySet()) en.setValue(fillJson(en.getValue()));
            return o;
        }
        if (e instanceof com.google.gson.JsonArray a) {
            for (int i = 0; i < a.size(); i++) a.set(i, fillJson(a.get(i)));
            return a;
        }
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) return new com.google.gson.JsonPrimitive(fill(e.getAsString()));
        return e;
    }

    /** One more member (a third joins): the roles grow, a button is shared where there are not enough. */
    void roles(int n) {
        if (riddle.type() != Type.BUTTONS) return;
        List<String> b = riddle.buttons();
        for (int r = 0; r < n; r++) {
            if (mine.containsKey(r)) continue;
            List<String> used = new ArrayList<>();
            mine.values().forEach(used::addAll);
            String free = null;
            for (String x : b) if (!used.contains(x)) free = free == null ? x : free;
            mine.put(r, List.of(free != null ? free : b.get(r % b.size())));
        }
    }

    public List<String> mine(int role) {
        return mine.getOrDefault(role, List.of());
    }

    public List<String> chosen() {
        return chosen;
    }

    /** Every anchor some member has to press (buttons) or stand on (plates). */
    public List<String> wanted() {
        List<String> out = new ArrayList<>();
        mine.values().forEach(l -> l.forEach(a -> {
            if (!out.contains(a)) out.add(a);
        }));
        return out;
    }

    /** The piece's words with this visit's values filled in; pick turns a text of the data into the player's language. */
    public String text(String template, int role, Function<JsonElement, String> pick) {
        String s = template;
        // the variant's texts first (they may hold words of the variant themselves), then its words
        for (var e : variant.texts().entrySet()) if (s.contains("{" + e.getKey() + "}")) s = s.replace("{" + e.getKey() + "}", pick.apply(e.getValue()));
        s = fill(s);
        if (s.contains("{mine}")) s = s.replace("{mine}", names(mine(role), pick));
        if (s.contains("{partner}")) {
            List<String> others = new ArrayList<>();
            for (var e : mine.entrySet()) if (e.getKey() != role) others.addAll(e.getValue());
            s = s.replace("{partner}", names(others, pick));
        }
        if (s.contains("{hidden}")) s = s.replace("{hidden}", names(hidden.isEmpty() ? List.of() : List.of(hidden), pick));
        if (s.contains("{target}")) s = s.replace("{target}", names(riddle.target().isEmpty() ? List.of() : List.of(riddle.target()), pick));
        return s;
    }

    private String names(List<String> ids, Function<JsonElement, String> pick) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < ids.size(); i++) {
            Anchor a = station.anchor(ids.get(i));
            if (i > 0) b.append(i == ids.size() - 1 ? " + " : ", ");
            b.append(a == null ? ids.get(i) : pick.apply(a.name()));
        }
        return b.toString();
    }

    // ---- what the box says ----

    public boolean answer(String text) {
        if (riddle.type() != Type.ANSWER) return false;
        String a = EventData.normalize(text);
        if (a.isEmpty()) return false;
        // the variant's words count in the answers too ("{word}")
        for (String ok : riddle.answers()) if (EventData.normalize(fill(ok)).equals(a)) return true;
        return false;
    }

    /** A button or lever was used; true when every member's own button was pressed within the window. */
    public boolean press(String anchor, long now) {
        if (riddle.type() != Type.BUTTONS) return false;
        pressed.put(anchor, now);
        long lo = Long.MAX_VALUE, hi = Long.MIN_VALUE;
        for (String a : wanted()) {
            Long t = pressed.get(a);
            if (t == null) return false;
            lo = Math.min(lo, t);
            hi = Math.max(hi, t);
        }
        return hi - lo <= riddle.window() * 1000L;
    }

    /** The plates that are down right now; true when every chosen one is. */
    public boolean plates(Set<String> down) {
        return riddle.type() == Type.PLATES && !chosen.isEmpty() && down.containsAll(chosen);
    }

    public int roles() {
        return roles;
    }
}
