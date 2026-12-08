package dev.mcgogame;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

public record GoRobotControl(BlockPos pos, int session, int option) implements CustomPacketPayload {
    public static final int PASS = 3, STOP = 4;
    public static final Type<GoRobotControl> TYPE = new Type<>(McGo.id("robot_control"));
    public static final StreamCodec<ByteBuf, GoRobotControl> CODEC = StreamCodec.composite(
        BlockPos.STREAM_CODEC, GoRobotControl::pos, ByteBufCodecs.VAR_INT, GoRobotControl::session,
        ByteBufCodecs.VAR_INT, GoRobotControl::option, GoRobotControl::new);

    @Override
    public Type<GoRobotControl> type() { return TYPE; }

    void apply(ServerPlayer player) {
        var world = player.level();
        if (player.isSpectator() || !player.isAlive() || !player.isWithinBlockInteractionRange(pos, 0)
            || !player.mayInteract(world, pos) || !world.isLoaded(pos)) return;
        if (world.getBlockEntity(pos) instanceof GoRobot robot) robot.control(player, session, option);
    }

    public record Menu(BlockPos pos, int session, int status) implements CustomPacketPayload {
        public static final int IDLE = 0, PLAYER = 1, BUSY = 2;
        public static final Type<Menu> TYPE = new Type<>(McGo.id("robot_menu"));
        public static final StreamCodec<ByteBuf, Menu> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, Menu::pos, ByteBufCodecs.VAR_INT, Menu::session,
            ByteBufCodecs.VAR_INT, Menu::status, Menu::new);

        @Override
        public Type<Menu> type() { return TYPE; }
    }
}
