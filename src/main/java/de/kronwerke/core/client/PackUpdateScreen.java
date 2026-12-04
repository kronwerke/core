package de.kronwerke.core.client;

import de.kronwerke.core.pack.PackVersion;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineLabel;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * Shown while the pack is brought to the server's version in the running game (client/LiveUpdate).
 * If that way is not open for this update, it hands over to the old question: close the game and
 * let its next start sync.
 */
final class PackUpdateScreen extends Screen {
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
    protected void init() {
        label = MultiLineLabel.create(font, text, Math.min(320, width - 40));
        if (failed) addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, b -> minecraft.setScreen(back)).bounds(width / 2 - 75, height / 2 + 36, 150, 20).build());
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
    public boolean shouldCloseOnEsc() {
        return failed;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(back);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        g.drawCenteredString(font, title, width / 2, height / 2 - 44, 0xFFFFFF);
        label.renderCentered(g, width / 2, height / 2 - 22);
    }
}
