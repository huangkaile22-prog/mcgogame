package dev.mcgogame;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** KataGo's ownership and compensated score lead, from Black's perspective. */
public record GoAnalysis(String ownership, int blackLeadTenths) {
    private static final int OWNERSHIP_SCALE = 40;
    private static final char NEUTRAL = 'P';
    public static final GoAnalysis PENDING = new GoAnalysis("", 0);
    public static final GoAnalysis UNAVAILABLE = new GoAnalysis("", Integer.MIN_VALUE);
    static final StreamCodec<ByteBuf, GoAnalysis> CODEC = StreamCodec.composite(
        ByteBufCodecs.stringUtf8(GoGame.POINTS), GoAnalysis::ownership,
        ByteBufCodecs.INT, GoAnalysis::blackLeadTenths, GoAnalysis::new
    );

    public boolean ready() { return !ownership.isEmpty(); }

    public boolean pending() { return !ready() && blackLeadTenths == 0; }

    static char encodeOwnership(double value) {
        return (char) (NEUTRAL + Math.round(Math.clamp(value, -1, 1) * OWNERSHIP_SCALE));
    }

    public float biasAt(int point) {
        return point < ownership.length() ? (ownership.charAt(point) - NEUTRAL) / (float) OWNERSHIP_SCALE : 0;
    }

    int ownerAt(int point) {
        float bias = biasAt(point);
        return bias >= .55f ? GoGame.BLACK : bias <= -.55f ? GoGame.WHITE : 0;
    }
}
