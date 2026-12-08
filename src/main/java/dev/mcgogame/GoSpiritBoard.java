package dev.mcgogame;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

final class GoSpiritBoard extends BlockEntity {
    private UUID spirit;

    GoSpiritBoard(BlockPos pos, BlockState state) { super(McGo.SPIRIT_BOARD, pos, state); }

    boolean hasSpirit(UUID id) { return id.equals(spirit); }

    void toggle(ServerPlayer player, GoSpiritKind kind) {
        if (!(level instanceof ServerLevel world)) return;
        if (spirit != null) {
            recall(world);
            setActive(world, false);
            GoFurniture.message(player, "spirit_recalled", kind.title());
        } else {
            GoSpirit summoned = new GoSpirit(player, worldPosition, kind);
            if (!world.addFreshEntity(summoned)) return;
            spirit = summoned.getUUID();
            setActive(world, true);
            GoFurniture.message(player, "spirit_summoned", kind.title());
        }
        world.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, .75f, 1.12f);
    }

    private void setActive(ServerLevel world, boolean active) {
        setChanged();
        world.setBlockAndUpdate(worldPosition, getBlockState().setValue(GoSpiritBoardBlock.ACTIVE, active));
    }

    private void recall(ServerLevel world) {
        if (spirit != null && world.getEntityInAnyDimension(spirit) instanceof GoSpirit summoned) summoned.discard();
        spirit = null;
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level instanceof ServerLevel world) recall(world);
        super.preRemoveSideEffects(pos, state);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (spirit != null) output.store("spirit", UUIDUtil.CODEC, spirit);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        spirit = input.read("spirit", UUIDUtil.CODEC).orElse(null);
    }
}
