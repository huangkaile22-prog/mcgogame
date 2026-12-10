package dev.mcgogame;

import io.netty.buffer.ByteBuf;
import java.util.Base64;
import java.util.BitSet;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

public record GoScoreAnnounce(BlockPos counter, String stones, String dead, boolean announce) implements CustomPacketPayload {
    public static final Type<GoScoreAnnounce> TYPE = new Type<>(McGo.id("announce_score"));
    public static final StreamCodec<ByteBuf, GoScoreAnnounce> CODEC = StreamCodec.composite(
        BlockPos.STREAM_CODEC, GoScoreAnnounce::counter,
        ByteBufCodecs.stringUtf8(512), GoScoreAnnounce::stones,
        ByteBufCodecs.stringUtf8(64), GoScoreAnnounce::dead,
        ByteBufCodecs.BOOL, GoScoreAnnounce::announce, GoScoreAnnounce::new
    );

    public void publish(ServerPlayer player) {
        if (player.isSpectator() || !player.isWithinBlockInteractionRange(counter, 1)) return;
        GoBoard board = GoFurniture.boardForCounter(player.level(), counter);
        if (board == null || !board.game().boardData().equals(stones)) {
            GoFurniture.message(player, "score_refresh");
            return;
        }
        BitSet marked;
        try {
            marked = BitSet.valueOf(Base64.getDecoder().decode(dead));
        } catch (IllegalArgumentException invalid) {
            return;
        }
        if (marked.length() > board.game().points()) return;
        // Use authoritative stones and verify that the transmitted selection consists of whole groups.
        GoGame game = board.game();
        var position = GoScoring.copy(game, "");
        for (int point = marked.nextSetBit(0); point >= 0; point = marked.nextSetBit(point + 1)) {
            if (!position.dead(point) && !position.markForCounting(point)) return;
        }
        if (!position.deadData().equals(dead)) return;
        if (!announce) {
            GoReading.from(position, true, counter).updateWhenReady(player, GoScoring.request(position));
            return;
        }
        var level = player.level();
        var record = game.kifu();
        GoScoring.settle(position).thenAccept(result -> level.getServer().execute(() -> {
            if (player.level() != level || level.getPlayerByUUID(player.getUUID()) != player) return;
            if (GoFurniture.boardForCounter(level, counter) != board || board.game() != game
                || !game.boardData().equals(stones) || !game.kifu().equals(record)) {
                GoFurniture.message(player, "score_refresh");
            } else if (result.ready()) {
                level.getServer().getPlayerList().broadcastSystemMessage(result.settlement(), false);
            } else {
                GoFurniture.message(player, "score_unavailable");
            }
        }));
    }

    @Override
    public Type<GoScoreAnnounce> type() { return TYPE; }
}
