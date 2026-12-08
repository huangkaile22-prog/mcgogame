package dev.mcgogame;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class GoTurnBell extends Block {
    public static final BooleanProperty WHITE_TURN = BooleanProperty.create("white_turn");
    private static final VoxelShape SHAPE = Shapes.or(
        box(1.5, 0, 1.5, 14.5, 2.75, 14.5),
        box(3, 2.75, 3, 13, 5.8, 13),
        box(4.1, 5.8, 4.1, 11.9, 8.1, 11.9),
        box(5, 8.1, 5, 11, 9.7, 11),
        box(6.1, 9.7, 6.1, 9.9, 12, 9.9));

    public GoTurnBell(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(WHITE_TURN, false));
    }

    @Override
    protected MapCodec<GoTurnBell> codec() {
        return simpleCodec(GoTurnBell::new);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(WHITE_TURN);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                           Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (stack.isEmpty()) return InteractionResult.TRY_WITH_EMPTY_HAND;
        return ring(level, pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                Player player, BlockHitResult hit) {
        return ring(level, pos, state);
    }

    private static InteractionResult ring(Level level, BlockPos pos, BlockState state) {
        if (level instanceof ServerLevel serverLevel) {
            boolean white = !state.getValue(WHITE_TURN);
            setTurn(serverLevel, pos, white, true);
            String key = white ? "mcgogame.turn_bell_white" : "mcgogame.turn_bell_black";
            serverLevel.getServer().getPlayerList().broadcastSystemMessage(Component.translatable(key), false);
        }
        return InteractionResult.SUCCESS;
    }

    static void setTurn(ServerLevel world, BlockPos pos, boolean white, boolean chime) {
        BlockState state = world.getBlockState(pos);
        if (!(state.getBlock() instanceof GoTurnBell)) return;
        if (state.getValue(WHITE_TURN) != white) world.setBlockAndUpdate(pos, state.setValue(WHITE_TURN, white));
        if (chime) world.playSound(null, pos, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, .85f, 1f);
    }
}
