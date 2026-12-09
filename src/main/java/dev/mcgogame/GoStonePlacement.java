package dev.mcgogame;

import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

public record GoStonePlacement(int playerId, BlockPos board, int point, byte stone,
                               boolean mainHand, boolean pickup) implements CustomPacketPayload {
    public static final Type<GoStonePlacement> TYPE = new Type<>(McGo.id("stone_placement"));
    public static final StreamCodec<ByteBuf, GoStonePlacement> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, GoStonePlacement::playerId,
        BlockPos.STREAM_CODEC, GoStonePlacement::board,
        ByteBufCodecs.VAR_INT, GoStonePlacement::point,
        ByteBufCodecs.BYTE, GoStonePlacement::stone,
        ByteBufCodecs.BOOL, GoStonePlacement::mainHand,
        ByteBufCodecs.BOOL, GoStonePlacement::pickup, GoStonePlacement::new);

    @Override
    public Type<GoStonePlacement> type() { return TYPE; }

    static void send(ServerPlayer player, GoStoneBoard board, int point, byte stone, InteractionHand hand, boolean pickup) {
        var action = new GoStonePlacement(player.getId(), board.getBlockPos(), point, stone,
            hand == InteractionHand.MAIN_HAND, pickup);
        for (ServerPlayer viewer : PlayerLookup.tracking(player)) {
            if (viewer != player && ServerPlayNetworking.canSend(viewer, TYPE)) ServerPlayNetworking.send(viewer, action);
        }
        if (ServerPlayNetworking.canSend(player, TYPE)) ServerPlayNetworking.send(player, action);
    }
}
