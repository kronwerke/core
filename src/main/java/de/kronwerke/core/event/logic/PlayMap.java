package de.kronwerke.core.event.logic;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The map from above for the text players of the hunt's test (event/EventPlay), drawn like a
 * minimap: north at the top, one letter a block, the player in the middle. The symbols with a
 * fixed meaning are below; every notable material (a colour of wool, concrete, glass, a
 * carpet) gets a letter of its own when it first shows up, small on the floor and capital
 * where it stands as a block. The legend names only what the map shows.
 */
public final class PlayMap {
    public static final char SELF = '@', PARTNER = 'P', PLAYER = 'p', WALL = '#', FLOOR = '.', LOWER = ',', DROP = '_', STEP = '^', WATER = '~',
            DOOR_OPEN = 'D', DOOR_SHUT = 'd', PLATE = 'o', FENCE = '|', LADDER = 'H', WATER_DEEP = '%', UNSEEN = ' ';

    private static final Map<Character, String> FIXED = new LinkedHashMap<>();

    static {
        FIXED.put(SELF, "du");
        FIXED.put(PARTNER, "dein Partner");
        FIXED.put(PLAYER, "andere Spieler");
        FIXED.put(WALL, "Wand / fester Block in Augenhöhe");
        FIXED.put(FLOOR, "Boden auf deiner Höhe");
        FIXED.put(STEP, "ein Block höher (draufspringen)");
        FIXED.put(FENCE, "Zaun, Mauer (zu hoch zum Draufspringen, man sieht darüber)");
        FIXED.put(LOWER, "Boden einen Block tiefer");
        FIXED.put(DROP, "Abgrund (tiefer als 9 Blöcke)");
        FIXED.put(WATER, "Wasser");
        FIXED.put(WATER_DEEP, "Wasser weiter unten");
        FIXED.put(LADDER, "Leiter (hoch und runter)");
        FIXED.put(DOOR_OPEN, "Tür/Tor offen");
        FIXED.put(DOOR_SHUT, "Tür/Tor zu");
        FIXED.put(PLATE, "Druckplatte");
    }

    // letters free for materials: not the fixed ones (d, h, o, p) nor ones easily read as them
    private static final String POOL = "abcefgijkmnqrstuvwxyz";

    /** The letters given to materials in one map, in the order they came. */
    private final Map<String, Character> letters = new LinkedHashMap<>();

    /** What the cell dx dz (from the player, east and south positive) shows. */
    public interface Cells {
        char at(int dx, int dz);
    }

    /** The letter of a material: small as floor, capital as a block standing there; ? once all letters are taken. */
    public char letter(String material, boolean block) {
        Character c = letters.get(material);
        if (c == null) {
            if (letters.size() >= POOL.length()) return '?';
            c = POOL.charAt(letters.size());
            letters.put(material, c);
        }
        return block ? Character.toUpperCase(c) : c;
    }

    /** The row (dz from the player) the last map drawn starts with: rows nobody sees at the top and the bottom are left out. */
    private int top;

    public int top() {
        return top;
    }

    /** The map's rows, north first, each cut after its last symbol, without empty rows at the top and the bottom, and the legend of what it shows. */
    public String render(int radius, Cells cells) {
        java.util.List<String> rows = new java.util.ArrayList<>();
        java.util.Set<Character> used = new java.util.LinkedHashSet<>();
        for (int dz = -radius; dz <= radius; dz++) {
            StringBuilder row = new StringBuilder();
            for (int dx = -radius; dx <= radius; dx++) {
                char ch = dx == 0 && dz == 0 ? SELF : cells.at(dx, dz);
                row.append(ch);
                if (ch != UNSEEN) used.add(ch);
            }
            int end = row.length();
            while (end > 0 && row.charAt(end - 1) == UNSEEN) end--;
            rows.add(row.substring(0, end));
        }
        int first = 0, last = rows.size() - 1;
        while (first < radius && rows.get(first).isEmpty()) first++;
        while (last > radius && rows.get(last).isEmpty()) last--;
        top = first - radius;
        StringBuilder b = new StringBuilder();
        for (int i = first; i <= last; i++) b.append(rows.get(i)).append('\n');
        b.append(legend(used));
        return b.toString();
    }

    /** The symbols used, each with its meaning, the fixed ones first. */
    public String legend(java.util.Set<Character> used) {
        StringBuilder b = new StringBuilder("Legende:");
        for (var e : FIXED.entrySet()) if (used.contains(e.getKey())) b.append(' ').append(e.getKey()).append('=').append(e.getValue()).append(';');
        if (used.stream().anyMatch(Character::isDigit)) b.append(" 2 bis 9=Boden so viele Blöcke tiefer;");
        for (var e : letters.entrySet()) {
            char small = e.getValue(), big = Character.toUpperCase(small);
            boolean s = used.contains(small), l = used.contains(big);
            if (!s && !l) continue;
            b.append(' ');
            if (s) b.append(small);
            if (s && l) b.append('/');
            if (l) b.append(big);
            b.append('=').append(e.getKey());
            if (s && l) b.append(" (Boden/Block)");
            else if (l) b.append(" (Block)");
            b.append(';');
        }
        if (b.charAt(b.length() - 1) == ';') b.setLength(b.length() - 1);
        return b.toString();
    }
}
