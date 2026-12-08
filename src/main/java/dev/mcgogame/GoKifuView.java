package dev.mcgogame;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record GoKifuView(GoKifu recording) implements CustomPacketPayload {
    public static final Type<GoKifuView> TYPE = new Type<>(McGo.id("kifu_view"));
    public static final StreamCodec<ByteBuf, GoKifuView> CODEC =
        GoKifu.STREAM_CODEC.map(GoKifuView::new, GoKifuView::recording);

    @Override
    public Type<GoKifuView> type() { return TYPE; }
}
