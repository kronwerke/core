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
 * a new one takes the place of the last. This box is for whoever stands near; the player a
 * villager talks with has the conversation's own box with its choices (client/village/TalkScreen).
 */
public final class NpcSpeech {
    private static final float REACH = 24f;         // blocks within which a line is heard and shown
    /** The speech box's colours; the conversation's box and its choices (client/village/TalkScreen) are drawn with the same. */
    public static final int FILL = 0xE6141936, EDGE = 0xFF43BDF2, DARK = 0xE6080A1A, LIGHT = 0xE61F2753;
    public static final int GOLD = 0xFFF5CB52, PLATE = 0xFF1F2753, NAME = 0xFFFFF2B0, SAID = 0xFFFFFFFF, NOW = 0xFF9BE6FF;

    private static NpcEntity speaker;
    /** The voice that plays, and whose it is: cut off when that figure starts something else. */
    private static NpcVoice voice;
    private static NpcEntity voiceOf;
    private static NpcAssets.Line line;
    private static String name = "";
    private static int started;
    private static boolean voiced;

    private NpcSpeech() {
    }

    public static void register(IEventBus modBus) {
        NpcEntity.onAct = NpcSpeech::onAct;
        NpcEntity.nameHere = NpcAssets::name;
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
        Minecraft mc = Minecraft.getInstance();
        String act = entity.act();
        if (voiceOf == entity && voice != null) {               // a line that is left (a conversation went on or ended) is not spoken to its end
            mc.getSoundManager().stop(voice);
            voice = null;
            voiceOf = null;
        }
        if (speaker == entity && !act.startsWith("line:")) speaker = null;
        if (!act.startsWith("line:") || mc.player == null || mc.player.distanceTo(entity) > REACH) return;
        NpcAssets.Lines lines = NpcAssets.lines(entity.kind());
        NpcAssets.Line found = lines == null ? null : lines.lines().get(act.substring(5));
        if (found == null) return;
        if (entity.actSeconds(0) > found.lead() + 0.5f) return;       // came into view in the middle of a line: no half sentence
        speaker = entity;
        line = found;
        name = NpcAssets.name(entity.kind());
        started = entity.actStart();
        voiced = false;
    }

    private static void tick() {
        if (speaker == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || speaker.isRemoved() || speaker.actStart() != started) {
            speaker = null;
            return;
        }
        float at = speaker.actSeconds(0);
        if (!voiced && at >= line.lead()) {
            voiced = true;
            java.nio.file.Path file = line.voice().isEmpty() ? null : NpcFiles.file(speaker.kind(), line.voice());
            if (file != null) {                                 // not come yet: the line is read, not heard
                voice = new NpcVoice(speaker, file);
                voiceOf = speaker;
                mc.getSoundManager().play(voice);
            }
        }
        float[] last = line.words()[line.words().length - 1];
        if (at > line.lead() + last[1] + 2.5f) speaker = null;
    }

    private static void draw(GuiGraphics g, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (speaker == null || mc.options.hideGui || mc.screen != null) return;
        float at = speaker.actSeconds(partialTick);
        int now = -1;
        for (int i = 0; i < line.words().length; i++) if (line.lead() + line.words()[i][0] <= at + 0.02f) now = i;
        if (now < 0) return;
        int first = 0, end = line.words().length;
        for (int[] page : line.pages()) {
            if (page[0] <= now && now < page[1]) {
                first = page[0];
                end = page[1];
            }
        }
        Font font = mc.font;
        String[] words = line.text().split(" ");
        int w = Math.min(330, g.guiWidth() - 24), h = 44;
        int x0 = (g.guiWidth() - w) / 2, y0 = g.guiHeight() - h - 46;
        float rise = Math.max(0f, 1f - (at - line.lead()) / 0.25f);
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
            if (x + ww > x0 + w - 12) {
                x = x0 + 12;
                y += 11;
            }
            if (i <= now) g.drawString(font, words[i], x, y, i == now && at < line.lead() + line.words()[i][1] + 0.05f ? NOW : SAID, true);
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
