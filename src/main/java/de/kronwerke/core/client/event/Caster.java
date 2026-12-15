package de.kronwerke.core.client.event;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.Text;
import de.kronwerke.core.client.ui.Heads;
import de.kronwerke.core.client.ui.Ui;
import de.kronwerke.core.client.village.ClientHunt;
import de.kronwerke.core.config.KronwerkeClientConfig;
import de.kronwerke.core.event.EventNet;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * The commentator's side of the hunt (event/EventCast): the keys (the next and the previous
 * player, the overview, the free camera, listening), the overview of every group in the upper
 * left corner, and the line with whom the camera follows at the bottom. The train itself (the
 * snowstorm, the landscape, the wheels) comes from the followed player's view as for the rider;
 * nothing of the rider's own (their piece, the hints) reaches this game. F1 hides all of it.
 */
public final class Caster {
    private static final String CATEGORY = "key.categories.kronwerke.cast";
    public static final KeyMapping NEXT = new KeyMapping("key.kronwerke.cast.next", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT, CATEGORY);
    public static final KeyMapping PREV = new KeyMapping("key.kronwerke.cast.prev", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT, CATEGORY);
    public static final KeyMapping PANEL = new KeyMapping("key.kronwerke.cast.overview", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UP, CATEGORY);
    public static final KeyMapping FREE = new KeyMapping("key.kronwerke.cast.free", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_DOWN, CATEGORY);
    public static final KeyMapping LISTEN = new KeyMapping("key.kronwerke.cast.listen", InputConstants.UNKNOWN.getValue(), CATEGORY);

    private static final ResourceLocation TITLE_FONT = ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "title");
    private static final int W = 236, PAD = 6;

    private static JsonObject overview = new JsonObject();
    /** When the overview came: the minutes and seconds in it run on from there. */
    private static long received;
    /** Whether the overview is shown; null until the key is pressed the first time (the setting decides until then). */
    private static Boolean panel;
    private static boolean following, thirdPerson;
    /** Whether a key to walk was down last tick, and how long the camera is on somebody: only a key pressed since then frees it. */
    private static boolean walking;
    private static int followedTicks;

    private Caster() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            e.register(NEXT);
            e.register(PREV);
            e.register(PANEL);
            e.register(FREE);
            e.register(LISTEN);
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
        NeoForge.EVENT_BUS.addListener((RenderGuiEvent.Post e) -> draw(e.getGuiGraphics()));
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            overview = new JsonObject();
            panel = null;
            following = false;
            thirdPerson = false;
        });
    }

    /** The server's overview of the hunt (packet hunt_cast); empty when the commentator mode ends. */
    public static void overview(JsonObject o) {
        overview = o;
        received = System.currentTimeMillis();
    }

    private static String tr(String key, String fallback, Object... args) {
        return Text.t(key, fallback, args).getString();
    }

    private static boolean panelOn() {
        return panel != null ? panel : KronwerkeClientConfig.casterPanel();
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        boolean cast = mc.player != null && ClientHunt.caster();
        while (NEXT.consumeClick()) if (cast) key(EventNet.CastKey.NEXT);
        while (PREV.consumeClick()) if (cast) key(EventNet.CastKey.PREV);
        while (FREE.consumeClick()) if (cast) key(EventNet.CastKey.FREE);
        while (LISTEN.consumeClick()) if (cast) key(EventNet.CastKey.LISTEN);
        while (PANEL.consumeClick()) if (cast) panel = !panelOn();
        if (!cast) {
            if (thirdPerson && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) mc.options.setCameraType(CameraType.FIRST_PERSON);
            thirdPerson = false;
            following = false;
            return;
        }
        Entity cam = mc.getCameraEntity();
        // after a jump from car to car the followed player is made anew in this game: the camera goes onto the new one
        String id = ClientHunt.str("follow_id");
        if (!id.isEmpty() && cam != null && cam != mc.player && cam.isRemoved() && mc.level != null) {
            Player t = mc.level.getPlayerByUUID(UUID.fromString(id));
            if (t != null && !t.isRemoved()) mc.setCameraEntity(cam = t);
        }
        boolean now = cam != null && cam != mc.player;
        // a key to walk, jump or sneak means "I want to move": the camera lets go of whom it follows
        boolean walk = mc.screen == null && (mc.options.keyUp.isDown() || mc.options.keyDown.isDown() || mc.options.keyLeft.isDown() || mc.options.keyRight.isDown()
                || mc.options.keyJump.isDown() || mc.options.keyShift.isDown());
        followedTicks = now ? followedTicks + 1 : 0;
        if (now && walk && !walking && followedTicks > 5) key(EventNet.CastKey.FREE);
        walking = walk;
        // the mouse wheel sets how fast a spectator flies, down to not at all, also while the camera follows and
        // nothing shows it: no key moved the commentator any more. So never down to a standstill, and the usual speed after following
        float slowest = !now && following ? 0.05f : 0.015f;
        if (mc.player.getAbilities().getFlyingSpeed() < slowest) mc.player.getAbilities().setFlyingSpeed(slowest);
        if (now && !following && KronwerkeClientConfig.casterThirdPerson() && mc.options.getCameraType().isFirstPerson()) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            thirdPerson = true;
        } else if (!now && following && thirdPerson) {
            if (mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) mc.options.setCameraType(CameraType.FIRST_PERSON);
            thirdPerson = false;
        }
        following = now;
    }

    private static void key(int what) {
        PacketDistributor.sendToServer(new EventNet.CastKey(what));
    }

    // ---- drawing ----

    private static void draw(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !ClientHunt.caster() || mc.getDebugOverlay().showDebugScreen()) return;
        if (mc.screen != null && !(mc.screen instanceof ChatScreen)) return;
        g.pose().pushPose();
        g.pose().translate(0, 0, 50);
        if (panelOn() && overview.has("groups")) panel(g, mc.font);
        if (KronwerkeClientConfig.casterFollowLine()) followLine(g, mc.font);
        g.pose().popPose();
    }

    /** "Folgt: Anna  (Partner: Ben)" at the bottom, in the event's letters. */
    private static void followLine(GuiGraphics g, Font font) {
        String name = ClientHunt.str("follow");
        Style serif = Style.EMPTY.withFont(TITLE_FONT);
        MutableComponent line;
        if (name.isEmpty()) {
            line = Component.literal(tr("event.cast.free", "Freie Kamera")).withStyle(serif.withColor(Ui.MUTED));
        } else {
            line = Component.literal(tr("event.cast.hud.follows", "Folgt:") + " ").withStyle(serif.withColor(Ui.MUTED))
                    .append(Component.literal(name).withStyle(serif.withColor(Ui.GOLD)));
            List<String> partners = ClientHunt.listOf("partners");
            if (!partners.isEmpty()) {
                line.append(Component.literal("   (" + tr("event.cast.hud.partner", "Partner:") + " ").withStyle(serif.withColor(Ui.MUTED)))
                        .append(Component.literal(String.join(", ", partners)).withStyle(serif.withColor(Ui.CYAN)))
                        .append(Component.literal(")").withStyle(serif.withColor(Ui.MUTED)));
            }
        }
        if (ClientHunt.flag("listen")) line.append(Component.literal("   " + tr("event.cast.hud.listen", "hört mit")).withStyle(serif.withColor(Ui.GREEN)));
        int w = font.width(line);
        int x = (g.guiWidth() - w) / 2, y = g.guiHeight() - 34;
        g.fill(x - 8, y - 5, x + w + 8, y + 13, 0xB0120f1a);
        g.fill(x - 8, y + 13, x + w + 8, y + 14, Ui.GOLD_DARK);
        g.drawString(font, line, x, y, Ui.TEXT, false);
    }

    /** One group in the overview: its names (each with contacts and stations), what it does, whether the camera is on it. */
    private record Row(List<String[]> members, String state, String clock, int colour, boolean followed, int height) {
    }

    private static void panel(GuiGraphics g, Font font) {
        long ago = (System.currentTimeMillis() - received) / 1000;
        String phase = str(overview, "phase");
        boolean pause = phase.equals("pause");
        String follow = str(overview, "follow");
        int x0 = 6, y0 = 6, contentW = W - 2 * PAD - 4;
        List<Row> rows = new ArrayList<>();
        int followedAt = -1;
        if (overview.get("groups") instanceof JsonArray groups) {
            for (JsonElement ge : groups) {
                JsonObject gr = ge.getAsJsonObject();
                List<String[]> members = new ArrayList<>();
                boolean isFollowed = false;
                for (JsonElement me : gr.getAsJsonArray("members")) {
                    JsonObject m = me.getAsJsonObject();
                    members.add(new String[] {str(m, "name"), m.get("contacts").getAsString(), m.get("stations").getAsString(), str(m, "id")});
                    isFollowed |= str(m, "id").equals(follow);
                }
                long since = gr.has("since") ? gr.get("since").getAsLong() + (pause ? 0 : ago) : -1;
                String station = str(gr, "station");
                String kind = str(gr, "kind");
                String state = switch (kind) {
                    case "station" -> tr("event.cast.state.station", "an Station %s", station);
                    case "wait" -> tr("event.cast.state.wait", "wartet an %s", station);
                    case "board" -> station.isEmpty() ? tr("event.cast.state.board.lobby", "steigt in den Zug") : tr("event.cast.state.board", "steigt ein, Ziel %s", station);
                    case "ride" -> tr("event.cast.state.ride", "im Zug nach %s", station);
                    case "solved" -> tr("event.cast.state.solved", "Rätsel gelöst, wartet auf den Zug");
                    case "looking" -> tr("event.cast.state.looking", "im Zug, sucht Partner");
                    case "lobby" -> tr("event.cast.state.lobby", "Lobby");
                    case "finale" -> tr("event.cast.state.finale", "Finale, auf dem Weg zum Schatz");
                    case "delivered" -> tr("event.cast.state.delivered", "Stück beim Schatz");
                    default -> tr("event.cast.state.free", "wartet");
                };
                int colour = switch (kind) {
                    case "station", "finale" -> Ui.GOLD;
                    case "ride", "board", "looking" -> Ui.CYAN;
                    case "solved", "delivered" -> Ui.GREEN;
                    default -> Ui.MUTED;
                };
                // how long, apart at the right, so a long station name never pushes it off
                String clock = since >= 0 ? tr("event.cast.since", "seit %s", ClientHunt.clockOf(Math.max(0, since))) : "";
                int lines = nameLines(font, members, contentW);
                if (isFollowed) followedAt = rows.size();
                rows.add(new Row(members, state, clock, colour, isFollowed, lines * 11 + 10 + 5));
            }
        }
        // what fits under each other; the followed group is always among it
        int room = g.guiHeight() - y0 - 52 - 40;
        int start = 0, end = 0, used = 0;
        while (end < rows.size() && used + rows.get(end).height() <= room) used += rows.get(end++).height();
        while (followedAt >= end && end < rows.size()) {
            used += rows.get(end++).height();
            while (used > room && start < end - 1) used -= rows.get(start++).height();
        }
        int hidden = rows.size() - (end - start);

        String header = header(phase);
        String minute = tr("event.cast.minute", "Minute %s", num(overview, "minute"));
        int h = PAD + 12 + 10 + 6 + used + (hidden > 0 ? 10 : 0) + 11 + PAD;
        if (rows.isEmpty()) h += 10;
        g.blitSprite(Ui.INSET, x0, y0, W, h);
        g.fill(x0, y0 + 2, x0 + 1, y0 + h - 2, Ui.GOLD);
        int x = x0 + PAD + 1, y = y0 + PAD;
        int mw = font.width(minute);
        Component title = Component.literal(str(overview, "title")).withStyle(Style.EMPTY.withFont(TITLE_FONT).withColor(Ui.GOLD));
        g.drawString(font, Ui.fit(font, title, contentW - mw - 6), x, y, Ui.GOLD, false);
        g.drawString(font, minute, x0 + W - PAD - mw, y + 1, Ui.MUTED, false);
        y += 12;
        g.drawString(font, Ui.fit(font, header, contentW), x, y, pause ? Ui.GOLD_LIGHT : Ui.CYAN, false);
        y += 10;
        Ui.ornament(g, x, y + 2, x0 + W - PAD);
        y += 6;
        if (rows.isEmpty()) {
            g.drawString(font, tr("event.cast.nobody", "Noch niemand in der Jagd."), x, y, Ui.MUTED, false);
            y += 10;
        }
        for (int i = start; i < end; i++) {
            Row r = rows.get(i);
            if (r.followed()) {
                g.fill(x0 + 2, y - 2, x0 + W - 3, y + r.height() - 3, Ui.withAlpha(Ui.GOLD, 34));
                g.fill(x0 + 2, y - 2, x0 + 4, y + r.height() - 3, Ui.GOLD);
            }
            y = names(g, font, r, x, y, x + contentW, follow);
            int cw = r.clock().isEmpty() ? 0 : font.width(r.clock()) + 6;
            g.drawString(font, Ui.fit(font, r.state(), contentW - 2 - cw), x + 2, y, r.colour(), false);
            if (cw > 0) g.drawString(font, r.clock(), x + contentW - cw + 6, y, Ui.TEXT, false);
            y += 10 + 5;
        }
        if (hidden > 0) {
            g.drawString(font, tr("event.cast.more", "und %s weitere Gruppen", hidden), x, y, Ui.DIM, false);
            y += 10;
        }
        // what the small numbers are
        String legend = tr("event.cast.legend", "Kontakte / Stationen");
        g.drawString(font, legend, x0 + W - PAD - font.width(legend), y + 1, Ui.DIM, false);
        if (ClientHunt.flag("listen")) g.drawString(font, tr("event.cast.hud.listen", "hört mit"), x, y + 1, Ui.GREEN, false);
    }

    /** How many lines the names of a group take: a trio with long names goes onto two. */
    private static int nameLines(Font font, List<String[]> members, int width) {
        int lines = 1, at = 0;
        for (String[] m : members) {
            int w = memberWidth(font, m);
            if (at > 0 && at + w > width) {
                lines++;
                at = 0;
            }
            at += w + 10;
        }
        return lines;
    }

    private static int memberWidth(Font font, String[] m) {
        return 11 + Math.min(font.width(m[0]), 90) + 4 + font.width(m[1] + "/" + m[2]);
    }

    private static int names(GuiGraphics g, Font font, Row r, int x, int y, int right, String follow) {
        int at = x;
        for (String[] m : r.members()) {
            int w = memberWidth(font, m);
            if (at > x && at + w > right) {
                at = x;
                y += 11;
            }
            Heads.face(g, m[0], at, y, 8, Ui.HOVER);
            String name = Ui.fit(font, m[0], 90);
            g.drawString(font, name, at + 11, y, m[3].equals(follow) ? Ui.GOLD_LIGHT : Ui.TEXT, false);
            int nx = at + 11 + font.width(name) + 4;
            g.drawString(font, m[1], nx, y, Ui.CYAN, false);
            g.drawString(font, "/" + m[2], nx + font.width(m[1]), y, Ui.DIM, false);
            at += w + 10;
        }
        return y + 11;
    }

    private static String header(String phase) {
        return switch (phase) {
            case "arrive" -> tr("event.cast.phase.arrive", "Gleich geht es los");
            case "pause" -> tr("event.cast.phase.pause", "Kurze Pause, die Uhr steht");
            case "finale" -> overview.has("players") ? tr("event.cast.phase.finale", "Finale: %s von %s Stücken beim Schatz", num(overview, "pieces"), num(overview, "players"))
                    : tr("event.cast.phase.finale.short", "Finale");
            case "done" -> tr("event.cast.phase.done", "Der Schatz ist offen");
            default -> overview.has("finale_in") ? tr("event.cast.phase.spread", "Unterwegs, Finale in %s Min.", num(overview, "finale_in"))
                    : tr("event.cast.phase.spread.open", "Unterwegs");
        };
    }

    private static String str(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : "";
    }

    private static long num(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsLong() : 0;
    }
}
