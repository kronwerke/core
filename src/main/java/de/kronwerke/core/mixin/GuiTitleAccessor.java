package de.kronwerke.core.mixin;

import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Whether a title is on the screen: the hunt's corner steps aside while one is. */
@Mixin(Gui.class)
public interface GuiTitleAccessor {
    @Accessor("titleTime")
    int kronwerke$titleTime();
}
