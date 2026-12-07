package de.kronwerke.core.village;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import de.kronwerke.core.village.logic.ItemSpec;
import de.kronwerke.core.village.logic.LockRule;
import org.junit.jupiter.api.Test;

/** How a task names an item that only its components tell apart, and locks that catch nothing on purpose. */
class ItemSpecTest {
    private static JsonObject json(String s) {
        return JsonParser.parseString(s.replace('\'', '"')).getAsJsonObject();
    }

    @Test
    void aPlainIdOrTagHasNoComponents() {
        ItemSpec id = ItemSpec.of("minecraft:honeycomb");
        assertEquals("minecraft:honeycomb", id.id());
        assertFalse(id.tag());
        assertFalse(id.hasComponents());
        ItemSpec tag = ItemSpec.of("#c:foods/soup");
        assertTrue(tag.tag());
        assertEquals("c:foods/soup", tag.id());
    }

    @Test
    void componentsAreReadAsTheCommandsWriteThem() {
        ItemSpec s = ItemSpec.of("productivebees:configurable_honeycomb[productivebees:bee_type=\"productivebees:frosty\"]");
        assertEquals("productivebees:configurable_honeycomb", s.id());
        assertEquals(new JsonPrimitive("productivebees:frosty"), s.components().get("productivebees:bee_type"));
        // a bare word is a string, and several components are parted by commas outside of quotes and braces
        ItemSpec two = ItemSpec.of("a:b[a:kind=a:iron, a:data={\"x\": 1, \"y\": [2, 3]}, a:name=\"x, y\"]");
        assertEquals(3, two.components().size());
        assertEquals(new JsonPrimitive("a:iron"), two.components().get("a:kind"));
        assertEquals(JsonParser.parseString("{\"x\": 1, \"y\": [2, 3]}"), two.components().get("a:data"));
        assertEquals(new JsonPrimitive("x, y"), two.components().get("a:name"));
    }

    @Test
    void aValueMatchesAsItsCodecWritesIt() {
        assertTrue(ItemSpec.same(new JsonPrimitive("productivebees:iron"), new JsonPrimitive("productivebees:iron")));
        assertFalse(ItemSpec.same(new JsonPrimitive("productivebees:iron"), new JsonPrimitive("productivebees:gold")));
        assertTrue(ItemSpec.same(new JsonPrimitive(2), new JsonPrimitive(2.0)));
        assertFalse(ItemSpec.same(new JsonPrimitive("x"), null));
        assertTrue(ItemSpec.same(JsonParser.parseString("{\"a\": 1}"), JsonParser.parseString("{\"a\": 1}")));
    }

    @Test
    void aSpecThatDoesNotFitIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> ItemSpec.of("honeycomb"));
        assertThrows(IllegalArgumentException.class, () -> ItemSpec.of("#c:foods[a:b=c]"));
        assertThrows(IllegalArgumentException.class, () -> ItemSpec.of("a:b[a:c=d"));
        assertThrows(IllegalArgumentException.class, () -> ItemSpec.of("a:b[c=d]"));
        assertThrows(IllegalArgumentException.class, () -> ItemSpec.of("a:b[a:c]"));
        assertThrows(IllegalArgumentException.class, () -> ItemSpec.of("a:b[]"));
        assertThrows(IllegalArgumentException.class, () -> ItemSpec.of("a:b[a:c={x]"));
    }

    @Test
    void aFeatureCatchesNothingButNamesItsUnlock() {
        LockRule f = LockRule.parse(json("{'id': 'innkeeper_spirits', 'unlock': 'cosmetic.kitchen_spirits', 'from': 'innkeeper', 'name': {'de': 'K', 'en': 'K'}, 'feature': true}"), 0);
        assertTrue(f.feature());
        assertFalse(f.hasItems());
        assertFalse(f.hasEnchant());
        assertFalse(f.catchesItem("minecraft:stick", t -> true));
        assertTrue(LockRule.parse(f.toJson(), 1).feature());
        // without "feature" a lock that catches nothing is a slip, and a feature that names things to catch is one as well
        assertThrows(IllegalArgumentException.class, () -> LockRule.parse(json("{'unlock': 'x'}"), 0));
        assertThrows(IllegalArgumentException.class, () -> LockRule.parse(json("{'unlock': 'x', 'feature': true, 'items': ['minecraft:stick']}"), 0));
    }
}
