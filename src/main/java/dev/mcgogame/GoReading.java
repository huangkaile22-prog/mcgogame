package dev.mcgogame;

import java.util.List;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

public record GoReading(String stones, String dead, boolean desktop, BlockPos counter,
                        int blackPrisoners, int whitePrisoners, GoAnalysis analysis) implements CustomPacketPayload {
    public static final Type<GoReading> TYPE = new Type<>(McGo.id("reading"));
    public static final StreamCodec<ByteBuf, GoReading> CODEC = StreamCodec.composite(
        ByteBufCodecs.STRING_UTF8, GoReading::stones, ByteBufCodecs.STRING_UTF8, GoReading::dead,
        ByteBufCodecs.BOOL, GoReading::desktop, BlockPos.STREAM_CODEC, GoReading::counter,
        ByteBufCodecs.VAR_INT, GoReading::blackPrisoners,
        ByteBufCodecs.VAR_INT, GoReading::whitePrisoners, GoAnalysis.CODEC, GoReading::analysis, GoReading::new
    );

    public static GoReading from(GoGame game, boolean desktop) {
        return from(game, desktop, BlockPos.ZERO);
    }

    static GoReading from(GoGame game, boolean desktop, BlockPos counter) {
        return new GoReading(game.boardData(), game.deadData(), desktop, counter,
            game.prisoners(GoGame.BLACK), game.prisoners(GoGame.WHITE), GoAnalysis.PENDING);
    }

    GoReading withAnalysis(GoAnalysis value) {
        return new GoReading(stones, dead, desktop, counter, blackPrisoners, whitePrisoners, value);
    }

    static void open(ServerPlayer player, GoGame game, boolean desktop, BlockPos source) {
        var reading = from(game, desktop, source);
        var analysis = GoScoring.request(game);
        if (analysis.isDone()) {
            ServerPlayNetworking.send(player, reading.withAnalysis(analysis.join()));
            return;
        }
        ServerPlayNetworking.send(player, reading);
        reading.updateWhenReady(player, analysis);
    }

    void updateWhenReady(ServerPlayer player, java.util.concurrent.CompletableFuture<GoAnalysis> result) {
        var level = player.level();
        result.thenAccept(value -> level.getServer().execute(() -> {
            if (player.level() == level && level.getPlayerByUUID(player.getUUID()) == player) {
                ServerPlayNetworking.send(player, new Update(withAnalysis(value)));
            }
        }));
    }

    public record Update(GoReading reading) implements CustomPacketPayload {
        public static final Type<Update> TYPE = new Type<>(McGo.id("reading_update"));
        public static final StreamCodec<ByteBuf, Update> CODEC = GoReading.CODEC.map(Update::new, Update::reading);
        @Override
        public Type<Update> type() { return TYPE; }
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
