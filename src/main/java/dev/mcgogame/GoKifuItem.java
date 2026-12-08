package dev.mcgogame;

import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

final class GoKifuItem extends MapItem {
    private final boolean recorder;
    private final boolean replayable;

    GoKifuItem(Properties properties, boolean recorder, boolean replayable) {
        super(properties);
        this.recorder = recorder;
        this.replayable = replayable;
    }

    @Override
    public Component getName(ItemStack stack) {
        GoKifu record = stack.get(McGo.KIFU);
        if (!recorder && record != null) {
            if (replayable) return Component.translatable("mcgogame.kifu_written");
            return record.tile() == 0 ? Component.translatable("mcgogame.snapshot_written")
                : Component.translatable("mcgogame.snapshot_written_tile",
                    Component.translatable("mcgogame.kifu_tile_" + record.tile()));
        }
        return super.getName(stack);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        GoKifu record = stack.get(McGo.KIFU);
        if (!recorder && (!replayable || record == null || record.tile() != 0)) return InteractionResult.PASS;
        if (player instanceof ServerPlayer serverPlayer) {
            if (!recorder) {
                ServerPlayNetworking.send(serverPlayer, new GoKifuView(record));
            } else {
                serverPlayer.openMenu(new ExtendedMenuProvider<Integer>() {
                    @Override
                    public Integer getScreenOpeningData(ServerPlayer opener) { return (record != null ? 1 : 0) | (replayable ? 2 : 0); }

                    @Override
                    public Component getDisplayName() { return getName(stack); }

                    @Override
                    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player opener) {
                        return new GoRecorderMenu(id, inventory, hand, stack, replayable);
                    }
                });
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void inventoryTick(ItemStack stack, net.minecraft.server.level.ServerLevel world,
                              net.minecraft.world.entity.Entity owner, net.minecraft.world.entity.EquipmentSlot slot) {
        GoKifu record = stack.get(McGo.KIFU);
        if (recorder || record == null) return;
        if (MapItem.getSavedData(stack, world) == null) GoKifuMap.attach(world, stack, record);
        super.inventoryTick(stack, world, owner, slot);
    }
}
