package de.kronwerke.core.boss;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The boss gate's list (bosses.gate) read and decided without the game, so it can be tested.
 * A boss waits for a stage ("kronwerke:stage3") or for a dimension. A dimension is not looked
 * up here: it is open when the dimension's own door is (LockedDimensions), so moving the
 * Nether to another stage moves the wither with it.
 */
public final class GateRules {
    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final Pattern STAGE = Pattern.compile("(?:([a-z0-9_.-]+):)?stage(\\d+)|(\\d+)");

    private GateRules() {
    }

    /** What one boss waits for: a dimension, or a stage with its number. */
    public record Wait(String dimension, String stage, int number) {
        static Wait dimension(String id) {
            return new Wait(id, null, 0);
        }

        static Wait stage(String id, int number) {
            return new Wait(null, id, number);
        }

        public boolean isDimension() {
            return dimension != null;
        }
    }

    /**
     * Reads "boss=what" lines into boss id -> wait. A line that is no such pair is named in
     * problems and skipped; a boss named twice keeps its last line.
     */
    public static Map<String, Wait> parse(List<? extends String> lines, List<String> problems) {
        Map<String, Wait> m = new LinkedHashMap<>();
        for (String line : lines) {
            int eq = line.indexOf('=');
            String boss = eq > 0 ? line.substring(0, eq).trim() : "";
            String what = eq > 0 ? line.substring(eq + 1).trim() : "";
            if (!ID.matcher(boss).matches()) {
                problems.add(line + ": no boss id before the =");
                continue;
            }
            Matcher s = STAGE.matcher(what);
            if (s.matches()) {
                String digits = s.group(2) != null ? s.group(2) : s.group(3);
                int n = Integer.parseInt(digits);
                // a bare number or "stage3" is one of Core's stages
                String id = (s.group(1) != null ? s.group(1) : "kronwerke") + ":stage" + n;
                m.put(boss, Wait.stage(id, n));
            } else if (ID.matcher(what).matches()) {
                m.put(boss, Wait.dimension(what));
            } else {
                problems.add(line + ": " + (what.isEmpty() ? "nothing" : what) + " is no stage and no dimension");
            }
        }
        return m;
    }

    /** Whether the wait is over: the stage is reached, or the dimension's door is open. */
    public static boolean open(Wait w, int stageNow, Predicate<String> dimensionOpen) {
        return w.isDimension() ? dimensionOpen.test(w.dimension()) : stageNow >= w.number();
    }
}
