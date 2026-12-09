package dev.mcgogame;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public record GoKifu(String initial, int firstTurn, int initialPasses, List<Integer> moves, int tile, int size) {
    public GoKifu(String initial, int firstTurn, int initialPasses, List<Integer> moves, int tile) {
        this(initial, firstTurn, initialPasses, moves, tile, GoGame.SIZE);
    }
    public GoKifu(String initial, int firstTurn, int initialPasses, List<Integer> moves) {
        this(initial, firstTurn, initialPasses, moves, 0);
    }
    public static final Codec<GoKifu> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.STRING.fieldOf("initial").forGetter(GoKifu::initial),
        Codec.intRange(1, 2).fieldOf("first_turn").forGetter(GoKifu::firstTurn),
        Codec.intRange(0, 2).optionalFieldOf("initial_passes", 0).forGetter(GoKifu::initialPasses),
        Codec.INT.listOf().fieldOf("moves").forGetter(GoKifu::moves),
        Codec.intRange(0, 38).optionalFieldOf("tile", 0).forGetter(GoKifu::tile),
        Codec.INT.optionalFieldOf("size", GoGame.SIZE).validate(size -> size == 9 || size == 13 || size == 19
            ? com.mojang.serialization.DataResult.success(size)
            : com.mojang.serialization.DataResult.error(() -> "Unsupported Go board size: " + size)).forGetter(GoKifu::size)
    ).apply(instance, GoKifu::new));

    public static final StreamCodec<ByteBuf, GoKifu> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.STRING_UTF8, GoKifu::initial,
        ByteBufCodecs.VAR_INT, GoKifu::firstTurn,
        ByteBufCodecs.VAR_INT, GoKifu::initialPasses,
        ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), GoKifu::moves,
        ByteBufCodecs.VAR_INT, GoKifu::tile,
        ByteBufCodecs.VAR_INT, GoKifu::size, GoKifu::new
    );

    public GoGame start() {
        GoGame game = new GoGame(size);
        game.load(initial, List.of(), "", firstTurn, initialPasses == 2 ? GoGame.Phase.SCORING : GoGame.Phase.PLAY,
            initialPasses, 0);
        return game;
    }

    public static void replay(GoGame game, int entry) {
        if (entry < 0) game.take(-1 - entry);
        else if (entry == 0) game.pass(game.turn());
        else if (entry == 1) game.resume(game.turn());
        else {
            int move = entry - 2;
            int point = move / GoGame.PALETTE_SIZE;
            byte stone = (byte) (move % GoGame.PALETTE_SIZE);
            game.play(point, stone, GoGame.color(stone));
        }
    }

    public GoGame lastPosition() {
        GoGame game = start();
        moves.forEach(move -> replay(game, move));
        return game;
    }
}
