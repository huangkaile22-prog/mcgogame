package dev.mcgogame;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Existing stacks retain their registry keys and convert when a player carries them. */
final class GoLegacyStone extends Item {
    private final Item replacement;

    GoLegacyStone(Properties properties, Item replacement) {
        super(properties);
        this.replacement = replacement;
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel world, Entity owner, EquipmentSlot slot) {
        if (!(owner instanceof Player player)) return;
        if (slot != null && player.getItemBySlot(slot) == stack) {
            player.setItemSlot(slot, stack.transmuteCopy(replacement));
            return;
        }
        var inventory = player.getInventory();
        for (int index = 0; index < inventory.getContainerSize(); index++) {
            if (inventory.getItem(index) == stack) {
                inventory.setItem(index, stack.transmuteCopy(replacement));
                return;
            }
        }
    }
}
