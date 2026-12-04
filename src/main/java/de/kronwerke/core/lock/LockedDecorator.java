package de.kronwerke.core.lock;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.IItemDecorator;
import net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent;

/**
 * Client only: an item the player has not unlocked is drawn veiled, dark with a brass
 * question mark, wherever items are drawn (inventories, JEI, chests). Like the unknown
 * items of SevTech: you can see that something is there, not what it is. An item held by
 * one of the village's locks (ClientUnlocks) is dimmed and wears a small padlock instead.
 */
public final class LockedDecorator implements IItemDecorator {
    private static final LockedDecorator INSTANCE = new LockedDecorator();

    private LockedDecorator() {}

    public static void register(RegisterItemDecorationsEvent event) {
        for (Item item : BuiltInRegistries.ITEM) event.register(item, INSTANCE);
    }

    private static final boolean CHAPTERS = net.neoforged.fml.ModList.get().isLoaded("chapters");
    /** A padlock of seven by eight pixels: the rows from the top, a bit per pixel. */
    private static final int[] PADLOCK = {0b0011100, 0b0100010, 0b0100010, 0b1111111, 0b1110111, 0b1110111, 0b1111111, 0b1111111};

    @Override
    public boolean render(GuiGraphics g, Font font, ItemStack stack, int x, int y) {
        if (stack.isEmpty()) return false;
        if (!(CHAPTERS && ClientLocks.isLocked(stack.getItem()))) {
            // one of the village's locks: the item stays to be seen, dimmed, with a small padlock in its corner
            if (ClientUnlocks.locking(stack) == null) return false;
            g.pose().pushPose();
            g.pose().translate(0, 0, 250);
            g.fill(RenderType.guiOverlay(), x, y, x + 16, y + 16, 0x780E0C11);
            for (int row = 0; row < PADLOCK.length; row++) {
                for (int col = 0; col < 7; col++) {
                    if ((PADLOCK[row] >> (6 - col) & 1) == 0) continue;
                    g.fill(RenderType.guiOverlay(), x + 1 + col, y + 8 + row, x + 2 + col, y + 9 + row, 0xFF15121F);
                    g.fill(RenderType.guiOverlay(), x + col, y + 7 + row, x + 1 + col, y + 8 + row, row < 3 ? 0xFFF7DC86 : row == 4 || row == 5 ? 0xFFE5B451 : 0xFFD6AD5F);
                }
            }
            g.pose().popPose();
            return true;
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 250);
        g.fill(RenderType.guiOverlay(), x, y, x + 16, y + 16, 0xC80E0C11);
        g.drawString(font, "?", x + 5, y + 4, 0xFFD6AD5F, true);
        g.pose().popPose();
        return true;
    }
}
