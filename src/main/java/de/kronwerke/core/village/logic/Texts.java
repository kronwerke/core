package de.kronwerke.core.village.logic;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * A text of the village's data: a plain string, or one string per language ("de", "en").
 * German for every German locale, English for everything else; the other one where the
 * wanted one is missing.
 */
public final class Texts {
    private Texts() {
    }

    /** "de" or "en" for a game's locale (de_de, de_at, en_us ...). */
    public static String lang(String locale) {
        return locale != null && locale.toLowerCase(java.util.Locale.ROOT).startsWith("de") ? "de" : "en";
    }

    /** The text in the language, or the empty string when there is none at all. */
    public static String pick(JsonElement text, String lang) {
        if (text == null || text.isJsonNull()) return "";
        if (text.isJsonPrimitive()) return text.getAsString();
        if (!text.isJsonObject()) return "";
        JsonObject o = text.getAsJsonObject();
        String other = lang.equals("de") ? "en" : "de";
        if (o.has(lang) && o.get(lang).isJsonPrimitive()) return o.get(lang).getAsString();
        if (o.has(other) && o.get(other).isJsonPrimitive()) return o.get(other).getAsString();
        return "";
    }

    /** Whether a text is there in that very language. */
    public static boolean has(JsonElement text, String lang) {
        if (text == null || text.isJsonNull()) return false;
        if (text.isJsonPrimitive()) return true;
        return text.isJsonObject() && text.getAsJsonObject().has(lang);
    }
}
