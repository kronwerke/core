package de.kronwerke.core.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * A button of the cabinet (client/ui/Works): the pack's brass framed plate with cream writing, a
 * plate of polished brass with engraved writing for the one thing a window is for, an optional
 * ink sign or item icon on the left, and a tooltip. A button with a confirm text needs two
 * clicks: the first one arms it (it turns red and shows the confirm text for a few seconds), the
 * second one runs it.
 */
public class FlatButton extends AbstractButton {
    public enum Style { NORMAL, PRIMARY, DANGER }

    private static final ResourceLocation NORMAL = Works.sprite("plate_plain"), NORMAL_HOVER = Works.sprite("plate_plain_hover");
    private static final ResourceLocation PRIMARY = Works.sprite("plate_brass"), PRIMARY_HOVER = Works.sprite("plate_brass_hover");
    private static final ResourceLocation DANGER_HOVER = Works.sprite("plate_main_hover");
    private static final ResourceLocation DISABLED = Works.sprite("plate_off");

    private final Runnable action;
    private final Style style;
    private final Component confirm;
    private ItemStack icon = ItemStack.EMPTY;
    private String sign = "";
    private List<Component> tip = List.of();
    private long armedUntil;
    private Runnable onFirst;

    public FlatButton(int x, int y, int w, int h, Component label, Style style, Component confirm, Runnable action) {
        super(x, y, w, h, label);
        this.action = action;
        this.style = style;
        this.confirm = confirm;
    }

    public static FlatButton of(int x, int y, int w, String label, Runnable action) {
        return new FlatButton(x, y, w, 18, Component.literal(label), Style.NORMAL, null, action);
    }

    public static FlatButton primary(int x, int y, int w, String label, Runnable action) {
        return new FlatButton(x, y, w, 18, Component.literal(label), Style.PRIMARY, null, action);
    }

    public static FlatButton confirm(int x, int y, int w, String label, String confirm, Style style, Runnable action) {
        return new FlatButton(x, y, w, 18, Component.literal(label), style, Component.literal(confirm), action);
    }

    /**
     * The width a button needs to show the widest of these words whole (its label and, for one
     * that asks twice, its confirm text), with the room an item's picture takes or without.
     */
    public static int widthFor(boolean icon, String... words) {
        var font = Minecraft.getInstance().font;
        int widest = 0;
        for (String s : words) widest = Math.max(widest, font.width(s));
        return widest + 8 + (icon ? 20 : 0);
    }

    public FlatButton icon(ItemStack stack) {
        this.icon = stack;
        return this;
    }

    /** One of the 10 px signs of the screens (icon_<name>) on the left, in the colour of the label. */
    public FlatButton sign(String name) {
        this.sign = name;
        return this;
    }

    /** Runs on the first click of a confirm button, when it arms (a preview, say). */
    public FlatButton onFirst(Runnable r) {
        this.onFirst = r;
        return this;
    }

    public FlatButton tip(String... lines) {
        this.tip = java.util.Arrays.stream(lines).map(s -> (Component) Component.literal(s)).toList();
        return this;
    }

    public List<Component> tipLines() {
        return tip;
    }

    private boolean armed() {
        return confirm != null && System.currentTimeMillis() < armedUntil;
    }

    @Override
    public void onPress() {
        if (confirm != null && !armed()) {
            armedUntil = System.currentTimeMillis() + (onFirst != null ? 15000 : 4000);
            if (onFirst != null) onFirst.run();
            return;
        }
        armedUntil = 0;
        action.run();
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
        boolean hover = isHoveredOrFocused() && active;
        ResourceLocation sprite;
        int fg = Works.CREAM;
        boolean shadow = true;
        if (!active) {
            sprite = DISABLED;
            fg = 0xFF8a8478;
        } else if (armed()) {
            sprite = DANGER_HOVER;
        } else if (style == Style.DANGER) {
            sprite = hover ? DANGER_HOVER : NORMAL;
            if (!hover) fg = 0xFFff9a8a;
        } else if (style == Style.PRIMARY) {
            sprite = hover ? PRIMARY_HOVER : PRIMARY;
            fg = Works.ENGRAVE;
            shadow = false;
        } else {
            sprite = hover ? NORMAL_HOVER : NORMAL;
            if (hover) fg = Works.BRASS[0];
        }
        int x0 = getX(), y0 = getY();
        g.blitSprite(sprite, x0, y0, width, height);
        var font = Minecraft.getInstance().font;
        Component label = armed() ? confirm : getMessage();
        // on a button too narrow for its picture and its word, the word stays whole and the picture gives way
        int lw = font.width(label);
        if (!icon.isEmpty() && (lw == 0 || lw <= width - 8 - 20 || lw > width - 8)) {
            int iconW = 20;
            String text = Ui.fit(font, label.getString(), width - 8 - iconW);
            int tx = x0 + (width - iconW - font.width(text)) / 2 + iconW;
            g.pose().pushPose();
            g.pose().translate(x0 + 4, y0 + (height - 16) / 2.0, 0);
            g.renderItem(icon, 0, 0);
            g.pose().popPose();
            g.drawString(font, text, tx, y0 + (height - 8) / 2, fg, shadow);
            return;
        }
        // an ink sign before the writing, both centred together, as the pack's buttons do it
        boolean glyph = !sign.isEmpty();
        String text = Ui.fit(font, label.getString(), width - 8 - (glyph ? 12 : 0));
        int tw = font.width(text) + (glyph ? (text.isEmpty() ? 9 : 12) : 0);
        int tx = x0 + (width - tw) / 2 + (width % 2);
        if (glyph) {
            if (Works.hasGlyph(sign)) Works.glyph(g, sign, tx, y0 + (height - 9) / 2, fg);
            else Ui.sign(g, sign, tx, y0 + (height - 10) / 2, fg);
            tx += 12;
        }
        if (!text.isEmpty()) g.drawString(font, text, tx, y0 + (height - 8) / 2, fg, shadow);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput out) {
        defaultButtonNarrationText(out);
    }
}
