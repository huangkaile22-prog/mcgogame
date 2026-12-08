package dev.mcgogame;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record GoBowlTake(BlockPos pos) implements CustomPacketPayload {
    public static final Type<GoBowlTake> TYPE = new Type<>(McGo.id("take_bowl"));
    public static final StreamCodec<ByteBuf, GoBowlTake> CODEC = BlockPos.STREAM_CODEC.map(GoBowlTake::new, GoBowlTake::pos);

    @Override
    public Type<GoBowlTake> type() { return TYPE; }
}
