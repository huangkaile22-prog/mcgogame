package dev.mcgogame;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

final class GoGomokuBlock extends BaseEntityBlock {
    private static final VoxelShape SHAPE = box(0, 0, 0, 16, 3, 16);

    GoGomokuBlock(Properties properties) { super(properties); }

    @Override
    protected MapCodec<GoGomokuBlock> codec() { return simpleCodec(GoGomokuBlock::new); }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new GoGomoku(pos, state); }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level world, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(world.getBlockEntity(pos) instanceof GoGomoku board)) return InteractionResult.PASS;
        if (stack.is(McGo.CLEANER)) {
            if (world instanceof ServerLevel server) {
                board.reset(server);
                GoFurniture.sound(world, pos, SoundEvents.BRUSH_GENERIC);
                GoFurniture.message(player, "gomoku_black_turn");
            }
            return InteractionResult.SUCCESS;
        }
        if (stack.isEmpty()) return InteractionResult.TRY_WITH_EMPTY_HAND;
        byte stone = McGo.stone(stack);
        if (stone == 0 || hit.getDirection() != Direction.UP) return InteractionResult.PASS;
        if (player instanceof ServerPlayer serverPlayer) {
            int point = board.point(hit.getLocation());
            if (board.finished()) {
                GoFurniture.message(serverPlayer, "gomoku_finished");
            } else if (GoGame.color(stone) != board.turn()) {
                GoFurniture.message(serverPlayer, turnMessage(board.turn()));
            } else if (board.place(point, stone)) {
                stack.shrink(1);
                serverPlayer.swing(hand, true);
                GoStonePlacement.send(serverPlayer, board, point, stone, hand, false);
                if (board.finished()) {
                    String result = switch (board.winner()) {
                        case GoGame.BLACK -> "gomoku_black_wins";
                        case GoGame.WHITE -> "gomoku_white_wins";
                        default -> "gomoku_draw";
                    };
                    for (ServerPlayer observer : serverPlayer.level().players()) {
                        if (observer.distanceToSqr(pos.getCenter()) <= 32 * 32) {
                            observer.sendSystemMessage(Component.translatable("mcgogame." + result));
                        }
                    }
                } else GoFurniture.message(serverPlayer, turnMessage(board.turn()));
            } else GoFurniture.message(serverPlayer, "occupied");
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (!(world.getBlockEntity(pos) instanceof GoGomoku board) || !player.getMainHandItem().isEmpty()
            || McGo.stone(player.getOffhandItem()) != 0) return InteractionResult.PASS;
        if (player instanceof ServerPlayer serverPlayer) {
            if (board.finished() && player.isShiftKeyDown() && world instanceof ServerLevel server) {
                board.reset(server);
                GoFurniture.message(serverPlayer, "gomoku_black_turn");
            } else {
                int point = board.point(hit.getLocation());
                byte stone = hit.getDirection() == Direction.UP ? board.take(point) : 0;
                if (stone != 0) {
                    player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(McGo.stoneItem(stone)));
                    GoPickup.animate(serverPlayer, board.surface(point, GoBoard.HEIGHT + .013), stone, board.stoneScale());
                    GoStonePlacement.send(serverPlayer, board, point, stone, InteractionHand.MAIN_HAND, true);
                }
                GoFurniture.message(serverPlayer, board.finished() ? "gomoku_finished" : turnMessage(board.turn()));
            }
        }
        return InteractionResult.SUCCESS;
    }

    private static String turnMessage(int color) {
        return color == GoGame.BLACK ? "gomoku_black_turn" : "gomoku_white_turn";
    }
}
