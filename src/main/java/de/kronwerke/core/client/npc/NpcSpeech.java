package de.kronwerke.core.client.npc;

import de.kronwerke.core.npc.NpcEntities;
import de.kronwerke.core.npc.NpcEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * A villager speaks: the voice comes from where the figure stands, and a box at the foot of
 * the screen shows who speaks and the line, word by word as it is said. One line at a time;
 * a new one takes the place of the last. A line comes as the figure's act (with its movement)
 * or said over whatever the figure does (a phrase); the box shows it in the game's language.
 * This box is for whoever stands near; the player a villager talks with has the conversation's
 * own box with its choices (client/village/TalkScreen).
 */
public final class NpcSpeech {
    private static final float REACH = 24f;         // blocks within which a line is heard and shown
    /** The speech box's colours; the conversation's box and its choices (client/village/TalkScreen) are drawn with the same. */
    public static final int FILL = 0xE6141936, EDGE = 0xFF43BDF2, DARK = 0xE6080A1A, LIGHT = 0xE61F2753;
    public static final int GOLD = 0xFFF5CB52, PLATE = 0xFF1F2753, NAME = 0xFFFFF2B0, SAID = 0xFFFFFFFF, NOW = 0xFF9BE6FF;

    private static final int ROWS = 3;              // rows of words the box holds

    private static NpcEntity speaker;
    /** The voice that plays, and whose it is: cut off when that figure starts something else. */
    private static NpcVoice voice;
    private static NpcEntity voiceOf;
    private static NpcAssets.Line line;
    private static String lineName = "";
    private static boolean said;                    // said over what the figure does, not its act
    private static String name = "";
    private static int started;
    private static boolean voiced;
    private static String[] words = new String[0];  // the text as shown, in the game's language
    private static float[][] times = new float[0][];   // when each of those words is said, seconds since the line began
    private static int[][] pages;                   // which words share the box; null: cut to fit

    private NpcSpeech() {
    }

    public static void register(IEventBus modBus) {
        NpcEntity.onAct = NpcSpeech::onAct;
        NpcEntity.nameHere = NpcAssets::name;
        NpcEntity.onSay = NpcSpeech::onSay;
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(NpcEntities.NPC.get(), NpcRenderer::new));
        modBus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener((ResourceManagerReloadListener) manager -> NpcAssets.forget()));
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> NpcFiles.left());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            speaker = null;
            voice = null;
            voiceOf = null;
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
        NeoForge.EVENT_BUS.addListener((RenderGuiEvent.Post e) -> draw(e.getGuiGraphics(), e.getPartialTick().getGameTimeDeltaPartialTick(false)));
    }

    private static void onAct(NpcEntity entity) {
        String act = entity.act();
        if (voiceOf == entity && voice != null && !said) {     // a line that is left (a conversation went on or ended) is not spoken to its end
            Minecraft.getInstance().getSoundManager().stop(voice);
            voice = null;
            voiceOf = null;
        }
        if (speaker == entity && !said && !act.startsWith("line:")) speaker = null;
        if (act.startsWith("line:")) begin(entity, act.substring(5), false, entity.actStart());
    }

    private static void onSay(NpcEntity entity) {
        if (speaker == entity && said && entity.said().isEmpty()) speaker = null;
        if (!entity.said().isEmpty()) begin(entity, entity.said(), true, entity.sayStart());
    }

    private static void begin(NpcEntity entity, String which, boolean over, int start) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.player.distanceTo(entity) > REACH) return;
        NpcAssets.Lines lines = NpcAssets.lines(entity.kind());
        NpcAssets.Line found = lines == null ? null : lines.lines().get(which);
        if (found == null) return;
        if (seconds(start, 0) > found.lead() + 0.5f) return;       // came into view in the middle of a line: no half sentence
        speaker = entity;
        line = found;
        lineName = which;
        said = over;
        name = NpcAssets.name(entity.kind());
        started = start;
        voiced = false;
        String shown = found.text(mc.getLanguageManager().getSelected());
        words = NpcText.words(shown);
        times = NpcText.times(shown, found.text(), found.lead(), found.words());
        pages = shown.equals(found.text()) && found.pages().length > 0 ? found.pages() : null;
    }

    /** Seconds since a game time, on this side's clock. */
    private static float seconds(int start, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0f : ((int) mc.level.getGameTime() - start + partialTick) / 20f;
    }

    private static void tick() {
        if (speaker == null) return;
        Minecraft mc = Minecraft.getInstance();
        boolean gone = said ? speaker.sayStart() != started || !speaker.said().equals(lineName) : speaker.actStart() != started;
        if (mc.level == null || speaker.isRemoved() || gone) {
            speaker = null;
            return;
        }
        float at = seconds(started, 0);
        if (!voiced && at >= line.lead()) {
            voiced = true;
            java.nio.file.Path file = line.voice().isEmpty() ? null : NpcFiles.file(speaker.kind(), line.voice());
            if (file != null) {                                 // not come yet: the line is read, not heard
                voice = new NpcVoice(speaker, file);
                voiceOf = speaker;
                mc.getSoundManager().play(voice);
            }
        }
        float end = times.length == 0 ? line.end() : Math.max(line.end(), times[times.length - 1][1]);
        if (at > end + 2.5f) speaker = null;
    }

    private static void draw(GuiGraphics g, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (speaker == null || mc.options.hideGui || mc.screen != null) return;
        float at = seconds(started, partialTick);
        int now = -1;
        for (int i = 0; i < times.length; i++) if (times[i][0] <= at + 0.02f) now = i;
        if (now < 0) return;
        Font font = mc.font;
        int w = Math.min(330, g.guiWidth() - 24), h = 44;
        int first = 0, end = words.length;
        for (int[] page : pages != null ? pages : NpcText.fit(words, font::width, 4, w - 24, ROWS)) {
            if (page[0] <= now && now < page[1]) {
                first = page[0];
                end = page[1];
            }
        }
        int x0 = (g.guiWidth() - w) / 2, y0 = g.guiHeight() - h - 46;
        float rise = Math.max(0f, 1f - (at - times[0][0]) / 0.25f);
        g.pose().pushPose();
        g.pose().translate(0, rise * 14, 0);
        panel(g, x0 - 1, y0 - 1, w + 2, h + 2, DARK, DARK, DARK);
        panel(g, x0, y0, w, h, FILL, EDGE, LIGHT);
        int nw = font.width(name) + 14;
        panel(g, x0 + 7, y0 - 10, nw + 2, 16, DARK, DARK, DARK);
        panel(g, x0 + 8, y0 - 9, nw, 14, PLATE, GOLD, 0xFF3F4D92);
        g.drawString(font, name, x0 + 15, y0 - 6, NAME, true);
        int x = x0 + 12, y = y0 + 11;
        for (int i = first; i < end && i < words.length; i++) {
            int ww = font.width(words[i]);
            if (x > x0 + 12 && x + ww > x0 + w - 12) {
                x = x0 + 12;
                y += 11;
            }
            if (i <= now) g.drawString(font, words[i], x, y, i == now && at < times[i][1] + 0.05f ? NOW : SAID, true);
            x += ww + 4;
        }
        g.pose().popPose();
    }

    /** A panel with its corners cut: an edge one pixel wide and a lighter line under its top. */
    public static void panel(GuiGraphics g, int x, int y, int w, int h, int fill, int edge, int light) {
        g.fill(x + 1, y, x + w - 1, y + h, edge);
        g.fill(x, y + 1, x + w, y + h - 1, edge);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
        g.fill(x + 2, y + 1, x + w - 2, y + 2, light);
    }
}
