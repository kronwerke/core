package de.kronwerke.core.client.ui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * The frame every Kronwerke screen shares: the cabinet of the works (client/ui/Works), walnut with
 * a brass strip, snow on top and icicles below, the planks of its back wall as the ground of the
 * window. Its header is a beam with the brass name plate, the window's name on an enamel sign
 * and the red stop button that closes it; tooltips for buttons and for whatever the screen marks
 * with hover(). Screen.render draws the background first and the widgets after it, so the cabinet
 * and its writing live in renderBackground and drawContent, the buttons land on top, and drawOver
 * comes last.
 *
 * <p>left, top, w and h are the cabinet's outer edge. Its board starts FRAME inside it; the
 * header's beam takes the board's first BEAM rows, so a screen's content starts at top + HEAD.
 */
public abstract class KwScreen extends Screen {
    protected static final int FRAME = Works.FRAME, BEAM = Works.BEAM;
    protected static final int HEAD = FRAME + BEAM;
    /** How long the cabinet takes to come down into its place when it opens, in milliseconds. */
    private static final int OPENING = 180;
    protected int left, top, w, h;
    private final List<Component> hoverTip = new ArrayList<>();
    private boolean closeHover;
    private final long openedAt = Works.millis();
    private int drop;

    protected KwScreen(Component title) {
        super(title);
    }

    /** The size of the cabinet for the current window, frame included; called from init(). */
    protected abstract int panelWidth();

    protected abstract int panelHeight();

    /** What the header's sign says next to the name plate. */
    protected String heading() {
        return getTitle().getString();
    }

    /** Everything on the board below the header; widgets are drawn after it. */
    protected abstract void drawContent(GuiGraphics g, int mouseX, int mouseY, float partial);

    /** False for a screen that must be answered, like the language choice. */
    protected boolean closable() {
        return true;
    }

    /** Something at the right of the header, like a tag; x1 is the right edge to draw up to, y the top of a 14 high sign. */
    protected void drawHeaderRight(GuiGraphics g, int x1, int y) {
    }

    /** What lies over the widgets (a shutter over the whole board, say); drawn before the tooltips. */
    protected void drawOver(GuiGraphics g, int mouseX, int mouseY, float partial) {
    }

    /** What is behind the cabinet: the world, dimmed, or the title screen's panorama where there is no world yet. */
    protected void backdrop(GuiGraphics g, float partial) {
        if (minecraft.level == null) renderPanorama(g, partial);
        renderTransparentBackground(g);
    }

    @Override
    protected void init() {
        w = Math.min(width - 12, panelWidth());
        h = Math.min(height - 12, panelHeight());
        left = (width - w) / 2;
        // two pixels lower than the middle: the snow on top takes some of the room above
        top = (height - h) / 2 + 2;
    }

    /** A line in the player's language: kronwerke.<key> from the lang files, the German text as fallback. */
    protected static String tr(String key, String fallback, Object... args) {
        return de.kronwerke.core.Text.t(key, fallback, args).getString();
    }

    /** Called by drawContent for the thing under the mouse; shown after the widgets. */
    protected void hover(String... lines) {
        hoverTip.clear();
        for (String s : lines) hoverTip.add(Component.literal(s));
    }

    protected void hover(List<Component> lines) {
        hoverTip.clear();
        hoverTip.addAll(lines);
    }

    protected boolean in(int mx, int my, int x0, int y0, int x1, int y1) {
        return mx >= x0 && mx < x1 && my >= y0 && my < y1;
    }

    /** Clips drawing to a rectangle of the cabinet; it moves with the cabinet while it comes down. */
    protected void scissor(GuiGraphics g, int x0, int y0, int x1, int y1) {
        g.enableScissor(x0, y0 + drop, x1, y1 + drop);
    }

    /** The left edge of the board, its right edge, the top below the header and the bottom inside the frame. */
    protected int boardLeft() {
        return left + FRAME;
    }

    protected int boardRight() {
        return left + w - FRAME;
    }

    protected int boardBottom() {
        return top + h - FRAME;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        hoverTip.clear();
        Works.cabinet(g, left, top, w, h);
        Works.beam(g, boardLeft(), top + FRAME, boardRight(), BEAM);
        drawHeader(g, mouseX, mouseY);
        Works.underBeam(g, boardLeft(), top + HEAD, boardRight());
        drawContent(g, mouseX, mouseY, partial);
    }

    /**
     * The header: the name plate, the window's name on an enamel sign, what the screen adds on
     * the right, and the stop button. A screen with its own header (the levers of /kw menu)
     * draws it here instead.
     */
    protected void drawHeader(GuiGraphics g, int mouseX, int mouseY) {
        int ix0 = boardLeft(), iy0 = top + FRAME, ix1 = boardRight();
        int sx = ix1 - 21;
        int right = closable() ? sx - 6 : ix1 - 6;
        String name = heading();
        // on a narrow cabinet the plate keeps only its crown, and the name gives way last
        boolean full = ix0 + 5 + Works.nameplateWidth(font, true) + 10 + Works.tagWidth(font, name, false) + 60 <= right;
        Works.nameplate(g, font, ix0 + 5, iy0 + 5, full);
        int x = ix0 + 5 + Works.nameplateWidth(font, full) + 8;
        if (!name.isEmpty()) {
            String shown = Ui.fit(font, name, Math.max(20, right - x - 70));
            Works.tag(g, font, shown, x, iy0 + 9, null);
        }
        drawHeaderRight(g, right, iy0 + 9);
        closeHover = closable() && in(mouseX, mouseY, sx, iy0 + 7, sx + 17, iy0 + 24);
        if (closable()) Works.stop(g, sx, iy0 + 7, closeHover);
    }

    /** For a screen that draws its own header: where its stop button is and whether the mouse is on it. */
    protected void stopButton(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
        closeHover = closable() && in(mouseX, mouseY, x, y, x + 17, y + 17);
        if (closable()) Works.stop(g, x, y, closeHover);
    }

    /** Runs before anything of a picture is drawn (and before the widgets are laid out for it). */
    protected void beforeRender() {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        beforeRender();
        backdrop(g, partial);
        // the cabinet comes down a few pixels into its place, whole pixels at a time: pixel art is
        // never drawn at a size between two whole ones
        float t = Math.min(1f, (Works.millis() - openedAt) / (float) OPENING);
        float ease = 1 - (1 - t) * (1 - t);
        drop = -Math.round(10 * (1 - ease));
        if (drop != 0) {
            g.pose().pushPose();
            g.pose().translate(0, drop, 0);
        }
        super.render(g, mouseX, mouseY - drop, partial);
        drawOver(g, mouseX, mouseY - drop, partial);
        if (drop != 0) g.pose().popPose();
        List<Component> tip = hoverTip;
        for (var child : children()) {
            if (child instanceof FlatButton b && b.visible && b.isHovered() && !b.tipLines().isEmpty()) tip = b.tipLines();
        }
        if (closeHover) tip = List.of(de.kronwerke.core.Text.t("ui.close", "Schließen (Esc)"));
        if (!tip.isEmpty()) g.renderComponentTooltip(font, tip, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (closeHover && button == 0) {
            onClose();
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    /** Removes every widget, for screens that rebuild their buttons on new data. */
    protected void clearButtons() {
        List<AbstractWidget> gone = new ArrayList<>();
        for (var c : children()) if (c instanceof AbstractWidget a) gone.add(a);
        gone.forEach(this::removeWidget);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
