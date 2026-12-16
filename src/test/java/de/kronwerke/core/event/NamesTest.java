package de.kronwerke.core.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import de.kronwerke.core.event.logic.Names;

/** What people write on a present, and whom they mean. */
class NamesTest {
    private static final Map<String, List<String>> PEOPLE = new LinkedHashMap<>();

    static {
        PEOPLE.put("opa", List.of("Opa", "Opi", "Grandpa", "Gramps", "Granddad", "Grandfather", "Großvater"));
        PEOPLE.put("lotte", List.of("Lotte"));
        PEOPLE.put("gerda", List.of("Gerda"));
        PEOPLE.put("paul", List.of("Paul"));
        PEOPLE.put("emil", List.of("Emil"));
        PEOPLE.put("frida", List.of("Frida"));
    }

    private static void means(String who, String... written) {
        for (String w : written) assertEquals(who, Names.match(w, PEOPLE), w);
    }

    @Test
    void namesAsPeopleWriteThem() {
        means("opa", "Opa", "opa", " OPA! ", "Für Opa", "fuer opa", "Oppa", "Grandpa", "granpa", "Grossvater", "Großvater", "for grandpa");
        means("lotte", "Lotte", "lotte", "Little Lotte", "Die kleine Lotte", "Lote", "Lottte", "Lotet", "Lotta", "für die kleine Lotte");
        means("gerda", "Gerda", "Tante Gerda", "Aunt Gerda", "gerta", "Greda");
        means("paul", "Paul", "Onkel Paul", "Uncle Paul", "Pual", "paull");
        means("emil", "Emil", "Emiel", "Emli", "an Emil");
        means("frida", "Frida", "Frieda", "Firda", "To: Frida");
    }

    @Test
    void nobodyIsMeant() {
        for (String w : new String[] {"", " ", null, "a", "Anna", "Peter", "Weihnachten", "Geschenk", "present", "little", "Tante", "Onkel", "für", "asdf", "Lotte Paul"}) assertNull(Names.match(w, PEOPLE), String.valueOf(w));
    }
}
