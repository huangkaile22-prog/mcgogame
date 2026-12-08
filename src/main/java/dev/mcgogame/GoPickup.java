package dev.mcgogame;

import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;

public record GoPickup(Vec3 target, byte stone, float scale) implements CustomPacketPayload {
    public static final Type<GoPickup> TYPE = new Type<>(McGo.id("pickup"));
    public static final StreamCodec<ByteBuf, GoPickup> CODEC = StreamCodec.composite(
        Vec3.STREAM_CODEC, GoPickup::target,
        ByteBufCodecs.BYTE, GoPickup::stone,
        ByteBufCodecs.FLOAT, GoPickup::scale, GoPickup::new);

    @Override
    public Type<GoPickup> type() { return TYPE; }

    static void animate(ServerPlayer player, Vec3 target, byte stone, float scale) {
        if (ServerPlayNetworking.canSend(player, TYPE)) {
            ServerPlayNetworking.send(player, new GoPickup(target, stone, scale));
        }
        player.swing(InteractionHand.MAIN_HAND, true);
    }
}
