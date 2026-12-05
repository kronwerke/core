package de.kronwerke.core.client.npc;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

/**
 * What of a spoken line a game shows: its text in the game's language, when each word of it
 * comes up, and how it falls into the pages of the speech box. Only German is recorded: a text
 * in another language is not what the voice says, so its words come up evenly over the time
 * the voice speaks, and its pages are cut to fit the box.
 */
public final class NpcText {
    private NpcText() {
    }

    /** A text in a language of the game ("de_de", "en_us"): in that language, else in another of the same tongue (de_de for de_at), else in English; null if none of them is there. */
    public static String pick(Map<String, String> byLanguage, String language) {
        if (byLanguage == null || byLanguage.isEmpty()) return null;
        String exact = byLanguage.get(language);
        if (exact != null) return exact;
        String tongue = language.contains("_") ? language.substring(0, language.indexOf('_') + 1) : language + "_";
        for (Map.Entry<String, String> e : byLanguage.entrySet()) if (e.getKey().startsWith(tongue)) return e.getValue();
        return byLanguage.get("en_us");
    }

    /** The words of a text as the box shows them. */
    public static String[] words(String text) {
        return text.split(" ");
    }

    /**
     * When each word of the shown text is said, in seconds since the line began: [start, end] per word. The recorded
     * text has the times of the recording; any other text is spread evenly over the time the voice speaks.
     */
    public static float[][] times(String shown, String recorded, float lead, float[][] words) {
        String[] parts = words(shown);
        float[][] out = new float[parts.length][2];
        if (shown.equals(recorded) && words.length == parts.length) {
            for (int i = 0; i < parts.length; i++) {
                out[i][0] = lead + words[i][0];
                out[i][1] = lead + words[i][1];
            }
            return out;
        }
        float from = words.length > 0 ? words[0][0] : 0f;
        float to = words.length > 0 ? words[words.length - 1][1] : 0.3f * parts.length;     // no times at all: an even pace
        float each = (to - from) / parts.length;
        for (int i = 0; i < parts.length; i++) {
            out[i][0] = lead + from + each * i;
            out[i][1] = lead + from + each * (i + 1);
        }
        return out;
    }

    /** The words cut into pages of at most `rows` rows of `width` pixels: [first, end) per page. A word wider than a row has a row to itself. */
    public static int[][] fit(String[] words, ToIntFunction<String> widthOf, int space, int width, int rows) {
        List<int[]> pages = new ArrayList<>();
        int first = 0, row = 1, x = 0;
        for (int i = 0; i < words.length; i++) {
            int w = widthOf.applyAsInt(words[i]);
            if (x > 0 && x + w > width) {
                row++;
                x = 0;
                if (row > rows) {
                    pages.add(new int[] {first, i});
                    first = i;
                    row = 1;
                }
            }
            x += w + space;
        }
        if (first < words.length) pages.add(new int[] {first, words.length});
        return pages.toArray(new int[0][]);
    }
}
