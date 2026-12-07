package de.kronwerke.core.event;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import de.kronwerke.core.config.KronwerkeConfig;
import de.kronwerke.core.event.logic.EventData;
import de.kronwerke.core.event.logic.Hunt;
import de.kronwerke.core.event.logic.Hunt.Runner;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * /kw event ... for whoever runs the evening (docs/EVENT.md), and /jagd (/hunt) for the
 * players: the book, an answer, the hint.
 */
public final class EventCommand {
    private EventCommand() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("event").requires(s -> s.hasPermission(2))
                .executes(EventCommand::status)
                .then(Commands.literal("status").executes(EventCommand::status))
                .then(Commands.literal("start").executes(c -> run(c, () -> {
                    if (EventMode.hunt().phase() != Hunt.Phase.ARRIVE) return "Die Jagd läuft schon. Von vorn: /kw event reset";
                    EventMode.begin();
                    return null;
                }, "Die Jagd läuft. Jeder bekommt jetzt seinen Partner.")))
                .then(Commands.literal("pause").executes(c -> run(c, () -> {
                    EventMode.pause(true);
                    return null;
                }, "Pause: die Uhr steht, niemand wird gepaart.")))
                .then(Commands.literal("resume").executes(c -> run(c, () -> {
                    EventMode.pause(false);
                    return null;
                }, "Weiter.")))
                .then(Commands.literal("finale").executes(c -> run(c, () -> {
                    boolean open = EventMode.hunt().phase() == Hunt.Phase.FINALE;
                    if (!open && EventMode.hunt().phase() != Hunt.Phase.SPREAD) return "Das Finale gibt es nur, während die Jagd läuft.";
                    EventMode.finale();
                    return null;
                }, "Finale. Ein zweites /kw event finale öffnet den Schatz sofort, auch wenn jemand fehlt.")))
                .then(Commands.literal("stop").executes(c -> run(c, () -> {
                    EventMode.stop();
                    return null;
                }, "Die Jagd ist beendet. Die Messung steht in " + EventBench.file().replace(".csv", "-summary.txt") + ".")))
                .then(Commands.literal("reset").executes(c -> run(c, () -> {
                    EventMode.reset();
                    return null;
                }, "Zurück auf Anfang: niemand hat jemanden getroffen, alle warten auf den Start.")))
                .then(Commands.literal("reload").executes(EventCommand::reload))
                .then(Commands.literal("players").executes(EventCommand::players))
                .then(Commands.literal("pair")
                        .executes(c -> {
                            if (!EventMode.on() || EventMode.hunt().phase() != Hunt.Phase.SPREAD) return fail(c, "Gepaart wird nur, während die Jagd läuft.");
                            int n = EventMode.hunt().forceRound(EventMode.clock());
                            return ok(c, n + " neue Treffen, auch mit Leuten, die sich schon kannten, wo es nicht anders ging.");
                        })
                        .then(Commands.argument("a", StringArgumentType.word()).then(Commands.argument("b", StringArgumentType.word()).executes(c -> run(c, () ->
                                EventMode.hunt().force(StringArgumentType.getString(c, "a"), StringArgumentType.getString(c, "b"), EventMode.clock()),
                                "Gepaart.")))))
                .then(Commands.literal("never")
                        .executes(EventCommand::neverList)
                        .then(Commands.argument("a", StringArgumentType.word()).then(Commands.argument("b", StringArgumentType.word())
                                .executes(c -> never(c, true))
                                .then(Commands.literal("off").executes(c -> never(c, false))))))
                .then(Commands.literal("station").then(Commands.literal("add").then(Commands.argument("id", StringArgumentType.word()).executes(EventCommand::stationAdd))))
                .then(Commands.literal("snippet").then(Commands.literal("add").then(Commands.argument("id", StringArgumentType.word()).executes(EventCommand::snippetAdd))))
                .then(Commands.literal("treasure").then(Commands.literal("here").executes(EventCommand::treasureHere)))
                .then(Commands.literal("test").requires(s -> KronwerkeConfig.TEST_COMMANDS.get())
                        .then(Commands.literal("bots").then(Commands.argument("count", IntegerArgumentType.integer(1, 60)).executes(c -> {
                            if (!EventMode.on()) return fail(c, "Keine Jagd auf diesem Server (kronwerke/event/event.json fehlt).");
                            int n = EventBots.add(c.getSource().getServer(), c.getSource().getLevel(), c.getSource().getPosition(), IntegerArgumentType.getInteger(c, "count"));
                            return ok(c, n + " Testjäger sind dabei (Jaeger01 und weiter).");
                        })))
                        .then(Commands.literal("clear").executes(c -> ok(c, EventBots.clear(c.getSource().getServer()) + " Testjäger entfernt."))));
    }

    /** /jagd for the players, and /hunt with English words. */
    public static void registerPlayers(CommandDispatcher<CommandSourceStack> d) {
        for (String[] w : new String[][] {{"jagd", "antwort", "tipp", "buch"}, {"hunt", "answer", "hint", "book"}}) {
            d.register(Commands.literal(w[0])
                    .executes(EventCommand::book)
                    .then(Commands.literal(w[3]).executes(EventCommand::book))
                    .then(Commands.literal(w[2]).executes(c -> {
                        EventMode.hint(c.getSource().getPlayerOrException());
                        return 1;
                    }))
                    .then(Commands.literal(w[1]).then(Commands.argument("text", StringArgumentType.greedyString()).executes(c -> {
                        EventMode.answer(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "text"));
                        return 1;
                    }))));
        }
    }

    private static int book(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        if (!EventMode.on() || EventMode.stopped()) {
            c.getSource().sendFailure(de.kronwerke.core.Text.t("event.none", "Gerade läuft keine Jagd."));
            return 0;
        }
        EventMode.openBook(p);
        return 1;
    }

    private interface Step {
        String run();
    }

    /** Runs a step on a server with a hunt; the step returns why it did not, or null. */
    private static int run(CommandContext<CommandSourceStack> c, Step step, String done) {
        if (!EventMode.on()) return fail(c, "Keine Jagd auf diesem Server: kronwerke/event/event.json fehlt.");
        String why = step.run();
        if (why != null) return fail(c, why);
        return ok(c, done);
    }

    private static int ok(CommandContext<CommandSourceStack> c, String msg) {
        c.getSource().sendSuccess(() -> Component.literal(msg).withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int fail(CommandContext<CommandSourceStack> c, String msg) {
        c.getSource().sendFailure(Component.literal(msg));
        return 0;
    }

    private static void line(CommandContext<CommandSourceStack> c, String msg) {
        c.getSource().sendSuccess(() -> Component.literal(msg), false);
    }

    private static int status(CommandContext<CommandSourceStack> c) {
        if (!EventMode.on()) return fail(c, "Keine Jagd auf diesem Server: kronwerke/event/event.json fehlt.");
        Hunt h = EventMode.hunt();
        int online = 0, pool = 0, solo = 0, together = 0, travel = 0, finale = 0, delivered = 0;
        for (Runner r : h.runners()) {
            if (!r.online()) continue;
            online++;
            switch (h.state(r)) {
                case FREE -> pool++;
                case SOLO -> solo++;
                case TOGETHER -> together++;
                case TRAVEL, WAIT -> travel++;
                case FINALE -> finale++;
                case DELIVERED -> delivered++;
                default -> {
                }
            }
        }
        int busy = 0;
        for (Hunt.Place p : h.places()) if (p.meeting() != null) busy++;
        line(c, String.format(Locale.ROOT, "Jagd: %s, Minute %d von %d (Finale ab %d). %d Spieler dabei.", EventMode.phaseName(), EventMode.clock() / 60_000,
                h.rules().minutes(), h.rules().finaleAt(), online));
        line(c, String.format(Locale.ROOT, "Unterwegs %d, an der Station zusammen %d, frei %d, kleine Aufgabe %d, Finale %d, beim Schatz %d.", travel, together, pool, solo,
                finale, delivered));
        line(c, String.format(Locale.ROOT, "Stationen: %d von %d geplanten, davon belegt %d. Treffen bisher: %d. Schnipsel: %d.", h.places().size(), h.rules().planned(), busy,
                h.meetingsSoFar(), h.data().spots().size()));
        if (!h.data().problems().isEmpty()) line(c, "Probleme in den Dateien: " + String.join("; ", h.data().problems()));
        line(c, EventBench.running() ? "Messung: " + EventBench.file() : "Messung: aus");
        return 1;
    }

    private static int players(CommandContext<CommandSourceStack> c) {
        if (!EventMode.on()) return fail(c, "Keine Jagd auf diesem Server.");
        Hunt h = EventMode.hunt();
        for (Runner r : h.runners()) {
            StringBuilder b = new StringBuilder(r.name).append(": ").append(h.state(r).name().toLowerCase(Locale.ROOT));
            if (r.meeting() != null) {
                b.append(" an ").append(r.meeting().place().def.id()).append(" mit ");
                List<Runner> ps = h.partners(r);
                for (int i = 0; i < ps.size(); i++) b.append(i > 0 ? ", " : "").append(ps.get(i).name);
            }
            if (r.solo() != null) b.append(" (").append(r.solo().id()).append(String.format(Locale.ROOT, " bei %.0f %.0f %.0f)", r.solo().pos().x(), r.solo().pos().y(), r.solo().pos().z()));
            b.append(String.format(Locale.ROOT, ", %d Kontakte, %d Stationen", r.contacts(), r.solved() + r.helped()));
            if (r.helped() > 0) b.append(" (").append(r.helped()).append(" mit Lösung)");
            line(c, b.toString());
        }
        return 1;
    }

    private static int never(CommandContext<CommandSourceStack> c, boolean on) {
        if (!EventMode.on()) return fail(c, "Keine Jagd auf diesem Server.");
        String a = StringArgumentType.getString(c, "a"), b = StringArgumentType.getString(c, "b");
        boolean changed = EventMode.hunt().never(a, b, on);
        EventMode.save();
        return ok(c, on ? (changed ? a + " und " + b + " werden nie zusammen geschickt." : "Stand schon so.")
                : (changed ? a + " und " + b + " dürfen wieder zusammen." : "Stand nicht auf der Liste."));
    }

    private static int neverList(CommandContext<CommandSourceStack> c) {
        if (!EventMode.on()) return fail(c, "Keine Jagd auf diesem Server.");
        line(c, EventMode.hunt().neverPairs().isEmpty() ? "Niemand ist auseinander zu halten." : "Nie zusammen: " + String.join(", ", EventMode.hunt().neverPairs()));
        return 1;
    }

    private static int reload(CommandContext<CommandSourceStack> c) {
        List<String> problems = EventMode.reload();
        if (!EventMode.on()) return fail(c, "Keine Jagd auf diesem Server: kronwerke/event/event.json fehlt.");
        EventData d = EventMode.hunt().data();
        ok(c, "Gelesen: " + d.stations().size() + " von " + d.rules().planned() + " geplanten Stationen, " + d.spots().size() + " Schnipsel" + (d.treasure().pos() == null ? ", kein Schatz" : ", der Schatz")
                + (problems.isEmpty() ? "." : ", " + problems.size() + " Probleme:"));
        for (String p : problems) line(c, "  " + p);
        return 1;
    }

    // ---- placing things where the admin stands ----

    private static JsonObject here(CommandSourceStack s) {
        return new EventData.Pos(s.getLevel().dimension().location().toString(), Math.floor(s.getPosition().x) + 0.5, Math.floor(s.getPosition().y),
                Math.floor(s.getPosition().z) + 0.5).json();
    }

    private static JsonObject text(String de, String en) {
        JsonObject o = new JsonObject();
        o.addProperty("de", de);
        o.addProperty("en", en);
        return o;
    }

    private static int stationAdd(CommandContext<CommandSourceStack> c) {
        String id = StringArgumentType.getString(c, "id").toLowerCase(Locale.ROOT);
        if (!id.matches("[a-z0-9_]+")) return fail(c, "Der Name einer Station hat kleine Buchstaben, Ziffern und _.");
        Path file = EventMode.DIR.resolve("stations").resolve(id + ".json");
        try {
            JsonObject o;
            boolean existed = Files.isRegularFile(file);
            if (existed) {
                o = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            } else {
                // a station to fill in: everything a riddle needs is there, with words that say what goes where
                o = new JsonObject();
                o.add("name", text(id, id));
                JsonArray clues = new JsonArray();
                clues.add(text("Hier steht das Ortsrätsel, das zu dieser Station führt.", "The place riddle that leads here."));
                o.add("clues", clues);
                JsonArray riddles = new JsonArray();
                JsonObject r = new JsonObject();
                JsonArray pieces = new JsonArray();
                pieces.add(text("Was der erste Spieler sieht.", "What the first player sees."));
                pieces.add(text("Was der zweite Spieler sieht.", "What the second player sees."));
                r.add("pieces", pieces);
                JsonArray answers = new JsonArray();
                answers.add("antwort");
                r.add("answers", answers);
                r.add("hint", text("Ein Tipp.", "A hint."));
                r.add("solution", text("Die Lösung.", "The solution."));
                riddles.add(r);
                o.add("riddles", riddles);
            }
            o.add("pos", here(c.getSource()));
            Files.createDirectories(file.getParent());
            Files.writeString(file, new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(o), StandardCharsets.UTF_8);
            EventMode.reload();
            return ok(c, (existed ? "Station " + id + " steht jetzt hier." : "Station " + id + " angelegt: ") + (existed ? "" : "kronwerke/event/stations/" + id + ".json ausfüllen, dann /kw event reload."));
        } catch (Exception e) {
            return fail(c, "Konnte die Station nicht schreiben: " + e.getMessage());
        }
    }

    private static int snippetAdd(CommandContext<CommandSourceStack> c) {
        String id = StringArgumentType.getString(c, "id");
        Path file = EventMode.DIR.resolve("snippets.json");
        try {
            JsonObject o = Files.isRegularFile(file) ? JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject() : new JsonObject();
            JsonArray spots = o.get("spots") instanceof JsonArray a ? a : new JsonArray();
            JsonArray kept = new JsonArray();
            for (var e : spots) if (!(e.isJsonObject() && e.getAsJsonObject().has("id") && e.getAsJsonObject().get("id").getAsString().equals(id))) kept.add(e);
            JsonObject s = new JsonObject();
            s.addProperty("id", id);
            s.add("pos", here(c.getSource()));
            s.add("text", text("Ein Schnipsel, das hier versteckt liegt.", "A snippet hidden here."));
            kept.add(s);
            o.add("spots", kept);
            Files.createDirectories(file.getParent());
            Files.writeString(file, new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(o), StandardCharsets.UTF_8);
            EventMode.reload();
            return ok(c, "Schnipsel " + id + " liegt hier. Den Text in kronwerke/event/snippets.json schreiben, dann /kw event reload.");
        } catch (Exception e) {
            return fail(c, "Konnte den Schnipsel nicht schreiben: " + e.getMessage());
        }
    }

    private static int treasureHere(CommandContext<CommandSourceStack> c) {
        Path file = EventMode.DIR.resolve("treasure.json");
        try {
            JsonObject o = Files.isRegularFile(file) ? JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject() : new JsonObject();
            o.add("pos", here(c.getSource()));
            Files.createDirectories(file.getParent());
            Files.writeString(file, new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(o), StandardCharsets.UTF_8);
            EventMode.reload();
            return ok(c, "Der Schatz liegt jetzt hier.");
        } catch (Exception e) {
            return fail(c, "Konnte den Schatz nicht schreiben: " + e.getMessage());
        }
    }
}
