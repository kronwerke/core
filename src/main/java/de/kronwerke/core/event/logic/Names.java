package de.kronwerke.core.event.logic;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Whose name somebody wrote on a present. People write "lotte", "Die kleine Lotte", "Fuer Opa!"
 * or "Lote": all of it counts, as long as it is clear who is meant.
 */
public final class Names {
    private Names() {
    }

    /**
     * The key of the person meant, or null when it is nobody's name or could be two people's.
     * Every word of the text is looked at; who is nearest to one of them is meant.
     */
    public static String match(String written, Map<String, List<String>> people) {
        String best = null;
        int bestAt = Integer.MAX_VALUE;
        boolean two = false;
        for (String w : (written == null ? "" : written).toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
            String word = EventData.normalize(w);
            if (word.length() < 2) continue;
            for (var e : people.entrySet()) {
                for (String n : e.getValue()) {
                    String name = EventData.normalize(n);
                    int d = distance(word, name);
                    // one slip in a short name, two in a longer one
                    if (d > (name.length() < 3 ? 0 : name.length() < 6 ? 1 : 2)) continue;
                    // a three letter name with a slip is too close to words like "fuer" or "an"
                    if (d > 0 && name.length() == 3 && word.length() < 3) continue;
                    if (d < bestAt) {
                        bestAt = d;
                        best = e.getKey();
                        two = false;
                    } else if (d == bestAt && !e.getKey().equals(best)) {
                        two = true;
                    }
                }
            }
        }
        return two ? null : best;
    }

    /** How many letters are wrong, missing, too many or swapped with their neighbour. */
    static int distance(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) d[i][0] = i;
        for (int j = 0; j <= b.length(); j++) d[0][j] = j;
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int same = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + same);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
            }
        }
        return d[a.length()][b.length()];
    }
}
