package de.kronwerke.core.lock;

import de.kronwerke.core.village.logic.LockRule;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.util.List;

/**
 * Client only: a locked item has no name yet. Its tooltip says "???" and which stage
 * opens it, and whether it can be carried in the meantime. An item that one of the
 * village's locks holds is no secret: it keeps its name and its tooltip, and under the
 * name stands who the player learns it from, with the lock's sentence.
 */
public final class LockedTooltip {
    private LockedTooltip() {}

    private static final boolean CHAPTERS = net.neoforged.fml.ModList.get().isLoaded("chapters");

    public static void onTooltip(ItemTooltipEvent event) {
        if (event.getItemStack().isEmpty() || event.getEntity() == null) return;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
        ResourceLocation missing = CHAPTERS ? ClientLocks.lockingStage(id) : null;
        if (missing == null) {
            // open for all, but not unlocked by this player: the item keeps its name, and says who to learn it from
            LockRule lock = ClientUnlocks.locking(event.getItemStack());
            if (lock != null) event.getToolTip().addAll(Math.min(1, event.getToolTip().size()), ClientUnlocks.lines(lock));
            return;
        }
        Component stage = LockedItems.stageName(missing).copy().withStyle(ChatFormatting.YELLOW);
        List<Component> lines = event.getToolTip();
        lines.clear();
        lines.add(Component.translatableWithFallback("kronwerke.locked.name", "???").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatableWithFallback("kronwerke.locked.opens", "Öffnet in %s.", stage).withStyle(ChatFormatting.RED));
        lines.add(Component.translatableWithFallback("kronwerke.locked.carry", "Einstecken geht, benutzen noch nicht.")
                .withStyle(ChatFormatting.DARK_GRAY));
        // which mod it comes from stays visible: players can tell which quest chapter it belongs to
        String mod = net.neoforged.fml.ModList.get().getModContainerById(id.getNamespace())
                .map(c -> c.getModInfo().getDisplayName()).orElse(id.getNamespace());
        lines.add(Component.literal(mod).withStyle(ChatFormatting.BLUE, ChatFormatting.ITALIC));
    }
}
