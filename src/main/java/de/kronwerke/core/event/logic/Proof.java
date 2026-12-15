package de.kronwerke.core.event.logic;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import de.kronwerke.core.event.logic.EventData.Riddle;
import de.kronwerke.core.event.logic.EventData.Station;
import de.kronwerke.core.event.logic.EventData.Type;

/**
 * Plays every variant of every riddle on paper, so a riddle nobody can win is found when the
 * files are read and not by the pair standing in front of it: the answer the solution names is
 * taken, no word in braces is left in an answer, a condition, a command or a text, and the two
 * or three roles the conditions ask for exist. What the blocks of the box do is proven in the
 * world (event/EventProof, /kw event station prove).
 */
public final class Proof {
    private static final String[] LANGS = {"de", "en"};

    private Proof() {
    }

    /** What is wrong with a station, each a line; nothing when every variant can be won. */
    public static List<String> check(Station s) {
        Set<String> out = new LinkedHashSet<>();
        for (int i = 0; i < s.riddles().size(); i++) {
            Riddle r = s.riddles().get(i);
            List<EventData.Variant> vs = r.variants().isEmpty() ? List.of(EventData.Variant.NONE) : r.variants();
            for (int v = 0; v < vs.size(); v++) {
                String where = "station " + s.id() + (s.riddles().size() > 1 ? ", riddle " + (i + 1) : "") + ", variant " + (v + 1) + ": ";
                for (String p : check(new Puzzle(s, r, 2, new Random(v), vs.get(v)))) out.add(where + p);
            }
        }
        return new ArrayList<>(out);
    }

    private static List<String> check(Puzzle pz) {
        List<String> out = new ArrayList<>();
        Riddle r = pz.riddle;
        if (r.type() == Type.ANSWER && !r.answers().isEmpty()) {
            List<String> ok = pz.accepted();
            if (ok.isEmpty()) out.add("no answer is ever right (" + String.join(", ", r.answers()) + " is not filled in)");
            for (String lang : LANGS) {
                if (ok.isEmpty() || r.solution() == null) continue;
                String told = EventData.normalize(text(pz, r.solution(), lang));
                boolean named = false;
                for (String a : ok) named |= told.contains(EventData.normalize(a));
                if (!named) out.add("the solution (" + lang + ") names no answer that counts");
            }
        }
        for (JsonObject c : pz.conditions()) if (open(c.toString())) out.add("a condition has a word nobody fills in: " + c);
        List<String> commands = new ArrayList<>(pz.setup());
        commands.addAll(pz.reset());
        commands.addAll(pz.onSolve());
        for (String c : commands) if (open(c)) out.add("a command has a word nobody fills in: " + c);
        for (String lang : LANGS) {
            for (EventData.Piece p : r.pieces()) words(pz, p.text(), lang, "a piece", out);
            for (JsonElement h : r.hints()) words(pz, h, lang, "a hint", out);
            words(pz, r.solution(), lang, "the solution", out);
            words(pz, r.extra().goal(), lang, "the goal", out);
        }
        return out;
    }

    private static void words(Puzzle pz, JsonElement text, String lang, String what, List<String> out) {
        if (text == null) return;
        String t = text(pz, text, lang);
        if (open(t)) out.add(what + " (" + lang + ") has a word nobody fills in: " + t);
    }

    private static boolean open(String s) {
        return Puzzle.LEFT_OPEN.matcher(s).find();
    }

    private static String text(Puzzle pz, JsonElement e, String lang) {
        Function<JsonElement, String> pick = x -> pick(x, lang);
        return pz.text(pick.apply(e), 0, pick);
    }

    private static String pick(JsonElement e, String lang) {
        if (e instanceof JsonObject o) return o.has(lang) ? o.get(lang).getAsString() : o.entrySet().isEmpty() ? "" : o.entrySet().iterator().next().getValue().getAsString();
        return e == null || !e.isJsonPrimitive() ? "" : e.getAsString();
    }
}
