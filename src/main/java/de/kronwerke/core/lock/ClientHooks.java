package de.kronwerke.core.lock;

import de.kronwerke.core.compat.JeiBatch;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client only: the veiled locked items, their tooltip, and the recipe viewer's list. The
 * stage locks need Chapters; the village's locks per player (ClientUnlocks) do not.
 */
public final class ClientHooks {
    private ClientHooks() {}

    public static void register(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(LockedTooltip::onTooltip);
        modBus.addListener(LockedDecorator::register);
        boolean emi = ModList.get().isLoaded("emi");
        if (ModList.get().isLoaded("chapters")) {
            NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> ClientLocks.tick());
            if (emi) {
                ClientLocks.onChange(() -> de.kronwerke.core.compat.EmiLocks.refresh());
            } else if (ModList.get().isLoaded("jei")) {
                ClientLocks.onChange(JeiBatch::reconcile);
            }
        }
        // an unlock holds at once: EMI's list is cut again the moment the server says what changed
        if (emi) ClientUnlocks.onChange(() -> de.kronwerke.core.compat.EmiLocks.refresh());
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) -> ClientUnlocks.forget());
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.TagsUpdatedEvent e) -> ClientUnlocks.tags());
    }
}
