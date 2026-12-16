package de.kronwerke.core.season;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;

/** A date and time in words, as a closed door names them. */
final class When {
    private static final DateTimeFormatter DE = DateTimeFormatter.ofPattern("'am' EEEE, d. MMMM yyyy, 'um' H", Locale.GERMAN);
    private static final DateTimeFormatter EN = DateTimeFormatter.ofPattern("'on' EEEE, d MMMM yyyy, 'at' h", Locale.ENGLISH);

    private When() {
    }

    /** In German and in English, the English one with the zone's short name of that day (CET or CEST). Full hours without minutes. */
    static String[] words(String iso, ZoneId zone) {
        try {
            LocalDateTime t = LocalDateTime.parse(iso);
            String min = t.getMinute() == 0 ? "" : String.format(":%02d", t.getMinute());
            String name = DateTimeFormatter.ofPattern("zzz", Locale.ENGLISH).format(t.atZone(zone));
            return new String[] {DE.format(t) + min + " Uhr", EN.format(t) + min + (t.getHour() < 12 ? " am " : " pm ") + name};
        } catch (DateTimeParseException e) {
            // no date set: say so instead of guessing one
            return new String[] {"bald", "soon"};
        }
    }
}
