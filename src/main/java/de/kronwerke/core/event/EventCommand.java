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
                                "Gepaart."))
                                // at a station of one's choice: how a station is tried out with a friend
                                .then(Commands.argument("station", StringArgumentType.word()).executes(c -> run(c, () ->
                                        EventMode.hunt().force(StringArgumentType.getString(c, "a"), StringArgumentType.getString(c, "b"),
                                                StringArgumentType.getString(c, "station"), EventMode.clock()), "Gepaart, an der gewünschten Station."))))))
                .then(Commands.literal("solve").then(Commands.argument("who", StringArgumentType.word())
                        .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(EventMode.atRiddles(), b))
                        .executes(c -> run(c, () -> EventMode.solveNow(StringArgumentType.getString(c, "who")), "Gilt als gelöst, die Tür geht auf."))))
                .then(Commands.literal("never")
                        .executes(EventCommand::neverList)
                        .then(Commands.argument("a", StringArgumentType.word()).then(Commands.argument("b", StringArgumentType.word())
                                .executes(c -> never(c, true))
                                .then(Commands.literal("off").executes(c -> never(c, false))))))
                .then(Commands.literal("station")
                        .then(Commands.literal("add").then(Commands.argument("id", StringArgumentType.word()).executes(EventCommand::stationAdd)))
                        .then(Commands.literal("origin").then(Commands.argument("id", StringArgumentType.word()).executes(c -> EventSetup.stationOrigin(c))))
                        .then(Commands.literal("car").then(Commands.argument("id", StringArgumentType.word()).executes(c -> EventSetup.stationCar(c))))
                        .then(Commands.literal("door").then(Commands.argument("id", StringArgumentType.word()).executes(c -> EventSetup.stationDoor(c, false))
                                .then(Commands.literal("clear").executes(c -> EventSetup.stationDoor(c, true)))))
                        .then(Commands.literal("anchor").then(Commands.argument("id", StringArgumentType.word()).then(Commands.argument("name", StringArgumentType.word())
                                .executes(c -> EventSetup.stationAnchor(c)))))
                        .then(Commands.literal("check").then(Commands.argument("id", StringArgumentType.word()).executes(c -> EventSetup.stationCheck(c))))
                        .then(Commands.literal("prove").then(Commands.argument("id", StringArgumentType.word()).executes(c -> EventProof.run(c))))
                        .then(Commands.literal("compare").then(Commands.argument("id", StringArgumentType.word()).executes(c -> EventSurvey.run(c, false))))
                        .then(Commands.literal("reach").then(Commands.argument("id", StringArgumentType.word()).executes(c -> EventSurvey.run(c, true))))
                        .then(Commands.literal("walls").then(Commands.argument("id", StringArgumentType.word()).executes(c -> EventSetup.stationWalls(c))))
                        .then(Commands.literal("place").then(Commands.argument("id", StringArgumentType.word()).executes(c -> EventSetup.stationPlace(c))))
                        .then(Commands.literal("build").then(Commands.argument("id", StringArgumentType.word()).executes(c -> EventSetup.stationBuild(c)))))
                .then(Commands.literal("lobby")
                        .then(Commands.literal("here").executes(c -> EventSetup.lobbyHere(c)))
                        .then(Commands.literal("place").executes(c -> EventSetup.lobbyPlace(c)))
                        .then(Commands.literal("car").executes(c -> EventSetup.lobbyCar(c, false)).then(Commands.literal("clear").executes(c -> EventSetup.lobbyCar(c, true))))
                        .then(Commands.literal("door").executes(c -> EventSetup.lobbyDoor(c, false)).then(Commands.literal("clear").executes(c -> EventSetup.lobbyDoor(c, true)))))
                .then(Commands.literal("car")
                        .then(Commands.literal("add").executes(c -> EventSetup.carAdd(c)))
                        .then(Commands.literal("list").executes(c -> EventSetup.carList(c)))
                        .then(Commands.literal("place").then(Commands.argument("count", IntegerArgumentType.integer(1, 60))
                                .executes(c -> EventSetup.carPlace(c, IntegerArgumentType.getInteger(c, "count"), null))
                                .then(Commands.argument("template", net.minecraft.commands.arguments.ResourceLocationArgument.id())
                                        .executes(c -> EventSetup.carPlace(c, IntegerArgumentType.getInteger(c, "count"),
                                                net.minecraft.commands.arguments.ResourceLocationArgument.getId(c, "template").toString())))))
                        .then(Commands.literal("remove").then(Commands.argument("n", IntegerArgumentType.integer(1, 200)).executes(c -> EventSetup.carRemove(c)))))
                .then(Commands.literal("scenery")
                        .then(Commands.literal("list").executes(c -> EventSetup.sceneryList(c)))
                        .then(Commands.literal("refresh").executes(c -> EventSetup.sceneryRefresh(c)))
                        .then(Commands.literal("capture").then(Commands.argument("id", StringArgumentType.word())
                                .executes(c -> EventSetup.sceneryCapture(c, 96, 48, 32, 8))
                                .then(Commands.argument("length", IntegerArgumentType.integer(16, 192)).then(Commands.argument("width", IntegerArgumentType.integer(12, 96))
                                        .then(Commands.argument("height", IntegerArgumentType.integer(4, 96)).then(Commands.argument("depth", IntegerArgumentType.integer(0, 48))
                                                .executes(c -> EventSetup.sceneryCapture(c, IntegerArgumentType.getInteger(c, "length"), IntegerArgumentType.getInteger(c, "width"),
                                                        IntegerArgumentType.getInteger(c, "height"), IntegerArgumentType.getInteger(c, "depth"))))))))))
                .then(Commands.literal("tp").then(Commands.argument("where", StringArgumentType.word()).executes(c -> EventSetup.tp(c))))
                .then(Commands.literal("treasure").then(Commands.literal("here").executes(EventCommand::treasureHere)))
                // two people at a station, without the evening: also those who run it (exclude) and in creative
                .then(Commands.literal("try")
                        .then(Commands.literal("stop").executes(EventTry::stop))
                        .then(Commands.argument("station", StringArgumentType.word())
                                .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(EventMode.on() ? EventMode.hunt().data().stations().stream().map(x -> x.id()).toList() : List.of(), b))
                                .then(Commands.argument("player", net.minecraft.commands.arguments.EntityArgument.player())
                                        .executes(c -> EventTry.start(c, StringArgumentType.getString(c, "station"), c.getSource().getPlayerOrException(),
                                                net.minecraft.commands.arguments.EntityArgument.getPlayer(c, "player")))
                                        .then(Commands.argument("other", net.minecraft.commands.arguments.EntityArgument.player())
                                                .executes(c -> EventTry.start(c, StringArgumentType.getString(c, "station"), net.minecraft.commands.arguments.EntityArgument.getPlayer(c, "player"),
                                                        net.minecraft.commands.arguments.EntityArgument.getPlayer(c, "other")))))))
                .then(Commands.literal("test").requires(s -> KronwerkeConfig.TEST_COMMANDS.get() || de.kronwerke.core.link.Role.standalone())
                        .then(Commands.literal("run").then(Commands.argument("stations", StringArgumentType.word())
                                .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(List.of("all", "result", "stop"), b))
                                .executes(c -> EventTour.run(c, StringArgumentType.getString(c, "stations"), ""))
                                .then(Commands.argument("variant", StringArgumentType.word())
                                        .suggests((c, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(List.of("every", "1"), b))
                                        .executes(c -> EventTour.run(c, StringArgumentType.getString(c, "stations"), StringArgumentType.getString(c, "variant"))))))
                        .then(Commands.literal("bots").then(Commands.argument("count", IntegerArgumentType.integer(1, 60)).executes(c -> {
                            if (!EventMode.on()) return fail(c, "Keine Jagd auf diesem Server (kronwerke/event/event.json fehlt).");
                            int n = EventBots.add(c.getSource().getServer(), c.getSource().getLevel(), c.getSource().getPosition(), IntegerArgumentType.getInteger(c, "count"));
                            return ok(c, n + " Testjäger sind dabei (Jaeger01 und weiter).");
                        })))
                        .then(Commands.literal("clear").executes(c -> ok(c, EventBots.clear(c.getSource().getServer()) + " Testjäger entfernt."))));
    }

    /** /jagd for the players, and /hunt with English words. */
    public static void registerPlayers(CommandDispatcher<CommandSourceStack> d) {
        for (String[] w : new String[][] {{"jagd", "antwort", "tipp", "buch", "fertig", "weiter"}, {"hunt", "answer", "hint", "book", "done", "skip"}}) {
            d.register(Commands.literal(w[0])
                    .executes(EventCommand::book)
                    .then(Commands.literal(w[3]).executes(EventCommand::book))
                    .then(Commands.literal(w[4]).executes(c -> {
                        EventMode.check(c.getSource().getPlayerOrException());
                        return 1;
                    }))
                    .then(Commands.literal(w[5]).executes(c -> {
                        EventMode.skip(c.getSource().getPlayerOrException());
                        return 1;
                    }))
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
        int[] w = EventMode.where();
        int online = w[0] + w[1] + w[2] + w[3];
        line(c, String.format(Locale.ROOT, "Jagd: %s, Minute %d von %d (Finale ab %d). %d Spieler dabei.", EventMode.phaseName(), EventMode.clock() / 60_000,
                h.rules().minutes(), h.rules().finaleAt(), online));
        line(c, String.format(Locale.ROOT, "In der Lobby %d, in einer Station %d, im Zug %d, an einer offenen Zugtür %d.", w[0], w[1], w[2], w[3]));
        // who is where: every station that is busy, every train
        for (Hunt.Place p : h.places()) {
            Hunt.Meeting m = p.meeting();
            List<String> here = new java.util.ArrayList<>();
            for (Runner r : h.runners()) if (r.online() && r.at() == p) here.add(r.name + (m != null && m.members().contains(r) ? "" : " (steigt ein)"));
            if (m == null && here.isEmpty()) continue;
            StringBuilder b = new StringBuilder("  Station ").append(p.def.id()).append(": ");
            if (m != null) {
                b.append(m.together() ? String.format(Locale.ROOT, "Rätsel seit %d s (%s)", (EventMode.clock() - m.togetherSince()) / 1000, m.riddle().type().name().toLowerCase(Locale.ROOT))
                        : "wartet auf " + names(m.members().stream().filter(r -> !m.arrived(r.id)).toList()));
                b.append(", Gruppe ").append(names(m.members()));
            }
            if (!here.isEmpty()) b.append(m != null ? "; " : "").append("da: ").append(String.join(", ", here));
            line(c, b.toString());
        }
        for (Hunt.Ride ride : h.rides()) {
            StringBuilder b = new StringBuilder("  Zug ").append(ride.number).append(ride.boarding() ? " wartet in " + ride.fromId() : " fährt, Wagen " + (ride.car() < 0 ? "keiner" : String.valueOf(ride.car() + 1))).append(": ");
            List<Runner> ms = ride.members();
            for (int i = 0; i < ms.size(); i++) {
                Runner r = ms.get(i);
                b.append(i > 0 ? ", " : "").append(r.name);
                if (ride.boarding()) continue;
                b.append(String.format(Locale.ROOT, " %d s", (EventMode.clock() - r.rideSince()) / 1000));
                b.append(r.meeting() == null ? " (sucht Partner)" : " (nach " + r.meeting().place().def.id() + ")");
            }
            line(c, b.toString());
        }
        int busy = 0;
        for (Hunt.Place p : h.places()) if (p.meeting() != null) busy++;
        line(c, String.format(Locale.ROOT, "Stationen: %d von %d geplanten, davon belegt %d. Wagen: %d. Treffen bisher: %d, Fahrten: %d. Landschaften: %d. Sprachchat: %s.",
                h.places().size(), h.rules().planned(), busy, h.data().trains().cars().size(), h.meetingsSoFar(), h.ridesSoFar(), EventMode.sceneries().size(),
                EventVoice.there() ? (h.rules().voice() ? "Gruppen an" : "aus (event.json)") : "nicht da"));
        if (!h.data().problems().isEmpty()) line(c, "Probleme in den Dateien: " + String.join("; ", h.data().problems()));
        line(c, EventBench.running() ? "Messung: " + EventBench.file() : "Messung: aus");
        return 1;
    }

    private static String names(List<Runner> rs) {
        StringBuilder b = new StringBuilder();
        for (Runner r : rs) b.append(b.length() > 0 ? ", " : "").append(r.name);
        return b.toString();
    }

    private static int players(CommandContext<CommandSourceStack> c) {
        if (!EventMode.on()) return fail(c, "Keine Jagd auf diesem Server.");
        Hunt h = EventMode.hunt();
        for (Runner r : h.runners()) {
            StringBuilder b = new StringBuilder(r.name).append(": ").append(h.state(r).name().toLowerCase(Locale.ROOT));
            if (r.at() != null) b.append(" in ").append(r.at().def.id());
            if (r.ride() != null) b.append(" Zug ").append(r.ride().number);
            if (r.meeting() != null) {
                b.append(", nach ").append(r.meeting().place().def.id()).append(" mit ");
                List<Runner> ps = h.partners(r);
                for (int i = 0; i < ps.size(); i++) b.append(i > 0 ? ", " : "").append(ps.get(i).name);
            }
            b.append(String.format(Locale.ROOT, ", %d Kontakte, %d Stationen, %d Fahrten", r.contacts(), r.solved() + r.helped(), r.rides().size()));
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
        ok(c, "Gelesen: " + d.stations().size() + " von " + d.rules().planned() + " geplanten Stationen, " + d.trains().cars().size() + " Reisewagen" + (d.treasure().pos() == null ? ", kein Schatz" : ", der Schatz")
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
                JsonArray riddles = new JsonArray();
                JsonObject r = new JsonObject();
                r.addProperty("type", "answer");
                r.addProperty("code", 4);
                JsonArray pieces = new JsonArray();
                pieces.add(text("Die ersten zwei Ziffern: {c1}{c2}", "The first two digits: {c1}{c2}"));
                pieces.add(text("Die letzten zwei Ziffern: {c3}{c4}", "The last two digits: {c3}{c4}"));
                r.add("pieces", pieces);
                JsonArray answers = new JsonArray();
                answers.add("{code}");
                r.add("answers", answers);
                r.add("hint", text("Ein Tipp.", "A hint."));
                r.add("solution", text("{code}", "{code}"));
                riddles.add(r);
                o.add("riddles", riddles);
            }
            o.add("pos", here(c.getSource()));
            Files.createDirectories(file.getParent());
            Files.writeString(file, new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(o), StandardCharsets.UTF_8);
            EventMode.reload();
            return ok(c, (existed ? "Station " + id + ": der Ausstiegspunkt ist jetzt hier." : "Station " + id + " angelegt, Ausstiegspunkt hier. Weiter: /kw event station car|door|origin|anchor "
                    + id + ", Rätsel in kronwerke/event/stations/" + id + ".json, dann /kw event station check " + id + "."));
        } catch (Exception e) {
            return fail(c, "Konnte die Station nicht schreiben: " + e.getMessage());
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
