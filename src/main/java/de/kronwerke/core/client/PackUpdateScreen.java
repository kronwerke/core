package de.kronwerke.core.client;

import de.kronwerke.core.client.ui.FlatButton;
import de.kronwerke.core.client.ui.KwScreen;
import de.kronwerke.core.client.ui.Works;
import de.kronwerke.core.pack.PackVersion;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.MultiLineLabel;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * Shown while the pack is brought to the server's version in the running game (client/LiveUpdate).
 * If that way is not open for this update, it hands over to the old question: close the game and
 * let its next start sync. The cabinet says what happens and turns its cog while it works.
 */
final class PackUpdateScreen extends KwScreen {
    private final Screen back;
    private final String version;
    private final Runnable then;
    private Component text;
    private MultiLineLabel label = MultiLineLabel.EMPTY;
    private boolean started, failed;

    /** version: the one to reach. then: what happens once the game runs it (back to the title, or on into the server). */
    PackUpdateScreen(Screen back, String version, Runnable then) {
        super(Component.translatable("kronwerke.update.live.title"));
        this.back = back;
        this.version = version;
        this.then = then;
        this.text = Component.translatable("kronwerke.update.live.working", version);
    }

    @Override
    protected int panelWidth() {
        return 376;
    }

    @Override
    protected int panelHeight() {
        return 176;
    }

    @Override
    protected void init() {
        super.init();
        label = MultiLineLabel.create(font, text, Math.min(320, boardRight() - boardLeft() - 24));
        if (failed) addRenderableWidget(FlatButton.of(width / 2 - 60, boardBottom() - 26, 120, CommonComponents.GUI_BACK.getString(), () -> minecraft.setScreen(back)));
        if (!started) {
            started = true;
            LiveUpdate.apply(version).thenAccept(r -> minecraft.execute(() -> got(r)));
        }
    }

    private void got(LiveUpdate.Result r) {
        switch (r.kind()) {
            case RESTART -> PackUpdate.confirm(back, version);
            case FAILED -> fail(Component.translatable("kronwerke.update.live.failed"));
            // the files are changed (or were already): the game takes them in, whatever screen is up by now
            case LIVE, UP_TO_DATE -> LiveUpdate.takeIn(r.after()).whenComplete((nothing, error) -> minecraft.execute(() -> {
                String now = PackVersion.get();
                if (!version.equals(now)) {
                    // the sync went to another version than asked; nothing a player can do but try again
                    fail(Component.translatable("kronwerke.update.live.mismatch", now.isEmpty() ? "?" : now, version));
                    return;
                }
                if (r.kind() == LiveUpdate.Kind.LIVE) {
                    SystemToast.add(minecraft.getToasts(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION, Component.literal("Kronwerke"), Component.translatable("kronwerke.update.live.done", version));
                }
                then.run();
            }));
        }
    }

    private void fail(Component why) {
        failed = true;
        text = why;
        if (minecraft.screen == this) rebuildWidgets();
    }

    @Override
    protected boolean closable() {
        return failed;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return failed;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(back);
    }

    @Override
    protected void drawContent(GuiGraphics g, int mouseX, int mouseY, float partial) {
        int cx = left + w / 2, y = top + HEAD + 16;
        if (!failed) {
            // the works are at it: a cog turning a tooth every tenth of a second
            Works.blit(g, Works.sprite("cog_" + Works.frame() % 8), cx - 9, y, 19, 19);
            y += 30;
        }
        label.renderCentered(g, cx, y, 10, Works.ON_WOOD);
    }
}
