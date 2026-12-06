package dev.xardas.nekororewards;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Giving reward items: into the inventory, what does not fit drops at the player's feet. */
final class Inventories {
    private Inventories() { }

    /** Whether all these items fit into the main inventory (tried on a copy). */
    static boolean fits(ServerPlayer player, List<ItemStack> items) {
        List<ItemStack> slots = new ArrayList<>();
        for (ItemStack s : player.getInventory().items) slots.add(s.copy());
        for (ItemStack item : items) {
            int left = item.getCount();
            int max = item.getMaxStackSize();
            for (ItemStack slot : slots) {
                if (left <= 0) break;
                if (!slot.isEmpty() && ItemStack.isSameItemSameComponents(slot, item) && slot.getCount() < slot.getMaxStackSize()) {
                    int move = Math.min(left, slot.getMaxStackSize() - slot.getCount());
                    slot.grow(move);
                    left -= move;
                }
            }
            for (int i = 0; i < slots.size() && left > 0; i++) {
                if (!slots.get(i).isEmpty()) continue;
                int move = Math.min(left, max);
                slots.set(i, item.copyWithCount(move));
                left -= move;
            }
            if (left > 0) return false;
        }
        return true;
    }

    /** Gives the stack in pieces of its normal stack size (rewards can have more than 64). */
    static void give(ServerPlayer player, ItemStack stack) {
        int left = stack.getCount();
        int max = Math.max(1, stack.getMaxStackSize());
        while (left > 0) {
            ItemStack part = stack.copyWithCount(Math.min(left, max));
            left -= part.getCount();
            if (!player.getInventory().add(part) && !part.isEmpty()) player.drop(part, false);
        }
    }
}
