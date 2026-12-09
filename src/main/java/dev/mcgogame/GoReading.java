package dev.mcgogame;

import java.util.List;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record GoReading(String stones, String dead, boolean desktop, BlockPos counter,
                        int blackPrisoners, int whitePrisoners) implements CustomPacketPayload {
    public static final Type<GoReading> TYPE = new Type<>(McGo.id("reading"));
    public static final StreamCodec<ByteBuf, GoReading> CODEC = StreamCodec.composite(
        ByteBufCodecs.STRING_UTF8, GoReading::stones, ByteBufCodecs.STRING_UTF8, GoReading::dead,
        ByteBufCodecs.BOOL, GoReading::desktop, BlockPos.STREAM_CODEC, GoReading::counter,
        ByteBufCodecs.VAR_INT, GoReading::blackPrisoners,
        ByteBufCodecs.VAR_INT, GoReading::whitePrisoners, GoReading::new
    );

    public static GoReading from(GoGame game, boolean desktop) {
        return new GoReading(game.boardData(), game.deadData(), desktop, BlockPos.ZERO,
            game.prisoners(GoGame.BLACK), game.prisoners(GoGame.WHITE));
    }

    public static GoReading fromCounter(GoGame game, BlockPos counter) {
        return new GoReading(game.boardData(), game.deadData(), true, counter,
            game.prisoners(GoGame.BLACK), game.prisoners(GoGame.WHITE));
    }

    public static Component result(GoGame.Score score) {
        int margin = score.blackMarginQuarters();
        return Component.translatable(margin > 0 ? "mcgogame.score_black_lead_points"
            : margin < 0 ? "mcgogame.score_white_lead_points" : "mcgogame.draw", Math.abs(margin) / 2.0);
    }

    public GoGame position() {
        int points = java.util.Base64.getDecoder().decode(stones).length;
        var game = new GoGame(points == 81 ? 9 : points == 169 ? 13 : GoGame.SIZE);
        game.load(stones, List.of(), dead, GoGame.BLACK, GoGame.Phase.PLAY, 0, 0);
        return game;
    }

    @Override
    public Type<GoReading> type() { return TYPE; }
}
