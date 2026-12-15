package de.kronwerke.core.event;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import de.kronwerke.core.event.logic.EventData;
import de.kronwerke.core.event.logic.EventData.Car;
import de.kronwerke.core.event.logic.Hunt;
import de.kronwerke.core.event.logic.Hunt.Runner;
import de.kronwerke.core.event.logic.PlayMap;
import de.kronwerke.core.event.logic.Sight;
import de.kronwerke.core.event.logic.Walk;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.contents.KeybindContents;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.TargetBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * What a text player of the hunt's test (event/EventPlay) perceives, as plain German text:
 * the corner of the screen and the book as the game draws them from the server's view of the
 * player (EventMode.view, the same the client gets), the boss bar, where they stand, the map
 * from above and the things in sight. Only what a player could see on the screen: the eye
 * sees through glass and air, not through walls, and a container shows its contents only once
 * it is opened.
 */
final class PlayView {
    private PlayView() {
    }

    // ---- German text from components ----

    private static final Map<String, String> DE = german();
    private static final Pattern FORMAT = Pattern.compile("%(?:(\\d+)\\$)?([A-Za-z%])");

    private static Map<String, String> german() {
        Map<String, String> out = new HashMap<>();
        try (InputStream in = PlayView.class.getResourceAsStream("/assets/kronwerke/lang/de_de.json")) {
            if (in == null) return out;
            JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (var e : o.entrySet()) if (e.getValue().isJsonPrimitive()) out.put(e.getKey(), e.getValue().getAsString());
        } catch (Exception e) {
            de.kronwerke.core.KronwerkeCore.LOGGER.warn("event: the German texts do not read: {}", e.toString());
        }
        return out;
    }

    /**
     * A text as a German game shows it: Core's own words from its German file (the server's
     * language is English), everything else in the server's language. A clickable command is
     * followed by the action of /kw play that does the same.
     */
    static String de(Component c) {
        StringBuilder b = new StringBuilder();
        append(c, b);
        return b.toString();
    }

    private static void append(Component c, StringBuilder b) {
        ComponentContents k = c.getContents();
        if (k instanceof TranslatableContents t) b.append(translate(t));
        else if (k instanceof KeybindContents kb) b.append(kb.getName().equals("key.kronwerke.journal") ? "[book]" : "[" + kb.getName() + "]");
        else if (k instanceof PlainTextContents p) b.append(p.text());
        else b.append(Component.empty().append(c.plainCopy()).getString());
        for (Component s : c.getSiblings()) append(s, b);
        ClickEvent ce = c.getStyle().getClickEvent();
        if (ce != null && (ce.getAction() == ClickEvent.Action.RUN_COMMAND || ce.getAction() == ClickEvent.Action.SUGGEST_COMMAND)) {
            String cmd = ce.getValue().toLowerCase(Locale.ROOT);
            if (cmd.startsWith("/jagd tipp") || cmd.startsWith("/hunt hint")) b.append(" (Aktion: hint)");
            else if (cmd.startsWith("/jagd weiter") || cmd.startsWith("/hunt skip")) b.append(" (Aktion: skip)");
            else if (cmd.startsWith("/jagd antwort") || cmd.startsWith("/hunt answer")) b.append(" (Aktion: answer <text>)");
            else if (cmd.startsWith("/jagd") || cmd.startsWith("/hunt")) b.append(" (Aktion: book)");
        }
    }

    private static String translate(TranslatableContents t) {
        String key = t.getKey();
        String fmt = DE.get(key);
        if (fmt == null) fmt = key.startsWith("kronwerke.") && t.getFallback() != null ? t.getFallback() : Language.getInstance().getOrDefault(key, t.getFallback() == null ? key : t.getFallback());
        Object[] args = t.getArgs();
        StringBuilder b = new StringBuilder();
        Matcher m = FORMAT.matcher(fmt);
        int at = 0, next = 0;
        while (m.find()) {
            b.append(fmt, at, m.start());
            at = m.end();
            if (m.group(2).equals("%")) {
                b.append('%');
                continue;
            }
            int i = m.group(1) != null ? Integer.parseInt(m.group(1)) - 1 : next++;
            if (i >= 0 && i < args.length) b.append(args[i] instanceof Component ac ? de(ac) : String.valueOf(args[i]));
        }
        b.append(fmt.substring(at));
        return b.toString();
    }

    private static String t(String key, String fallback, Object... args) {
        return de(de.kronwerke.core.Text.t(key, fallback, args));
    }

    // ---- the corner of the screen and the book, from the view the client gets ----

    private static String str(JsonObject v, String k) {
        return v.has(k) && v.get(k).isJsonPrimitive() ? v.get(k).getAsString() : "";
    }

    private static long num(JsonObject v, String k) {
        return v.has(k) && v.get(k).isJsonPrimitive() && v.getAsJsonPrimitive(k).isNumber() ? v.get(k).getAsLong() : -1;
    }

    private static boolean bool(JsonObject v, String k) {
        return v.has(k) && v.get(k).isJsonPrimitive() && v.get(k).getAsBoolean();
    }

    private static List<String> list(JsonObject v, String k) {
        List<String> out = new ArrayList<>();
        if (v.get(k) instanceof JsonArray a) for (JsonElement e : a) out.add(e.getAsString());
        return out;
    }

    private static String clock(long s) {
        return (s / 60) + ":" + String.format(Locale.ROOT, "%02d", s % 60);
    }

    /** The corner of the screen (HuntHud) as lines: the status first. */
    static List<String> hud(JsonObject v) {
        List<String> lines = new ArrayList<>();
        if (!bool(v, "on")) return lines;
        String state = str(v, "state"), phase = str(v, "phase"), station = str(v, "station");
        List<String> partners = list(v, "partners");
        String status;
        boolean showPartners = false;
        List<String> extra = new ArrayList<>();
        switch (phase.equals("pause") || phase.equals("done") || phase.equals("arrive") ? phase : state) {
            case "pause" -> status = t("event.hud.pause", "Kurze Pause");
            case "done" -> status = t("event.hud.open", "Der Schatz ist offen!");
            case "board" -> {
                status = t("event.hud.board", "Steig in den Zug");
                long in = num(v, "board_in");
                if (in > 0) extra.add(t("event.hud.board_in", "Abfahrt spätestens in %s", clock(in)));
                if (!station.isEmpty()) extra.add(t("event.hud.next", "Nächster Halt: %s", station));
                showPartners = true;
            }
            case "ride" -> {
                status = str(v, "phase").equals("finale") ? t("event.hud.ride_finale", "Im Zug zur Lobby")
                        : partners.isEmpty() ? t("event.hud.ride_looking", "Im Zug. Ich suche dir einen Partner") : t("event.hud.ride", "Im Zug");
                if (!station.isEmpty()) extra.add(t("event.hud.next", "Nächster Halt: %s", station));
                showPartners = true;
            }
            case "wait" -> {
                status = t("event.hud.wait", "Angekommen, dein Partner kommt gleich");
                showPartners = true;
            }
            case "together" -> {
                status = str(v, "goal").isEmpty() ? t("event.hud.together", "Löst das Rätsel zusammen") : str(v, "goal");
                if (num(v, "right_of") > 0) extra.add(t("event.hud.right", "Geschafft: %s von %s", num(v, "right"), num(v, "right_of")));
                extra.add(de(Component.translatableWithFallback("kronwerke.event.hud.book", "Dein Teil steht im Buch (Taste %s)", Component.keybind("key.kronwerke.journal"))));
                long hint = num(v, "hint_in");
                if (v.has("hint")) extra.add(t("event.hud.hint_taken", "Der Tipp steht im Buch"));
                else if (bool(v, "hint_ready")) extra.add(t("event.hud.hint_ready", "Ein Tipp liegt bereit") + " (hint)");
                else if (hint > 0) extra.add(t("event.hud.hint_in", "Tipp in %s", clock(hint)));
                if (num(v, "skip_in") == 0) extra.add(t("event.hud.skip", "Hängt ihr fest? Im Buch: Weiterfahren"));
                showPartners = true;
            }
            case "free" -> status = t("event.hud.free", "Ich suche dir einen Partner");
            case "finale" -> {
                status = t("event.hud.finale", "Bring dein Stück zum Schatz");
                if (!str(v, "word").isEmpty()) extra.add(t("event.hud.word", "Dein Stück: %s", str(v, "word")));
                extra.add(t("event.hud.missing", "Es fehlen noch %s", num(v, "missing")));
            }
            case "delivered" -> {
                status = t("event.hud.delivered", "Dein Stück ist beim Schatz");
                extra.add(t("event.hud.missing", "Es fehlen noch %s", num(v, "missing")));
            }
            case "arrive" -> status = t("event.hud.arrive", "Gleich geht es los");
            default -> status = "";
        }
        lines.add(status);
        lines.addAll(extra);
        if (showPartners && !partners.isEmpty()) {
            List<String> there = list(v, "there");
            StringBuilder b = new StringBuilder("Partner: ");
            for (int i = 0; i < partners.size(); i++) b.append(i > 0 ? ", " : "").append(partners.get(i)).append(there.contains(partners.get(i)) ? " (" + t("event.hud.there", "ist da") + ")" : "");
            lines.add(b.toString());
        }
        lines.add(t("event.hud.contacts", "Kontakte %s", Math.max(0, num(v, "contacts"))));
        return lines;
    }

    /** The lines of the corner in one line, a full stop between them where none ends them. */
    static String join(List<String> lines) {
        StringBuilder b = new StringBuilder();
        for (String l : lines) {
            if (l.isEmpty()) continue;
            if (b.length() > 0) b.append(".!?:".indexOf(b.charAt(b.length() - 1)) >= 0 ? " " : ". ");
            b.append(l);
        }
        return b.toString();
    }

    /** Both pages of the book (HuntBook) as text. */
    static String book(JsonObject v) {
        if (!bool(v, "on")) return "Gerade läuft keine Jagd, das Buch ist leer.";
        StringBuilder b = new StringBuilder();
        String state = str(v, "state"), phase = str(v, "phase");
        b.append("Buch, linke Seite: ").append(str(v, "title")).append('\n');
        boolean finaleLeft = state.equals("finale") || state.equals("delivered");
        if (bool(v, "open")) {
            b.append(t("event.book.open", "Der Schatz ist offen!")).append(' ').append(str(v, "sentence")).append(' ').append(str(v, "opened")).append('\n');
        } else {
            String s = switch (phase.equals("arrive") ? "arrive" : state) {
                case "board" -> t("event.book.board", "Dein Zug wartet mit offener Tür. Steig ein, er fährt los, sobald ihr alle drin seid.");
                case "ride" -> str(v, "phase").equals("finale") ? t("event.book.ride_finale", "Du sitzt im Zug zur Lobby. Dort bringst du dein Stück zum Schatz.")
                        : list(v, "partners").isEmpty() ? t("event.book.ride_looking", "Du sitzt im Zug. Sobald jemand frei ist, bekommst du einen Partner, wenn es geht jemanden, den du noch nicht kennst.")
                        : t("event.book.ride", "Du sitzt mit deinem Partner im Zug. Er bringt euch zu eurer Station, dort steigt ihr aus.");
                case "wait" -> t("event.book.wait", "Du bist angekommen. Die Tür geht auf, sobald dein Partner da ist.");
                case "together" -> t("event.book.together", "Ihr seid an der Station. Jeder sieht nur seinen Teil des Rätsels: erzählt euch, was ihr habt.");
                case "finale", "delivered" -> t("event.book.finale", "Alle Züge fahren zur Lobby. Bring dein Stück zum Schatz.");
                default -> t("event.book.arrive", "Gleich geht es los. Du bekommst einen Partner, den du noch nicht kennst, und ihr fahrt mit dem Zug zu eurer Station.");
            };
            b.append(s).append('\n');
        }
        List<String> partners = list(v, "partners");
        if (!partners.isEmpty() && !finaleLeft) {
            List<String> there = list(v, "there");
            b.append(partners.size() > 1 ? t("event.book.partners", "Deine Partner") : t("event.book.partner", "Dein Partner")).append(": ");
            for (int i = 0; i < partners.size(); i++) b.append(i > 0 ? ", " : "").append(partners.get(i)).append(there.contains(partners.get(i)) ? " (" + t("event.book.there", "ist da") + ")" : "");
            b.append('\n');
            if (!str(v, "station").isEmpty()) b.append(t("event.book.station", "Station: %s", str(v, "station"))).append('\n');
        }
        List<String> met = list(v, "met");
        b.append(t("event.book.contacts", "Kontakte: %s", met.size()));
        if (!met.isEmpty()) b.append(" (").append(String.join(", ", met)).append(')');
        b.append('\n');
        // the right page
        boolean finale = finaleLeft || bool(v, "open");
        String piece = str(v, "piece");
        boolean together = !finale && state.equals("together") && !piece.isEmpty();
        boolean answerField = together && str(v, "puzzle").equals("answer");
        b.append("Buch, rechte Seite: ").append(finale ? t("event.book.last_piece", "Dein letztes Stück") : t("event.book.your_piece", "Dein Teil des Rätsels")).append('\n');
        if (finale) {
            if (!str(v, "word").isEmpty()) b.append(str(v, "word")).append('\n');
            if (!bool(v, "open")) {
                b.append(state.equals("delivered") ? t("event.book.delivered", "Dein Stück liegt beim Schatz. Es fehlen noch %s.", num(v, "missing"))
                        : t("event.book.bring", "Bring es zum Schatz. Er öffnet sich erst, wenn alle ihr Stück gebracht haben. Es fehlen noch %s.", num(v, "missing"))).append('\n');
                if (!state.equals("delivered") && !str(v, "where").isEmpty()) b.append(str(v, "where")).append('\n');
            }
        } else if (together) {
            String item = str(v, "piece_item");
            if (!item.isEmpty()) b.append(t("event.book.item", "Das hast du dafür bekommen.")).append(' ').append(de(de.kronwerke.core.Text.item(item))).append('\n');
            b.append(piece).append('\n');
            b.append(t("event.book.only_you", "Nur du siehst das. Erzählt euch, was ihr habt.")).append('\n');
            for (String tip : list(v, "hints")) b.append(t("event.book.hint", "Tipp: %s", tip)).append('\n');
            if (bool(v, "hint_ready")) b.append("[").append(t("event.book.hint_button", "Tipp zeigen")).append("] (Aktion: hint)\n");
            else if (num(v, "hint_in") > 0) b.append(t("event.book.hint_in", "Ein Tipp kommt in %s.", clock(num(v, "hint_in")))).append('\n');
            if (!str(v, "wrong").isEmpty()) b.append(t("event.book.wrong", "Zuletzt geraten: %s. Leider nicht.", str(v, "wrong"))).append('\n');
            if (answerField) {
                b.append("Antwortfeld: ja (Aktion: answer <text>)\n");
                if (num(v, "solution_in") > 0) b.append(t("event.book.solution_in", "Die Lösung kommt in %s.", clock(num(v, "solution_in")))).append('\n');
            }
        } else {
            String s = switch (state) {
                case "board", "ride" -> t("event.book.on_way", "Wenn ihr beide an der Station seid, steht hier dein Teil des Rätsels. Dein Partner hat den anderen.");
                case "wait" -> t("event.book.waiting", "Du bist da! Sobald dein Partner ankommt, steht hier dein Teil des Rätsels.");
                default -> phase.equals("arrive") ? t("event.book.rules", "So geht es: An jeder Station trefft ihr euch zu zweit. Jeder sieht nur seinen Teil des Rätsels, also erzählt euch, was ihr habt. Gelöst, geht die Tür zum Zug auf, und jeder fährt zu jemand Neuem. Am Ende bringt jeder sein letztes Stück zum Schatz.") : "";
            };
            if (!s.isEmpty()) b.append(s).append('\n');
            String last = str(v, "last");
            if (!last.isEmpty()) b.append(str(v, "last_kind").equals("solution") ? t("event.book.last_solution", "Die letzte Lösung war: %s", last) : t("event.book.last_solved", "Zuletzt gelöst: %s", last)).append('\n');
        }
        return b.toString().strip();
    }

    // ---- where the player stands ----

    private static final String[] COMPASS = {"Süden", "Südwesten", "Westen", "Nordwesten", "Norden", "Nordosten", "Osten", "Südosten"};

    static String facing(float yaw) {
        return COMPASS[Math.floorMod(Math.round(yaw / 45f), 8)];
    }

    /** "3 rechts, 2 vorne, 1 hoch" from where the player stands and looks. */
    static String rel(ServerPlayer p, double x, double y, double z) {
        double dx = x - p.getX(), dz = z - p.getZ();
        double yaw = Math.toRadians(p.getYRot());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        long fwd = Math.round(dx * fx + dz * fz), right = Math.round(dx * -fz + dz * fx);
        long up = Math.round(y - Math.floor(p.getY() + 0.01));
        List<String> parts = new ArrayList<>();
        if (right != 0) parts.add(Math.abs(right) + (right > 0 ? " rechts" : " links"));
        if (fwd != 0) parts.add(Math.abs(fwd) + (fwd > 0 ? " vorne" : " hinten"));
        if (up != 0) parts.add(Math.abs(up) + (up > 0 ? " hoch" : " tief"));
        return parts.isEmpty() ? "hier" : String.join(", ", parts);
    }

    static String at(int x, int y, int z) {
        return x + " " + y + " " + z;
    }

    /** Where the player is in plain words: Lobby, Zug, Station; with the station's name once the player knows it. */
    static String place(ServerPlayer p, JsonObject v) {
        Hunt hunt = EventMode.hunt();
        Runner r = hunt == null ? null : hunt.runner(p.getUUID().toString());
        if (r == null || !r.online()) return "Welt " + p.level().dimension().location().getPath();
        Hunt.State st = hunt.state(r);
        if (st == Hunt.State.RIDE) return "Zug (fährt)";
        if (r.at() != null) {
            String name = str(v, "station");
            return name.isEmpty() || (st != Hunt.State.WAIT && st != Hunt.State.TOGETHER) ? "Station" : "Station " + name;
        }
        return "Lobby";
    }

    /** The car the player stands in and how many of its doors are open, or "" outside a car. */
    static String car(ServerPlayer p) {
        Hunt hunt = EventMode.hunt();
        if (hunt == null) return "";
        EventData.CarShape shape = hunt.rules().car();
        List<Car> cars = new ArrayList<>(hunt.data().trains().lobbyCars());
        cars.addAll(hunt.data().trains().cars());
        for (EventData.Station s : hunt.data().stations()) if (s.car() != null) cars.add(s.car());
        for (Car c : cars) {
            if (!EventTrains.inside(c, shape, p)) continue;
            int open = 0, all = 0;
            List<Integer> doors = new ArrayList<>(shape.exits());
            doors.add(shape.entry());
            ServerLevel level = EventTrains.level(p.server, c.anchor().dim());
            for (int a : doors) {
                BlockPos d = EventTrains.doorBlock(c, shape, a);
                if (level == null || !level.isLoaded(d)) continue;
                all++;
                BlockState s = level.getBlockState(d);
                if (s.isAir() || (s.hasProperty(BlockStateProperties.OPEN) && s.getValue(BlockStateProperties.OPEN))) open++;
            }
            return open == 0 ? "im Wagen, alle Türen zu" : "im Wagen, " + open + " von " + all + " Türen offen";
        }
        return "";
    }

    // ---- what blocks are ----

    static String name(BlockState s) {
        return de(s.getBlock().getName());
    }

    static String name(ItemStack s) {
        String n = de(s.getHoverName());
        // dyed leather (boots, a cap) looks its colour, which the name does not say
        var dyed = s.get(net.minecraft.core.component.DataComponents.DYED_COLOR);
        if (dyed != null) n += " (" + colour(dyed.rgb()) + ")";
        return s.getCount() > 1 ? n + " x" + s.getCount() : n;
    }

    private static final String[] DYES = {"weiß", "orange", "magenta", "hellblau", "gelb", "hellgrün", "rosa", "grau", "hellgrau", "türkis", "lila", "blau", "braun", "grün",
            "rot", "schwarz"};

    /** The dye colour nearest to a colour, as a player would name it. */
    static String colour(int rgb) {
        int best = 0;
        double bestD = Double.MAX_VALUE;
        for (net.minecraft.world.item.DyeColor d : net.minecraft.world.item.DyeColor.values()) {
            int c = d.getTextureDiffuseColor();
            double dr = ((c >> 16) & 255) - ((rgb >> 16) & 255), dg = ((c >> 8) & 255) - ((rgb >> 8) & 255), db = (c & 255) - (rgb & 255);
            double dist = dr * dr + dg * dg + db * db;
            if (dist < bestD) {
                bestD = dist;
                best = d.getId();
            }
        }
        return DYES[best];
    }

    /** How a block looks to a player now, for telling what a click changed (also a tube's text, which is no block state). */
    static String looks(ServerLevel level, BlockPos pos, ServerPlayer p) {
        BlockState s = level.getBlockState(pos);
        String d = describe(level, pos, s, p, null);
        return d == null ? name(s) : d;
    }

    /** A body fits into the block: air, a carpet, a plate, an open door; lava never. */
    static boolean free(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return false;
        BlockState s = level.getBlockState(pos);
        if (s.getBlock() instanceof DoorBlock || s.getBlock() instanceof FenceGateBlock) return s.getValue(BlockStateProperties.OPEN);
        if (s.getBlock() instanceof TrapDoorBlock) return s.getValue(BlockStateProperties.OPEN) || s.getValue(BlockStateProperties.HALF) == Half.BOTTOM;
        if (s.getFluidState().is(FluidTags.LAVA)) return false;
        if (s.is(net.minecraft.tags.BlockTags.CLIMBABLE)) return true;
        VoxelShape c = s.getCollisionShape(level, pos, CollisionContext.empty());
        return c.isEmpty() || c.max(Direction.Axis.Y) <= 0.5;
    }

    static boolean climb(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockState(pos).is(net.minecraft.tags.BlockTags.CLIMBABLE);
    }

    static boolean water(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.getFluidState(pos).is(FluidTags.WATER);
    }

    /**
     * One can stand on the block: its top between half and full height; not a fence or a wall,
     * which no jump reaches. A block nobody sees (a barrier) is no floor to plan a way on, as
     * a player would not: only stepping on it shows it holds (go).
     */
    static boolean floor(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return false;
        BlockState s = level.getBlockState(pos);
        if (s.getBlock() instanceof DoorBlock || s.getBlock() instanceof FenceGateBlock || s.getRenderShape() == RenderShape.INVISIBLE || s.is(net.minecraft.tags.BlockTags.CLIMBABLE)) return false;
        VoxelShape c = s.getCollisionShape(level, pos, CollisionContext.empty());
        return !c.isEmpty() && c.max(Direction.Axis.Y) >= 0.5 && c.max(Direction.Axis.Y) <= 1.0;
    }

    /** Higher than a jump: a fence, a wall, a closed gate. */
    static boolean tall(ServerLevel level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        if (s.getBlock() instanceof FenceGateBlock) return !s.getValue(BlockStateProperties.OPEN);
        VoxelShape c = s.getCollisionShape(level, pos, CollisionContext.empty());
        return !c.isEmpty() && c.max(Direction.Axis.Y) > 1.0;
    }

    static Walk.Ground ground(ServerLevel level) {
        return ground(level, false);
    }

    /** A closed door or gate a player opens with a click; not the train's, which only the train opens. */
    static boolean opens(BlockState s) {
        if (!s.hasProperty(BlockStateProperties.OPEN) || s.getValue(BlockStateProperties.OPEN)) return false;
        if (s.getBlock() instanceof FenceGateBlock) return true;
        if (!(s.getBlock() instanceof DoorBlock d) || !d.type().canOpenByHand()) return false;
        for (var p : s.getProperties()) if (p.getName().equals("visible")) return false;
        return true;
    }

    /** The same for somebody who opens doors on the way (hands). */
    static Walk.Ground ground(ServerLevel level, boolean hands) {
        return new Walk.Ground() {
            final BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();

            @Override
            public boolean free(int x, int y, int z) {
                return PlayView.free(level, m.set(x, y, z)) || hands && level.isLoaded(m) && opens(level.getBlockState(m));
            }

            @Override
            public boolean floor(int x, int y, int z) {
                return PlayView.floor(level, m.set(x, y, z));
            }

            @Override
            public int drop() {
                return hands ? 24 : 3;
            }

            @Override
            public boolean climb(int x, int y, int z) {
                return PlayView.climb(level, m.set(x, y, z));
            }

            @Override
            public boolean water(int x, int y, int z) {
                return PlayView.water(level, m.set(x, y, z));
            }
        };
    }

    /** What stops the eye: the visible shape of a block (glass, barriers, buttons and signs have none). */
    static Sight.Blocks sight(ServerLevel level) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        return (x, y, z, fx, fy, fz, tx, ty, tz) -> {
            m.set(x, y, z);
            if (!level.isLoaded(m)) return true;
            BlockState s = level.getBlockState(m);
            if (s.isAir() || s.getRenderShape() == RenderShape.INVISIBLE) return false;
            VoxelShape v = s.getVisualShape(level, m, CollisionContext.empty());
            if (v.isEmpty()) return false;
            BlockPos at = m.immutable();
            return v.clip(new Vec3(fx, fy, fz), new Vec3(tx, ty, tz), at) != null;
        };
    }

    /** Whether the player's eye sees the point, aimed at in block x y z. */
    static boolean sees(ServerPlayer p, Sight.Blocks sight, double tx, double ty, double tz, int x, int y, int z) {
        Vec3 eye = p.getEyePosition();
        return Sight.sees(eye.x, eye.y, eye.z, tx, ty, tz, x, y, z, sight);
    }

    /**
     * The point of the block the eye sees, or null: the middle of its shape first, then points
     * near its corners, as an eye sees the edge of an open door past a pane or a button half
     * hidden behind a post.
     */
    static Vec3 seenPoint(ServerPlayer p, Sight.Blocks sight, ServerLevel level, BlockPos pos) {
        VoxelShape shape = level.getBlockState(pos).getShape(level, pos);
        AABB box = shape.isEmpty() ? new AABB(0, 0, 0, 1, 1, 1) : shape.bounds();
        Vec3 c = box.getCenter();
        if (sees(p, sight, pos.getX() + c.x, pos.getY() + c.y, pos.getZ() + c.z, pos.getX(), pos.getY(), pos.getZ())) return c.add(pos.getX(), pos.getY(), pos.getZ());
        for (int k = 0; k < 8; k++) {
            double x = (k & 1) == 0 ? box.minX * 0.8 + c.x * 0.2 : box.maxX * 0.8 + c.x * 0.2;
            double y = (k & 2) == 0 ? box.minY * 0.8 + c.y * 0.2 : box.maxY * 0.8 + c.y * 0.2;
            double z = (k & 4) == 0 ? box.minZ * 0.8 + c.z * 0.2 : box.maxZ * 0.8 + c.z * 0.2;
            if (sees(p, sight, pos.getX() + x, pos.getY() + y, pos.getZ() + z, pos.getX(), pos.getY(), pos.getZ())) return new Vec3(pos.getX() + x, pos.getY() + y, pos.getZ() + z);
        }
        return null;
    }

    private static boolean notable(BlockState s) {
        String id = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        return id.endsWith("_wool") || id.endsWith("_concrete") || id.endsWith("_concrete_powder") || id.endsWith("terracotta") || id.endsWith("_carpet") || id.contains("glass")
                || id.equals("gold_block") || id.equals("iron_block") || id.equals("diamond_block") || id.equals("emerald_block") || id.equals("lapis_block")
                || id.equals("redstone_block") || id.equals("coal_block") || id.equals("amethyst_block") || id.equals("sea_lantern") || id.equals("glowstone")
                || id.equals("hay_block") || id.equals("bookshelf") || id.equals("pumpkin") || id.equals("jack_o_lantern") || id.equals("melon");
    }

    private static boolean door(BlockState s) {
        return s.getBlock() instanceof DoorBlock || s.getBlock() instanceof FenceGateBlock;
    }

    // ---- the map ----

    /** The map from above around the player, north up, with its legend. */
    static String map(ServerPlayer p, int radius) {
        ServerLevel level = p.serverLevel();
        Sight.Blocks sight = sight(level);
        int px = p.getBlockX(), pz = p.getBlockZ(), y0 = (int) Math.floor(p.getY() + 0.01);
        PlayMap map = new PlayMap();
        Hunt hunt = EventMode.hunt();
        Runner me = hunt == null ? null : hunt.runner(p.getUUID().toString());
        java.util.Set<String> partners = new java.util.HashSet<>();
        if (me != null) for (Runner r : hunt.partners(me)) partners.add(r.name);
        Map<Long, Character> people = new HashMap<>();
        for (ServerPlayer o : level.players()) {
            if (o == p || o.isSpectator() || o.isInvisible() || Math.abs(o.getBlockX() - px) > radius || Math.abs(o.getBlockZ() - pz) > radius || Math.abs(o.getY() - p.getY()) > 3) continue;
            Vec3 e = o.getEyePosition();
            if (!sees(p, sight, e.x, e.y, e.z, o.getBlockX(), (int) Math.floor(e.y), o.getBlockZ())) continue;
            char c = partners.contains(o.getGameProfile().getName()) ? PlayMap.PARTNER : PlayMap.PLAYER;
            people.merge(BlockPos.asLong(o.getBlockX() - px, 0, o.getBlockZ() - pz), c, (a, b) -> a == PlayMap.PARTNER ? a : b);
        }
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        String grid = map.render(radius, (dx, dz) -> {
            Character who = people.get(BlockPos.asLong(dx, 0, dz));
            int x = px + dx, z = pz + dz;
            if (!level.isLoaded(m.set(x, y0, z))) return PlayMap.UNSEEN;
            BlockState feet = shown(level, m.set(x, y0, z)), head = shown(level, m.set(x, y0 + 1, z));
            char ch;
            int ty;
            if (door(feet) || door(head)) {
                BlockState d = door(feet) ? feet : head;
                ch = d.getValue(BlockStateProperties.OPEN) ? PlayMap.DOOR_OPEN : PlayMap.DOOR_SHUT;
                ty = door(feet) ? y0 : y0 + 1;
            } else if (!free(level, m.set(x, y0 + 1, z)) && !head.isAir()) {
                ch = notable(head) ? map.letter(name(head), true) : PlayMap.WALL;
                ty = y0 + 1;
            } else if (!free(level, m.set(x, y0, z)) && !feet.isAir()) {
                ch = notable(feet) ? map.letter(name(feet), true) : tall(level, m.set(x, y0, z)) ? PlayMap.FENCE : PlayMap.STEP;
                ty = y0;
            } else {
                ty = -1;
                BlockState below = shown(level, m.set(x, y0 - 1, z));
                if (feet.getFluidState().is(FluidTags.WATER)) ch = PlayMap.WATER;
                else if (feet.is(net.minecraft.tags.BlockTags.CLIMBABLE) || head.is(net.minecraft.tags.BlockTags.CLIMBABLE) || below.is(net.minecraft.tags.BlockTags.CLIMBABLE)) ch = PlayMap.LADDER;
                else if (feet.getBlock() instanceof BasePressurePlateBlock) ch = PlayMap.PLATE;
                else if (feet.getBlock() instanceof CarpetBlock) ch = map.letter(name(feet), false);
                else if (!below.isAir() && floor(level, m.set(x, y0 - 1, z))) ch = notable(below) ? map.letter(name(below), false) : PlayMap.FLOOR;
                else if (below.getFluidState().is(FluidTags.WATER)) ch = PlayMap.WATER;
                else if (!shown(level, m.set(x, y0 - 2, z)).isAir() && floor(level, m.set(x, y0 - 2, z))) ch = PlayMap.LOWER;
                else ch = depth(level, m, x, y0, z);
            }
            boolean seen = ty < 0 ? sees(p, sight, x + 0.5, y0 + 0.05, z + 0.5, x, y0, z) : seenPoint(p, sight, level, new BlockPos(x, ty, z)) != null;
            if (!seen) return PlayMap.UNSEEN;
            return who != null ? who : ch;
        });
        return "Karte (Norden oben, ein Zeichen ein Block, @ bei " + px + " " + pz + "; links x=" + (px - radius) + ", oben z=" + (pz + map.top()) + "):\n" + grid;
    }

    /**
     * What the eye sees straight ahead, as a picture: the player looks along the nearest of the
     * four directions, each column a step to the side, each row a height, each letter the first
     * block seen that way (up to far blocks; glass and panes are looked through). For walls
     * with something on them: lamps, wires of wool, targets with labels, levers.
     */
    static String front(ServerPlayer p, int half, int far) {
        ServerLevel level = p.serverLevel();
        Sight.Blocks sight = sight(level);
        int face = Math.floorMod(Math.round(p.getYRot() / 90f), 4);
        int[][] steps = {{0, 1}, {-1, 0}, {0, -1}, {1, 0}};
        int fx = steps[face][0], fz = steps[face][1], rx = -fz, rz = fx;
        int px = p.getBlockX(), pz = p.getBlockZ(), y0 = (int) Math.floor(p.getY() + 0.01);
        PlayMap map = new PlayMap();
        java.util.Set<Character> used = new java.util.LinkedHashSet<>();
        StringBuilder b = new StringBuilder();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        List<String> rows = new ArrayList<>();
        int top = y0 + 9, bottom = y0 - 3;
        for (int y = top; y >= bottom; y--) {
            StringBuilder row = new StringBuilder();
            for (int r = -half; r <= half; r++) {
                char ch = PlayMap.UNSEEN;
                for (int d = 1; d <= far; d++) {
                    int x = px + fx * d + rx * r, z = pz + fz * d + rz * r;
                    m.set(x, y, z);
                    if (!level.isLoaded(m)) break;
                    BlockState s = shown(level, m);
                    if (s.isAir()) continue;
                    String id = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
                    if (id.contains("glass") && s.getFluidState().isEmpty()) continue;
                    if (seenPoint(p, sight, level, m.immutable()) == null) break;
                    if (s.getFluidState().is(FluidTags.WATER)) ch = PlayMap.WATER;
                    else if (door(s)) ch = s.getValue(BlockStateProperties.OPEN) ? PlayMap.DOOR_OPEN : PlayMap.DOOR_SHUT;
                    else {
                        String what = s.getBlock() instanceof SignBlock ? name(s) : describe(level, m, s, p, null);
                        ch = what != null ? map.letter(what, true) : notable(s) ? map.letter(name(s), true) : PlayMap.WALL;
                    }
                    break;
                }
                row.append(ch);
                if (ch != PlayMap.UNSEEN) used.add(ch);
            }
            int end = row.length();
            while (end > 0 && row.charAt(end - 1) == PlayMap.UNSEEN) end--;
            rows.add(row.substring(0, end));
        }
        int first = 0, last = rows.size() - 1;
        while (first < last && rows.get(first).isEmpty()) first++;
        while (last > first && rows.get(last).isEmpty()) last--;
        b.append("Blick nach ").append(COMPASS[face * 2]).append(" (Spalten von links ").append(at2(px + rx * -half, pz + rz * -half)).append(" bis rechts ")
                .append(at2(px + rx * half, pz + rz * half)).append(", du in der Mitte; oberste Zeile y=").append(top - first).append(", unterste y=").append(top - last)
                .append(", deine Füße y=").append(y0).append("; jedes Zeichen der erste Block, den du dort siehst, bis ").append(far).append(" weit):\n");
        for (int i = first; i <= last; i++) b.append(rows.get(i)).append('\n');
        b.append(map.legend(used).replace("Wand / fester Block in Augenhöhe", "fester Block"));
        return b.toString();
    }

    private static String at2(int x, int z) {
        return "x=" + x + " z=" + z;
    }

    /** Looking down where there is no floor near: how deep the first thing seen is (2 to 9 blocks), water below, or nothing within 9 (the void). */
    private static char depth(ServerLevel level, BlockPos.MutableBlockPos m, int x, int y0, int z) {
        for (int d = 2; d <= 9; d++) {
            BlockState s = shown(level, m.set(x, y0 - d, z));
            if (s.isAir()) continue;
            if (s.getFluidState().is(FluidTags.WATER)) return PlayMap.WATER_DEEP;
            return (char) ('0' + d);
        }
        return PlayMap.DROP;
    }

    /** A block as the eye sees it: an invisible one (a barrier) is air to the eye. */
    private static BlockState shown(ServerLevel level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        return s.getRenderShape() == RenderShape.INVISIBLE && s.getFluidState().isEmpty() ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : s;
    }

    // ---- the things in sight ----

    /** A thing the player sees: what it is (and its state), where, how far. */
    record Thing(String key, String what, String where, double dist) {
        String line() {
            return what + " (" + where + ")";
        }
    }

    /** Everything notable in sight within the radius, the nearest first. */
    static List<Thing> things(ServerPlayer p, int radius, BlockPos openAt) {
        ServerLevel level = p.serverLevel();
        Sight.Blocks sight = sight(level);
        Vec3 eye = p.getEyePosition();
        int y0 = (int) Math.floor(p.getY() + 0.01);
        List<Thing> out = new ArrayList<>();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz > radius * radius) continue;
                for (int y = y0 - 4; y <= y0 + 8; y++) {
                    m.set(p.getBlockX() + dx, y, p.getBlockZ() + dz);
                    if (!level.isLoaded(m)) continue;
                    BlockState s = level.getBlockState(m);
                    if (s.isAir()) continue;
                    String what = describe(level, m, s, p, openAt);
                    if (what == null) continue;
                    BlockPos at = m.immutable();
                    what += marked(level, at, s);
                    Vec3 aim = seenPoint(p, sight, level, at);
                    if (aim == null) continue;
                    out.add(new Thing("b" + at.asLong(), what, rel(p, at.getX() + 0.5, at.getY(), at.getZ() + 0.5) + "; " + at(at.getX(), at.getY(), at.getZ()), eye.distanceTo(aim)));
                }
            }
        }
        Hunt hunt = EventMode.hunt();
        Runner me = hunt == null ? null : hunt.runner(p.getUUID().toString());
        java.util.Set<String> partners = new java.util.HashSet<>();
        if (me != null) for (Runner r : hunt.partners(me)) partners.add(r.name);
        for (Entity e : level.getEntities(p, new AABB(p.blockPosition()).inflate(radius, 6, radius))) {
            String what = describe(e, partners);
            if (what == null) continue;
            Vec3 c = e.getBoundingBox().getCenter();
            if (e instanceof Player) c = e.getEyePosition();
            if (eye.distanceTo(c) > radius + 1) continue;
            if (!sees(p, sight, c.x, c.y, c.z, (int) Math.floor(c.x), (int) Math.floor(c.y), (int) Math.floor(c.z))) continue;
            BlockPos at = e instanceof ItemFrame f ? f.getPos() : e.blockPosition();
            out.add(new Thing("e" + e.getUUID(), what, rel(p, c.x, e instanceof ItemFrame ? at.getY() : e.getY(), c.z) + "; " + at(at.getX(), at.getY(), at.getZ()), eye.distanceTo(c)));
        }
        out.sort(Comparator.comparingDouble(Thing::dist));
        return out;
    }

    private static String onOff(BlockState s, net.minecraft.world.level.block.state.properties.BooleanProperty prop, String on, String off) {
        return s.hasProperty(prop) ? (s.getValue(prop) ? on : off) : "";
    }

    /**
     * The coloured block a button, lever or target is set on or over, as the eye reads it with
     * it ("the button on the red wool"): what the block hangs on, else the block below.
     */
    private static String marked(ServerLevel level, BlockPos pos, BlockState s) {
        var b = s.getBlock();
        if (!(b instanceof ButtonBlock || b instanceof LeverBlock || b instanceof TargetBlock || b instanceof BasePressurePlateBlock || b instanceof RedstoneLampBlock
                || b instanceof net.minecraft.world.level.block.CopperBulbBlock || b instanceof SignBlock)) return "";
        BlockPos on = pos.below();
        String how = ", über ";
        if (b instanceof net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock) {
            how = ", an ";
            var face = s.getValue(BlockStateProperties.ATTACH_FACE);
            Direction d = switch (face) {
                case FLOOR -> Direction.DOWN;
                case CEILING -> Direction.UP;
                default -> s.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite();
            };
            on = pos.relative(d);
        } else if (b instanceof net.minecraft.world.level.block.WallSignBlock) {
            how = ", an ";
            on = pos.relative(s.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite());
        }
        BlockState o = level.getBlockState(on);
        if (notable(o)) return how + name(o);
        if (b instanceof TargetBlock || b instanceof ButtonBlock) {
            // a label under a target on a wall
            BlockState below = level.getBlockState(pos.below());
            if (notable(below)) return ", darunter " + name(below);
        }
        return "";
    }

    /** A notable block in a few words with its state, or null for one that is not notable. */
    private static String describe(ServerLevel level, BlockPos pos, BlockState s, ServerPlayer p, BlockPos openAt) {
        var b = s.getBlock();
        String n = name(s);
        if (b instanceof ButtonBlock) return n + (s.getValue(BlockStateProperties.POWERED) ? ", gedrückt" : "");
        if (b instanceof LeverBlock) return n + (s.getValue(BlockStateProperties.POWERED) ? ", an" : ", aus");
        if (b instanceof BasePressurePlateBlock) {
            boolean down = s.hasProperty(BlockStateProperties.POWERED) ? s.getValue(BlockStateProperties.POWERED)
                    : s.hasProperty(BlockStateProperties.POWER) && s.getValue(BlockStateProperties.POWER) > 0;
            return n + (down ? ", unten" : ", oben");
        }
        if (b instanceof DoorBlock) {
            if (s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) != DoubleBlockHalf.LOWER) return null;
            return n + onOff(s, BlockStateProperties.OPEN, ", offen", ", zu");
        }
        if (b instanceof TrapDoorBlock || b instanceof FenceGateBlock) return n + onOff(s, BlockStateProperties.OPEN, ", offen", ", zu");
        if (b instanceof SignBlock) {
            if (!(level.getBlockEntity(pos) instanceof SignBlockEntity sign)) return n;
            var text = sign.getText(sign.isFacingFrontText(p));
            List<String> lines = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                String l = de(text.getMessage(i, false)).strip();
                if (!l.isEmpty()) lines.add(l);
            }
            return lines.isEmpty() ? n + ", leer" : n + ": \"" + String.join(" / ", lines) + "\"";
        }
        if (b instanceof LecternBlock) {
            if (!(level.getBlockEntity(pos) instanceof LecternBlockEntity l) || !l.hasBook()) return n + ", leer";
            return n + " mit Buch \"" + name(l.getBook()) + "\"";
        }
        var be = level.getBlockEntity(pos);
        if (b instanceof ChestBlock || b instanceof BarrelBlock || b instanceof ShulkerBoxBlock || b instanceof HopperBlock || b instanceof DispenserBlock
                || be instanceof net.minecraft.world.Container) {
            // any box with slots (also a mod's: a present, a crate) shows its contents only once opened
            return n + (pos.equals(openAt) ? ", offen (von dir)" : ", zu");
        }
        if (b instanceof RedstoneLampBlock || b instanceof net.minecraft.world.level.block.CopperBulbBlock) return n + (s.getValue(BlockStateProperties.LIT) ? ", leuchtet" : ", aus");
        if (b instanceof AbstractBannerBlock && be instanceof net.minecraft.world.level.block.entity.BannerBlockEntity banner) return n + banner(banner);
        if (b instanceof AbstractBannerBlock || b instanceof NoteBlock || b instanceof TargetBlock || b instanceof BellBlock) return n;
        if (b instanceof FlowerPotBlock pot && pot.getPotted() != net.minecraft.world.level.block.Blocks.AIR) return n;
        if (s.getBlock() instanceof net.minecraft.world.level.block.LadderBlock) {
            // a ladder once, at its foot, with how high it goes
            if (level.getBlockState(pos.below()).getBlock() instanceof net.minecraft.world.level.block.LadderBlock) return null;
            int top = pos.getY();
            while (top < pos.getY() + 64 && level.getBlockState(new BlockPos(pos.getX(), top + 1, pos.getZ())).getBlock() instanceof net.minecraft.world.level.block.LadderBlock) top++;
            return n + ", " + (top - pos.getY() + 1) + " hoch bis y=" + top;
        }
        // what a player sees at a glance and riddles count or compare: lanterns, candles, heads, pots, the glowing text of a nixie tube
        String path = BuiltInRegistries.BLOCK.getKey(b).getPath();
        if (path.contains("nixie_tube") && be != null) return n + ": " + nixie(level, be);
        if (b instanceof net.minecraft.world.level.block.LanternBlock) return n + (s.getValue(BlockStateProperties.HANGING) ? ", hängt" : "") + (path.contains("soul") ? "" : "");
        if (b instanceof net.minecraft.world.level.block.CandleBlock) return s.getValue(BlockStateProperties.CANDLES) + " " + n + (s.getValue(BlockStateProperties.LIT) ? ", brennt" : ", aus");
        if (b instanceof net.minecraft.world.level.block.CandleCakeBlock) return n + (s.getValue(BlockStateProperties.LIT) ? ", brennt" : ", aus");
        if (b instanceof net.minecraft.world.level.block.AbstractSkullBlock || b instanceof net.minecraft.world.level.block.DecoratedPotBlock
                || b instanceof net.minecraft.world.level.block.CarvedPumpkinBlock || b instanceof net.minecraft.world.level.block.CakeBlock) return n;
        if (b instanceof net.minecraft.world.level.block.CampfireBlock) return n + (s.getValue(BlockStateProperties.LIT) ? ", brennt" : ", aus");
        if (s.hasProperty(BlockStateProperties.LIT) && s.getValue(BlockStateProperties.LIT) && !(b instanceof net.minecraft.world.level.block.AbstractFurnaceBlock)) return n + ", leuchtet";
        // a mod's block with something inside it (a clock, a board, a display): named, for the player to try
        if (be != null && !BuiltInRegistries.BLOCK.getKey(b).getNamespace().equals("minecraft")) return n;
        return null;
    }

    private static final Map<String, String> PATTERNS = Map.ofEntries(Map.entry("cross", "Kreuz (X)"), Map.entry("straight_cross", "Plus"),
            Map.entry("stripe_center", "senkrechter Strich"), Map.entry("stripe_middle", "waagrechter Strich"), Map.entry("stripe_left", "Strich links"),
            Map.entry("stripe_right", "Strich rechts"), Map.entry("stripe_top", "Streifen oben"), Map.entry("stripe_bottom", "Streifen unten"),
            Map.entry("stripe_downright", "Schrägstrich"), Map.entry("stripe_downleft", "Schrägstrich"), Map.entry("flower", "Blume"), Map.entry("circle", "Kreis"),
            Map.entry("rhombus", "Raute"), Map.entry("border", "Rand"), Map.entry("creeper", "Creeper"), Map.entry("skull", "Schädel"), Map.entry("triangle_top", "Dreieck oben"),
            Map.entry("triangle_bottom", "Dreieck unten"), Map.entry("half_horizontal", "obere Hälfte"), Map.entry("half_horizontal_bottom", "untere Hälfte"),
            Map.entry("half_vertical", "linke Hälfte"), Map.entry("half_vertical_right", "rechte Hälfte"), Map.entry("small_stripes", "Streifen"), Map.entry("bricks", "Mauer"),
            Map.entry("gradient", "Verlauf"), Map.entry("globe", "Globus"), Map.entry("mojang", "Logo"), Map.entry("piglin", "Schnauze"), Map.entry("curly_border", "Zackenrand"));

    /** The marks on a banner as a player sees them: ", mit rotem Kreuz (X)" (colour and figure of every layer). */
    private static String banner(net.minecraft.world.level.block.entity.BannerBlockEntity banner) {
        var layers = banner.getPatterns().layers();
        if (layers.isEmpty()) return ", ohne Zeichen";
        List<String> out = new ArrayList<>();
        for (var l : layers) {
            String key = l.pattern().unwrapKey().map(k -> k.location().getPath()).orElse("");
            out.add(PATTERNS.getOrDefault(key, key.replace('_', ' ')) + " in " + DYES[l.color().getId()]);
        }
        return ", Zeichen: " + String.join(", ", out);
    }

    /** What a nixie tube (Create) shows: its own text, or the redstone strength as a number. */
    private static String nixie(ServerLevel level, net.minecraft.world.level.block.entity.BlockEntity be) {
        try {
            // the two characters this tube shows (a long text runs over several tubes), as Create draws them
            Object c = be.getClass().getMethod("getDisplayedStrings").invoke(be);
            Object a = c.getClass().getMethod("getFirst").invoke(c), b = c.getClass().getMethod("getSecond").invoke(c);
            String shown = (a == null ? "" : a.toString()) + (b == null ? "" : b.toString());
            if (!shown.isBlank()) return "zeigt \"" + shown.strip() + "\"";
        } catch (ReflectiveOperationException | RuntimeException e) {
            // another version: from its data below
        }
        try {
            net.minecraft.nbt.CompoundTag t = be.saveWithoutMetadata(level.registryAccess());
            for (String k : new String[] {"RawCustomText", "CustomText"}) {
                if (!t.contains(k)) continue;
                String raw = t.getString(k);
                if (raw.isEmpty() && t.get(k) != null) raw = t.get(k).getAsString();
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"text\"\\s*:\\s*\"([^\"]*)\"").matcher(raw);
                StringBuilder out = new StringBuilder();
                while (m.find()) out.append(m.group(1));
                String txt = out.length() > 0 ? out.toString() : raw.replace("\"", "");
                if (!txt.isBlank()) return "zeigt \"" + txt.strip() + "\"";
            }
            if (t.contains("RedstoneStrength")) return "zeigt \"" + t.getInt("RedstoneStrength") + "\"";
        } catch (RuntimeException e) {
            // a tube of another version: only named
        }
        return "leuchtet";
    }

    /** A notable entity in a few words, or null. */
    private static String describe(Entity e, java.util.Set<String> partners) {
        if (e instanceof ItemFrame f) {
            ItemStack it = f.getItem();
            String kind = e instanceof net.minecraft.world.entity.decoration.GlowItemFrame ? "Leuchtrahmen" : "Rahmen";
            // an invisible frame is only its item
            if (f.isInvisible()) kind = "unsichtbarer " + kind;
            if (it.isEmpty()) return f.isInvisible() ? null : kind + ", leer";
            String what = it.has(DataComponents.MAP_ID) ? "Karte" : name(it);
            return kind + " mit " + what + ", Drehung " + f.getRotation() + " von 8";
        }
        if (e instanceof ItemEntity i) return "am Boden: " + name(i.getItem());
        if (e instanceof ArmorStand a) {
            List<String> on = new ArrayList<>();
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                ItemStack it = a.getItemBySlot(slot);
                if (!it.isEmpty()) on.add(name(it));
            }
            // an invisible stand (a marker) shows only what it wears
            if (a.isInvisible() || a.isMarker()) return on.isEmpty() ? null : String.join(", ", on) + " (schwebt)";
            return "Rüstungsständer" + (on.isEmpty() ? "" : " mit " + String.join(", ", on));
        }
        if (e instanceof Player o) {
            if (o.isSpectator() || o.isInvisible()) return null;
            String n = o.getGameProfile().getName();
            return "Spieler " + n + (partners.contains(n) ? " (dein Partner)" : "");
        }
        if (e instanceof Display.TextDisplay d) {
            try {
                var tag = new net.minecraft.nbt.CompoundTag();
                d.saveWithoutId(tag);
                Component c = Component.Serializer.fromJson(tag.getString("text"), e.registryAccess());
                String s = c == null ? "" : de(c).strip();
                return s.isEmpty() ? null : "Schrift: \"" + s + "\"";
            } catch (RuntimeException ex) {
                return null;
            }
        }
        return null;
    }

    // ---- inventory and open containers ----

    static String inventory(ServerPlayer p) {
        Inventory inv = p.getInventory();
        StringBuilder b = new StringBuilder("Hand: Slot ").append(inv.selected + 1).append(", ");
        ItemStack hand = inv.getSelected();
        b.append(hand.isEmpty() ? "leer" : name(hand)).append(". Inventar:");
        boolean any = false;
        for (int i = 0; i < 36; i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty()) continue;
            b.append(any ? "; " : " ").append(i + 1).append(' ').append(name(s));
            any = true;
        }
        if (!any) b.append(" leer");
        return b.toString();
    }

    /** The slots of an open container (not the player's own), numbered from 1. */
    static List<Slot> containerSlots(ServerPlayer p) {
        List<Slot> out = new ArrayList<>();
        AbstractContainerMenu menu = p.containerMenu;
        if (menu == p.inventoryMenu) return out;
        for (Slot s : menu.slots) if (!(s.container instanceof Inventory)) out.add(s);
        return out;
    }

    static String container(ServerPlayer p) {
        List<Slot> slots = containerSlots(p);
        if (slots.isEmpty()) return "";
        StringBuilder b = new StringBuilder("Offen (" + slots.size() + " Plätze):");
        boolean any = false;
        for (int i = 0; i < slots.size(); i++) {
            ItemStack s = slots.get(i).getItem();
            if (s.isEmpty()) continue;
            b.append(any ? "; " : " ").append(i + 1).append(' ').append(name(s));
            any = true;
        }
        if (!any) b.append(" leer");
        return b.toString();
    }

    /** The pages of a book on a lectern as a player reads them, page by page. */
    static String pages(ItemStack book) {
        List<String> out = new ArrayList<>();
        var written = book.get(DataComponents.WRITTEN_BOOK_CONTENT);
        if (written != null) {
            for (var page : written.pages()) out.add(de(page.get(false)));
        }
        var writable = book.get(DataComponents.WRITABLE_BOOK_CONTENT);
        if (writable != null) {
            for (var page : writable.pages()) out.add(page.get(false));
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < out.size(); i++) b.append("Seite ").append(i + 1).append(": ").append(out.get(i).replace('\n', ' ').strip()).append('\n');
        return b.toString().strip();
    }
}
