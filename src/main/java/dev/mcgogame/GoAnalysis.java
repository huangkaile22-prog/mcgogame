package dev.mcgogame;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** KataGo's ownership and compensated score lead, from Black's perspective. */
public record GoAnalysis(String ownership, int blackLeadTenths) {
    public static final GoAnalysis PENDING = new GoAnalysis("", 0);
    public static final GoAnalysis UNAVAILABLE = new GoAnalysis("", Integer.MIN_VALUE);
    static final StreamCodec<ByteBuf, GoAnalysis> CODEC = StreamCodec.composite(
        ByteBufCodecs.stringUtf8(GoGame.POINTS), GoAnalysis::ownership,
        ByteBufCodecs.INT, GoAnalysis::blackLeadTenths, GoAnalysis::new
    );

    public boolean ready() { return !ownership.isEmpty(); }

    public boolean pending() { return !ready() && blackLeadTenths == 0; }

    int ownerAt(int point) { return ownership.charAt(point) - '0'; }
}
