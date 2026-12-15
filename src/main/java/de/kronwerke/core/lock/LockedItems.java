package de.kronwerke.core.lock;

import com.gabinx.chapters.compat.ftb.EffectiveStages;
import com.gabinx.chapters.stage.LockResolver;
import com.gabinx.chapters.stage.PlayerStages;
import com.gabinx.chapters.stage.StageManager;
import de.kronwerke.core.village.Unlocks;
import de.kronwerke.core.village.logic.LockRule;
import net.minecraft.ChatFormatting;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.bus.api.ICancellableEvent;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Items from a stage the player does not have yet, the SevTech way: they can be picked up
 * and carried, but not held, worn or used. One that ends up in a hand or an armour slot is
 * moved into the backpack part of the inventory, and only dropped when there is no room.
 * The player is told why in the action bar.
 *
 * Chapters itself refuses the pickup and drops every locked item from the inventory once a
 * second, so loot from a chest or a mob lay on the ground until it despawned. Its audit is
 * replaced by {@link #audit} (see ChaptersAuditMixin) and its pickup refusal is undone here.
 *
 * The same holds for what a player has not unlocked for themselves (the village's locks,
 * village/Unlocks): such an item is locked for that player exactly like one of a closed
 * stage, and the line in the action bar names the villager to learn it from.
 */
public final class LockedItems {
    private LockedItems() {}

    private static final boolean CHAPTERS = ModList.get().isLoaded("chapters");
    private static final Map<UUID, Long> lastMessage = new ConcurrentHashMap<>();

    public static boolean isLocked(ServerPlayer player, ItemStack stack) {
        if (stack.isEmpty() || !on()) return false;
        if (CHAPTERS && LockResolver.isLocked(player, stack)) return true;
        // beside the stage for all: what this player has not unlocked for themselves (village/Unlocks)
        return Unlocks.locking(player, stack) != null;
    }

    /** Whether anything can be locked at all: a stage (Chapters) or one of the village's locks; never on the event's server. */
    public static boolean on() {
        if (de.kronwerke.core.event.EventMode.here()) return false;
        return CHAPTERS || Unlocks.active();
    }

    /** Hands and armour: nothing locked may stay there. */
    public static void audit(ServerPlayer player) {
        if (!on() || player.isSpectator()) return;
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.armor.size(); i++) {
            move(player, inv.armor, i);
        }
        move(player, inv.offhand, 0);
        if (Inventory.isHotbarSlot(inv.selected)) {
            move(player, inv.items, inv.selected);
        }
    }

    private static void move(ServerPlayer player, NonNullList<ItemStack> list, int slot) {
        ItemStack stack = list.get(slot);
        if (!isLocked(player, stack)) return;
        list.set(slot, ItemStack.EMPTY);
        putBack(player, stack);
    }

    /** A locked item taken out of a slot where it would work: into the inventory, or dropped. */
    static void putBack(ServerPlayer player, ItemStack stack) {
        ItemStack rest = stow(player.getInventory(), stack);
        boolean dropped = !rest.isEmpty();
        if (dropped) {
            ItemEntity entity = player.drop(rest, false, true);
            if (entity != null) entity.setPickUpDelay(60);
        }
        tell(player, stack, dropped ? "dropped" : "stowed");
        player.inventoryMenu.broadcastChanges();
    }

    /** Puts the stack into the inventory, never into the selected hotbar slot. Answers what is left. */
    private static ItemStack stow(Inventory inv, ItemStack stack) {
        ItemStack rest = stack.copy();
        // fill matching stacks first, then empty slots; the backpack part before the hotbar
        for (int pass = 0; pass < 2 && !rest.isEmpty(); pass++) {
            for (int n = 0; n < 36 && !rest.isEmpty(); n++) {
                int i = (n + 9) % 36;
                if (i == inv.selected) continue;
                ItemStack there = inv.items.get(i);
                if (pass == 0 && !there.isEmpty() && ItemStack.isSameItemSameComponents(there, rest)) {
                    int room = Math.min(there.getMaxStackSize(), inv.getMaxStackSize()) - there.getCount();
                    int moved = Math.min(room, rest.getCount());
                    if (moved > 0) {
                        there.grow(moved);
                        rest.shrink(moved);
                    }
                } else if (pass == 1 && there.isEmpty()) {
                    inv.items.set(i, rest);
                    rest = ItemStack.EMPTY;
                }
            }
        }
        return rest;
    }

    /** Whether the stack fits somewhere that is not the selected hotbar slot. */
    private static boolean hasRoom(Inventory inv, ItemStack stack) {
        for (int i = 0; i < 36; i++) {
            if (i == inv.selected) continue;
            ItemStack there = inv.items.get(i);
            if (there.isEmpty()) return true;
            if (ItemStack.isSameItemSameComponents(there, stack)
                    && there.getCount() < Math.min(there.getMaxStackSize(), inv.getMaxStackSize())) return true;
        }
        return false;
    }

    /** Runs after Chapters: a locked item may be picked up after all, if it can go somewhere besides the hand. */
    public static void onPickup(ItemEntityPickupEvent.Pre event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) return;
        if (event.canPickup() != TriState.FALSE) return;
        // refused by the travel freeze: the inventory has left already, the item would be lost
        if (de.kronwerke.core.portal.Travel.frozen(player)) return;
        ItemStack stack = event.getItemEntity().getItem();
        if (!isLocked(player, stack)) return;
        if (hasRoom(player.getInventory(), stack)) {
            event.setCanPickup(TriState.DEFAULT);
        } else {
            tell(player, stack, "full");
        }
    }

    /** A quarter of a second is the longest a locked item can sit in a hand. */
    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 5 == 0) {
            audit(player);
            if (player.tickCount % 20 == 0 && !player.isSpectator() && on()) LockedAccessories.audit(player);
        }
    }

    /** Attacking with a locked weapon in hand: the audit moves it within a tick, the hit does not land. */
    public static void onAttack(net.neoforged.neoforge.event.entity.player.AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player instanceof net.neoforged.neoforge.common.util.FakePlayer) {
            if (lockedForServer(player.getMainHandItem())) event.setCanceled(true);
            return;
        }
        if (isLocked(player, player.getMainHandItem())) {
            event.setCanceled(true);
            audit(player);
        }
    }

    /** Using, placing or hitting with a locked item in hand. */
    public static void onInteract(PlayerInteractEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!(event instanceof ICancellableEvent cancellable)) return;
        // machines with a fake player (deployers, placers, mob crushers) have no stages of
        // their own: they go by the stages open on the server. Once a stage opened for
        // everyone they are never locked out, and before that they cannot use its tools,
        // weapons or wands either (review R2-05)
        if (player instanceof net.neoforged.neoforge.common.util.FakePlayer) {
            // the screenshot world builds scenes of every stage with its own hand
            if (de.kronwerke.core.world.TestWorld.building()) return;
            if (lockedForServer(player.getItemInHand(event.getHand()))) cancellable.setCanceled(true);
            return;
        }
        if (isLocked(player, player.getItemInHand(event.getHand()))) {
            cancellable.setCanceled(true);
            audit(player);
        }
    }

    private static void tell(ServerPlayer player, ItemStack stack, String what) {
        long now = System.currentTimeMillis();
        Long last = lastMessage.get(player.getUUID());
        if (last != null && now - last < 2000) return;
        lastMessage.put(player.getUUID(), now);

        if (!(CHAPTERS && LockResolver.isLocked(player, stack))) {
            // not a stage: the player is told who to learn it from, and the lock's own sentence
            LockRule lock = Unlocks.locking(player, stack);
            if (lock == null) return;
            Component why = Unlocks.why(player, lock);
            Component line = switch (what) {
                case "dropped" -> Component.translatableWithFallback("kronwerke.unlock.dropped", "%s Kein Platz im Inventar, es liegt vor dir.", why);
                case "full" -> Component.translatableWithFallback("kronwerke.unlock.full", "%s Mach Platz im Inventar, dann kannst du es aufheben.", why);
                default -> why;
            };
            // white with the names in colour, as every hint over the hotbar: grey is lost over stone and snow
            player.displayClientMessage(line.copy().withStyle(ChatFormatting.WHITE), true);
            return;
        }
        // the item keeps its name secret until its stage opens, like in the tooltip
        Component item = Component.literal("???").withStyle(ChatFormatting.GOLD);
        Component stage = stageName(lockingStage(player, stack)).copy().withStyle(ChatFormatting.YELLOW);
        String fallback = switch (what) {
            case "dropped" -> "Das gehört zu %2$s. Kein Platz im Inventar, es liegt vor dir.";
            case "full" -> "Das gehört zu %2$s. Mach Platz im Inventar, dann kannst du es aufheben.";
            default -> "Das gehört zu %2$s. Du kannst es einstecken, aber noch nicht benutzen.";
        };
        player.displayClientMessage(Component.translatableWithFallback("kronwerke.locked." + what, fallback, item, stage)
                .withStyle(ChatFormatting.WHITE), true);
    }

    /** Whether an item belongs to a Kronwerke stage the server has not opened yet. */
    static boolean lockedForServer(ItemStack stack) {
        if (!CHAPTERS || stack.isEmpty()) return false;
        int open = MachineLocks.appliedStage();
        if (open < 1) return false; // locks are off, or not loaded yet
        Set<ResourceLocation> stages = StageManager.get().itemStagesIndexView().get(BuiltInRegistries.ITEM.getKey(stack.getItem()));
        if (stages == null) return false;
        int need = Integer.MAX_VALUE;
        for (ResourceLocation s : stages) {
            if (s.getNamespace().equals("kronwerke") && s.getPath().startsWith("stage")) {
                try {
                    need = Math.min(need, Integer.parseInt(s.getPath().substring(5)));
                } catch (NumberFormatException ignored) {
                    // a stage of another kind
                }
            }
        }
        return need != Integer.MAX_VALUE && need > open;
    }

    /** The first stage that unlocks the item and the player does not have. */
    private static ResourceLocation lockingStage(ServerPlayer player, ItemStack stack) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        Set<ResourceLocation> stages = StageManager.get().itemStagesIndexView().get(id);
        if (stages == null) return null;
        PlayerStages has = EffectiveStages.snapshot(player);
        return stages.stream().filter(s -> !has.has(s)).sorted().findFirst().orElse(null);
    }

    public static Component stageName(ResourceLocation stage) {
        if (stage == null) return Component.translatableWithFallback("kronwerke.stage.unknown", "einer späteren Stufe");
        return Component.translatableWithFallback("kronwerke.stage." + stage.getNamespace() + "." + stage.getPath(),
                FALLBACK_NAMES.getOrDefault(stage.toString(), stage.toString()));
    }

    private static final Map<String, String> FALLBACK_NAMES = Map.of(
            "kronwerke:stage2", "Stufe 2 (Messingwerk)",
            "kronwerke:stage3", "Stufe 3 (Stahlwerk)",
            "kronwerke:stage4", "Stufe 4 (Sternwerk)",
            "kronwerke:stage5", "Stufe 5 (Chaoswerk)");
}
