package dev.mcgogame;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

final class GoNigiri extends BlockEntity {
    private UUID firstPlayer;

    GoNigiri(BlockPos pos, BlockState state) { super(McGo.NIGIRI, pos, state); }

    void click(ServerPlayer player) {
        if (!(level instanceof ServerLevel world)) return;
        var players = world.getServer().getPlayerList();
        if (player.getUUID().equals(firstPlayer)) {
            if (player.isShiftKeyDown()) {
                setFirst(null, world);
                GoFurniture.message(player, "nigiri_canceled");
            } else GoFurniture.message(player, "nigiri_other");
            return;
        }
        ServerPlayer other = firstPlayer == null ? null : players.getPlayer(firstPlayer);
        if (other == null) {
            setFirst(player.getUUID(), world);
            GoFurniture.message(player, "nigiri_waiting");
            world.playSound(null, worldPosition, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, .7f, 1f);
            return;
        }
        boolean firstBlack = world.getRandom().nextBoolean();
        ServerPlayer black = firstBlack ? other : player;
        ServerPlayer white = firstBlack ? player : other;
        setFirst(null, world);
        players.broadcastSystemMessage(Component.translatable("mcgogame.nigiri_result",
            black.getDisplayName(), white.getDisplayName()), false);
        world.playSound(null, worldPosition, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, .9f, 1.45f);
    }

    private void setFirst(UUID next, ServerLevel world) {
        firstPlayer = next;
        setChanged();
        BlockState state = getBlockState();
        if (state.getValue(GoNigiriBlock.WAITING) != (next != null)) {
            world.setBlockAndUpdate(worldPosition, state.setValue(GoNigiriBlock.WAITING, next != null));
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (firstPlayer != null) output.store("first_player", UUIDUtil.CODEC, firstPlayer);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        firstPlayer = input.read("first_player", UUIDUtil.CODEC).orElse(null);
    }
}
