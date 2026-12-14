// Writes the puzzle drafts (event/stations/NN.json) as station files of the engine.
// Build: javac -cp <gson>:<compiled de.kronwerke.core.event.logic classes> -d out tools/event/Convert.java
// Run:   java -cp out:<same> de.kronwerke.core.event.logic.Convert <draft dir> <out dir> [spare,spare,...]
package de.kronwerke.core.event.logic;

import java.nio.file.*;
import java.util.*;
import com.google.gson.*;

/** Turns the puzzle drafts (stations/NN.json) into the engine's station files: args draftDir outDir spare,spare,... */
public class Convert {
    public static void main(String[] a) throws Exception {
        Path in = Path.of(a[0]), out = Path.of(a[1]);
        Set<String> spare = new HashSet<>(Arrays.asList(a.length > 2 ? a[2].split(",") : new String[0]));
        Files.createDirectories(out);
        Gson g = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
        List<String> names = new ArrayList<>();
        try (var l = Files.list(in)) { l.map(p -> p.getFileName().toString()).filter(n -> n.matches("\\d+\\.json")).sorted().forEach(names::add); }
        for (String n : names) {
            String id = n.substring(0, n.length() - 5);
            JsonObject d = JsonParser.parseString(Files.readString(in.resolve(n))).getAsJsonObject();
            JsonObject o = EventData.draft(id, d, EventData.DEFAULT_DIM, EventData.Rules.DEFAULT.car());
            JsonObject s = new JsonObject();
            s.addProperty("enabled", !spare.contains(id));
            s.addProperty("draft", d.has("id") ? d.get("id").getAsString() : id);
            for (var e : o.entrySet()) if (!e.getKey().equals("enabled")) s.add(e.getKey(), e.getValue());
            List<String> problems = new ArrayList<>();
            EventData.station(id, s, EventData.DEFAULT_DIM, problems);
            if (!problems.isEmpty()) System.out.println(id + ": " + problems);
            Files.writeString(out.resolve(n), g.toJson(s) + "\n");
        }
        System.out.println(names.size() + " stations written to " + out);
    }
}
