package dev.mcgogame;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

final class GoBoardMakerBlock extends Block {
    GoBoardMakerBlock(Properties properties) { super(properties); }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (!world.isClientSide()) {
            player.openMenu(new SimpleMenuProvider(
                (id, inventory, opener) -> new GoBoardMakerMenu(id, inventory, ContainerLevelAccess.create(world, pos)),
                Component.translatable(getDescriptionId())));
        }
        return InteractionResult.SUCCESS;
    }
}
