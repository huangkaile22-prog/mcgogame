package dev.mcgogame;

import com.mojang.serialization.MapCodec;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class GoFurniture extends Block {
    public enum Kind { BOARD, BIG_BOARD, GIANT_BOARD, GRAND_BOARD, WALL_BOARD, BOWL, COUNTER, CUSHION }

    private static final VoxelShape BOARD_SHAPE = box(0, 0, 0, 16, 3, 16);
    private static final VoxelShape[] WALL_SHAPES = {
        box(0, 0, 0, 16, 16, 3), box(13, 0, 0, 16, 16, 16),
        box(0, 0, 13, 16, 16, 16), box(0, 0, 0, 3, 16, 16)
    };
    private static final VoxelShape BOWL_SHAPE = box(3, 0, 3, 13, 6, 13);
    private static final VoxelShape COUNTER_SHAPE = box(2, 0, 3, 14, 13, 13);
    private final Kind kind;
    private final int roads;

    static int boardRoads(BlockState state) {
        return state.getBlock() instanceof GoFurniture furniture ? furniture.roads : GoGame.SIZE;
    }
    private static final IntegerProperty PART = IntegerProperty.create("part", 0, 8);

    // Plain furniture (cushions and counters) has no block entity. Advertising one
    // makes chunk loading try to restore a nonexistent entity at every seat.
    static class Stored extends GoFurniture implements EntityBlock {
        Stored(Properties properties, Kind kind) { this(properties, kind, GoGame.SIZE); }

        Stored(Properties properties, Kind kind, int roads) { super(properties, kind, roads); }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return createStorage(pos, state);
        }
    }

    static final class Grand extends Stored {
        private static final IntegerProperty GRAND_PART = IntegerProperty.create("part", 0, 24);

        Grand(Properties properties) { super(properties, Kind.GRAND_BOARD); }

        @Override
        IntegerProperty partProperty() { return GRAND_PART; }

        @Override
        protected MapCodec<Grand> codec() { return simpleCodec(Grand::new); }
    }

    IntegerProperty partProperty() { return PART; }

    public GoFurniture(Properties properties, Kind kind) {
        this(properties, kind, GoGame.SIZE);
    }

    GoFurniture(Properties properties, Kind kind, int roads) {
        super(properties);
        this.roads = roads;
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH).setValue(partProperty(), 0));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return simpleCodec(properties -> this instanceof Stored ? new Stored(properties, kind, roads)
            : new GoFurniture(properties, kind, roads));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.HORIZONTAL_FACING, partProperty());
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        if (kind == Kind.WALL_BOARD) {
            Direction face = context.getClickedFace();
            if (!face.getAxis().isHorizontal()) return null;
            BlockState state = defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, face);
            return state.canSurvive(context.getLevel(), context.getClickedPos()) ? state : null;
        }
        if (isMultiblock()) {
            Level world = context.getLevel();
            for (int part = 1; part < span() * span(); part++) {
                BlockPos pos = context.getClickedPos().offset(partOffset(part));
                if (!world.isInWorldBounds(pos) || !world.getWorldBorder().isWithinBounds(pos)
                    || !world.getBlockState(pos).isAir()) return null;
            }
            return defaultBlockState();
        }
        return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, context.getHorizontalDirection());
    }

    @Override
    protected boolean canSurvive(BlockState state, net.minecraft.world.level.LevelReader world, BlockPos pos) {
        Direction face = boardFace(state);
        BlockPos support = pos.relative(face.getOpposite());
        return kind != Kind.WALL_BOARD || world.getBlockState(support).isFaceSturdy(world, support, face);
    }

    @Override
    protected BlockState updateShape(BlockState state, net.minecraft.world.level.LevelReader world,
        net.minecraft.world.level.ScheduledTickAccess ticks, BlockPos pos, Direction side,
        BlockPos neighbor, BlockState neighborState, net.minecraft.util.RandomSource random) {
        if (kind == Kind.WALL_BOARD && side == boardFace(state).getOpposite() && !state.canSurvive(world, pos))
            return Blocks.AIR.defaultBlockState();
        return super.updateShape(state, world, ticks, pos, side, neighbor, neighborState, random);
    }

    static Direction boardFace(BlockState state) {
        return state.getBlock() instanceof GoFurniture block && block.kind == Kind.WALL_BOARD
            ? state.getValue(BlockStateProperties.HORIZONTAL_FACING) : Direction.UP;
    }

    static int boardSpan(BlockState state) {
        return state.getBlock() instanceof GoFurniture block ? block.span() : 1;
    }

    private int span() {
        return switch (kind) {
            case BIG_BOARD -> 2;
            case GIANT_BOARD -> 3;
            case GRAND_BOARD -> 5;
            default -> 1;
        };
    }

    private boolean isMultiblock() { return span() > 1; }

    private BlockPos partOffset(int part) {
        return new BlockPos(part % span(), 0, part / span());
    }

    private int part(BlockState state) {
        return span() >= 3 ? state.getValue(partProperty())
            : state.getValue(BlockStateProperties.HORIZONTAL_FACING).get2DDataValue() ^ 2;
    }

    private BlockState partState(int part) {
        if (span() >= 3) return defaultBlockState().setValue(partProperty(), part);
        return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.from2DDataValue(part ^ 2));
    }

    public static GoBoard boardAt(Level world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (!(state.getBlock() instanceof GoFurniture block)) return null;
        if (block.isMultiblock()) {
            pos = pos.subtract(block.partOffset(block.part(state)));
            if (!world.getBlockState(pos).is(block)) return null;
        }
        return world.getBlockEntity(pos) instanceof GoBoard board ? board : null;
    }

    @Override
    public void setPlacedBy(Level world, BlockPos pos, BlockState state,
                            net.minecraft.world.entity.LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(world, pos, state, placer, stack);
        if (isMultiblock() && !world.isClientSide()) {
            for (int part = 1; part < span() * span(); part++) {
                world.setBlock(pos.offset(partOffset(part)),
                    partState(part), UPDATE_ALL);
            }
        }
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel world, BlockPos pos, boolean moved) {
        super.affectNeighborsAfterRemoval(state, world, pos, moved);
        if (!isMultiblock()) return;
        int part = part(state);
        if (part != 0) {
            BlockPos anchor = pos.subtract(partOffset(part));
            if (world.getBlockState(anchor).equals(defaultBlockState())) world.destroyBlock(anchor, true);
            return;
        }
        for (int other = 1; other < span() * span(); other++) {
            BlockPos member = pos.offset(partOffset(other));
            if (world.getBlockState(member).equals(partState(other))) {
                world.setBlock(member, Blocks.AIR.defaultBlockState(), UPDATE_ALL);
            }
        }
    }

    @Override
    public BlockState playerWillDestroy(Level world, BlockPos pos, BlockState state, Player player) {
        BlockState result = super.playerWillDestroy(world, pos, state, player);
        if (!world.isClientSide() && player.isCreative() && isMultiblock()) {
            int part = part(state);
            if (part != 0) {
                BlockPos anchor = pos.subtract(partOffset(part));
                if (world.getBlockState(anchor).equals(defaultBlockState())) world.removeBlock(anchor, false);
            }
        }
        return result;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return switch (kind) {
            case BOARD, BIG_BOARD, GIANT_BOARD, GRAND_BOARD -> BOARD_SHAPE;
            case WALL_BOARD -> WALL_SHAPES[boardFace(state).get2DDataValue()];
            case BOWL -> BOWL_SHAPE;
            case CUSHION -> box(1, 0, 1, 15, 5, 15);
            case COUNTER -> COUNTER_SHAPE;
        };
    }

    final BlockEntity createStorage(BlockPos pos, BlockState state) {
        return switch (kind) {
            case BOARD, WALL_BOARD -> new GoBoard(pos, state);
            case BIG_BOARD, GIANT_BOARD, GRAND_BOARD -> part(state) == 0
                ? new GoBoard(pos, state) : null;
            case BOWL -> new GoBowl(pos, state);
            case COUNTER, CUSHION -> null;
        };
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level world, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        byte stone = McGo.stone(stack);
        boolean viewer = stack.is(McGo.VIEWER);
        boolean fullRecord = stack.is(McGo.KIFU_RECORDER);
        boolean recorder = fullRecord || stack.is(McGo.RECORDER);
        if (kind == Kind.COUNTER || kind == Kind.CUSHION) return InteractionResult.TRY_WITH_EMPTY_HAND;
        if (kind == Kind.BOWL && stone == 0) {
            return stack.isEmpty() ? InteractionResult.TRY_WITH_EMPTY_HAND : InteractionResult.PASS;
        }
        if ((kind == Kind.BOARD || kind == Kind.WALL_BOARD || isMultiblock()) && stone == 0 && !viewer && !recorder && !stack.is(McGo.CLEANER)) {
            if (stack.isEmpty() && boardAt(world, pos) instanceof GoBoard board) {
                if (hand == InteractionHand.MAIN_HAND && player.getOffhandItem().isEmpty() && !player.isShiftKeyDown())
                    return InteractionResult.TRY_WITH_EMPTY_HAND;
                if (hit.getDirection() == boardFace(state)) {
                    int point = board.point(hit.getLocation());
                    if (point >= 0 && board.game().at(point) != 0) return InteractionResult.TRY_WITH_EMPTY_HAND;
                }
            }
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            if (world.getBlockEntity(pos) instanceof GoBowl bowl) {
                int added = bowl.put(stack, stone);
                message(player, added == 0 ? "bowl_full" : "bowl_put", added, bowl.size());
                if (added > 0) sound(world, pos, SoundEvents.WOODEN_BUTTON_CLICK_ON);
            } else if (boardAt(world, pos) instanceof GoBoard board) {
                if (stack.is(McGo.CLEANER)) {
                    if (board.robot() != null) {
                        message(player, "robot_reserved");
                        return InteractionResult.CONSUME;
                    }
                    if (board.elder() != null) {
                        board.elder().tellCheating(serverPlayer);
                        message(player, "rank_board_reserved");
                        return InteractionResult.CONSUME;
                    }
                    board.clear();
                    sound(world, pos, SoundEvents.BRUSH_GENERIC);
                } else if (viewer) {
                    GoReading.open(serverPlayer, board.game(), false, board.getBlockPos());
                } else if (recorder) {
                    int tile = 0;
                    if (!fullRecord && board.span() > 1) {
                        BlockPos offset = pos.subtract(board.getBlockPos());
                        tile = GoKifuMap.firstTile(board.span()) + offset.getX() + board.span() * offset.getZ();
                    }
                    stack.set(McGo.KIFU, fullRecord ? board.game().kifu() : GoKifuMap.snapshot(board.game(), tile));
                    if (tile == 0) message(player, fullRecord ? "kifu_saved" : "snapshot_saved");
                    else message(player, "kifu_saved_tile", Component.translatable("mcgogame.kifu_tile_" + tile));
                } else if (hit.getDirection() == boardFace(state)) {
                    board.play(serverPlayer, stack, board.point(hit.getLocation()), hand);
                }
            }
        }
        return InteractionResult.CONSUME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer) {
            if (kind == Kind.CUSHION) {
                GoSeat.sit(serverPlayer, pos);
            } else if (kind == Kind.COUNTER) {
                GoBoard board = boardForCounter(world, pos);
                if (board == null) {
                    message(player, "counter_no_board");
                } else {
                    GoReading.open(serverPlayer, board.game(), true, pos);
                }
            } else if (world.getBlockEntity(pos) instanceof GoBowl bowl && player.getMainHandItem().isEmpty()) {
                ItemStack taken = bowl.peek(0);
                if (taken.isEmpty()) {
                    message(player, "bowl_empty");
                } else {
                    byte stone = McGo.stone(taken);
                    // The bowl renderer places its topmost stone in cell six.
                    var target = net.minecraft.world.phys.Vec3.atLowerCornerOf(pos)
                        .add(.545, GoBowl.surface(bowl.size()) + .04, .455);
                    bowl.removeOne(stone);
                    player.setItemInHand(InteractionHand.MAIN_HAND, taken);
                    GoPickup.animate(serverPlayer, target, stone, .092f);
                    message(player, "bowl_take", bowl.size());
                    sound(world, pos, SoundEvents.WOODEN_BUTTON_CLICK_OFF);
                }
            } else if (boardAt(world, pos) instanceof GoBoard board) {
                if (player.getMainHandItem().isEmpty()) {
                    if (!player.isShiftKeyDown() && player.getOffhandItem().isEmpty() && GoSpirit.requestNearby(serverPlayer, board))
                        return InteractionResult.CONSUME;
                    if (hit.getDirection() == boardFace(state)) board.take(serverPlayer, board.point(hit.getLocation()));
                }
            }
        }
        return InteractionResult.CONSUME;
    }

    static GoBoard boardForCounter(Level world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        if (!(state.getBlock() instanceof GoFurniture furniture) || furniture.kind != Kind.COUNTER) return null;
        BlockPos front = pos.relative(state.getValue(BlockStateProperties.HORIZONTAL_FACING));
        return boardAt(world, front);
    }

    static void dropStones(ServerLevel world, BlockPos pos, int[] counts) {
        for (byte stone = 1; stone < counts.length; stone++) {
            for (int remaining = counts[stone]; remaining > 0; remaining -= 64) {
                popResource(world, pos, new ItemStack(McGo.stoneItem(stone), Math.min(64, remaining)));
            }
        }
    }

    static void sound(Level world, BlockPos pos, net.minecraft.sounds.SoundEvent event) {
        world.playSound(null, pos, event, SoundSource.BLOCKS, .4f, 1.3f);
    }

    static void message(Player player, String key, Object... arguments) {
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.sendOverlayMessage(Component.translatable("mcgogame." + key, arguments));
        }
    }
}
