package dev.mcgogame;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

public record GoElderDialogue(int elder, int revision, int status, int rank) implements CustomPacketPayload {
    public static final int MATCH = 0, RESTING = 1, READY = 2, RESERVED = 3, ANGRY = 4, EXHIBITION = 5, ARRIVING = 6;
    public static final Type<GoElderDialogue> TYPE = new Type<>(McGo.id("elder_dialogue"));
    public static final StreamCodec<ByteBuf, GoElderDialogue> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, GoElderDialogue::elder, ByteBufCodecs.VAR_INT, GoElderDialogue::revision,
        ByteBufCodecs.VAR_INT, GoElderDialogue::status, ByteBufCodecs.VAR_INT, GoElderDialogue::rank, GoElderDialogue::new);

    @Override
    public Type<GoElderDialogue> type() { return TYPE; }

    public record Choice(int elder, int revision, int action) implements CustomPacketPayload {
        public static final int COUNT = 0, RESIGN = 1, INVITE = 2, PASS = 3;
        public static final Type<Choice> TYPE = new Type<>(McGo.id("elder_choice"));
        public static final StreamCodec<ByteBuf, Choice> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Choice::elder, ByteBufCodecs.VAR_INT, Choice::revision,
            ByteBufCodecs.VAR_INT, Choice::action, Choice::new);

        @Override
        public Type<Choice> type() { return TYPE; }

        public void apply(ServerPlayer player) {
            if (player.isSpectator() || !player.isAlive()
                || !(player.level().getEntity(elder) instanceof GoElder target) || !target.isAlive()
                || !player.isWithinEntityInteractionRange(target, 0)) return;
            target.choose(player, revision, action);
        }
    }
}
