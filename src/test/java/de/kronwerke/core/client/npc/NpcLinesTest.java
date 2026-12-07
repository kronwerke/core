package de.kronwerke.core.client.npc;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Lines as the game reads them out of lines.json: a scripted line with its movement (the
 * sorceress's greeting, as exported), and a phrase without one, written as tools/npc/export.py
 * writes a recorded phrase; which text a game in a given language shows, and when its words come.
 */
class NpcLinesTest {
    private static final String PHRASE = """
            {"name": "Mechaniker", "lines": {"approach_1": {"voice": "voice/approach_1.ogg", "moment": "approach", "seconds": 1.6,
              "text": "Hallo! Komm ruhig rüber!", "texts": {"de_de": "Hallo! Komm ruhig rüber!", "en_us": "Hey there! Come on over!"},
              "words": [[0.1, 0.34], [0.4, 0.64], [0.7, 0.94], [1.0, 1.24]],
              "mouth": [[0, null], [0.1, "mouth_open"], [0.23, null], [0.4, "mouth_open"], [0.53, null], [0.7, "mouth_open"], [0.83, null], [1.0, "mouth_o"], [1.13, null]]},
             "broken": {"voice": "voice/broken.ogg"}}}
            """;

    @Test
    void theSorceressGreetingStillReads() throws Exception {
        JsonObject o = JsonParser.parseString(Files.readString(Path.of("npc/sorceress/lines.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        NpcAssets.Line greeting = NpcLines.read(o, (line, x) -> fail(line + " does not read: " + x)).lines().get("greeting");
        assertEquals("greeting", greeting.animation());
        assertEquals("voice/greeting.ogg", greeting.voice());
        assertEquals(0.35f, greeting.lead(), 1e-6);
        assertEquals(31, greeting.words().length);
        assertEquals(3, greeting.pages().length);
        assertTrue(greeting.mouth().isEmpty(), "its mouth is in its animation");
        // no text per language in the file: every game shows the recorded one, timed by the recording
        assertEquals(greeting.text(), greeting.text("en_us"));
        float[][] t = NpcText.times(greeting.text("en_us"), greeting.text(), greeting.lead(), greeting.words());
        assertEquals(0.35f + 1.76f, t[5][0], 1e-5);
        assertEquals(0.35f + 11.44f, greeting.end(), 1e-5);
    }

    @Test
    void aPhraseHasNoMovementButAMouthAndATextPerLanguage() {
        List<String> bad = new ArrayList<>();
        NpcAssets.Lines lines = NpcLines.read(JsonParser.parseString(PHRASE).getAsJsonObject(), (line, x) -> bad.add(line));
        assertEquals(List.of("broken"), bad);
        assertNull(lines.lines().get("broken"), "a line written wrong is left out, the others stay");
        NpcAssets.Line l = lines.lines().get("approach_1");
        assertNull(l.animation());
        assertEquals(0f, l.lead());
        assertEquals(0, l.pages().length);
        assertEquals("approach", l.moment());
        assertEquals("Hey there! Come on over!", l.text("en_us"));
        assertEquals("Hey there! Come on over!", l.text("fr_fr"));
        assertEquals("Hallo! Komm ruhig rüber!", l.text("de_de"));
        assertEquals("Hallo! Komm ruhig rüber!", l.text("de_at"));
        assertNull(l.mouthAt(0.05f));
        assertEquals("mouth_open", l.mouthAt(0.15f));
        assertNull(l.mouthAt(0.3f));
        assertEquals("mouth_o", l.mouthAt(1.05f));
        assertNull(l.mouthAt(1.5f));
        assertEquals(1.24f, l.end(), 1e-6);
    }

    @Test
    void languagesFallBackLikeTheNames() {
        Map<String, String> texts = new LinkedHashMap<>();
        texts.put("de_de", "Hallo");
        texts.put("en_us", "Hello");
        assertEquals("Hallo", NpcText.pick(texts, "de_ch"));
        assertEquals("Hello", NpcText.pick(texts, "en_gb"));
        assertEquals("Hello", NpcText.pick(texts, "ja_jp"));
        assertNull(NpcText.pick(Map.of("de_de", "Hallo"), "ja_jp"));
        assertNull(NpcText.pick(Map.of(), "de_de"));
    }

    @Test
    void anotherLanguageIsSpreadOverTheVoice() {
        float[][] words = {{0.1f, 0.34f}, {0.4f, 0.64f}, {0.7f, 0.94f}, {1.0f, 1.24f}};
        float[][] same = NpcText.times("Hallo! Komm ruhig rüber!", "Hallo! Komm ruhig rüber!", 0f, words);
        assertArrayEquals(words[2], same[2], 1e-6f);
        float[][] other = NpcText.times("Hey there! Come on over!", "Hallo! Komm ruhig rüber!", 0.5f, words);
        assertEquals(5, other.length);
        assertEquals(0.6f, other[0][0], 1e-5);
        assertEquals(1.74f, other[4][1], 1e-5);
        for (int i = 1; i < other.length; i++) assertEquals(other[i - 1][1], other[i][0], 1e-5);
    }

    @Test
    void pagesHoldWhatFitsTheBox() {
        String[] w = NpcText.words("aaaa bbbb cccc dddd eeee ffff gggg");
        // four letters are 4 wide, a space 1: two words to a row of 10, two rows to a page
        int[][] pages = NpcText.fit(w, String::length, 1, 10, 2);
        assertEquals(2, pages.length);
        assertArrayEquals(new int[] {0, 4}, pages[0]);
        assertArrayEquals(new int[] {4, 7}, pages[1]);
        assertArrayEquals(new int[] {0, 1}, NpcText.fit(new String[] {"averyveryverylongword"}, String::length, 1, 10, 2)[0]);
        assertEquals(1, NpcText.fit(new String[] {"a", "b"}, String::length, 1, 10, 3).length);
    }
}
