package dev.mcgogame;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record GoSpiritHint(BlockPos board, int point, int kind) implements CustomPacketPayload {
    public static final Type<GoSpiritHint> TYPE = new Type<>(McGo.id("spirit_hint"));
    public static final StreamCodec<ByteBuf, GoSpiritHint> CODEC = StreamCodec.composite(
        BlockPos.STREAM_CODEC, GoSpiritHint::board,
        ByteBufCodecs.VAR_INT, GoSpiritHint::point,
        ByteBufCodecs.VAR_INT, GoSpiritHint::kind, GoSpiritHint::new);

    @Override
    public Type<GoSpiritHint> type() { return TYPE; }
}
