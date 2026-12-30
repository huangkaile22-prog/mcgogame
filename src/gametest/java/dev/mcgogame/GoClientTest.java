package dev.mcgogame;

import java.util.concurrent.atomic.AtomicReference;
import dev.mcgogame.client.GoAvatarPose;
import dev.mcgogame.client.GoSpiritHints;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class GoClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        dev.mcgogame.client.GoHandMotionTest.check();
        AtomicReference<String> settlement = new AtomicReference<>();
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (message.getString().startsWith("Unfinished board. Settled by position estimate:")) {
                settlement.set(message.getString());
            }
        });
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientLevel().waitForChunksRender();
            AtomicReference<BlockPos> center = new AtomicReference<>();
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var level = player.level();
                BlockPos board = player.blockPosition().atY(120);
                center.set(board);
                for (BlockPos floor : BlockPos.betweenClosed(board.offset(-2, -1, -2), board.offset(2, -1, 2))) {
                    level.setBlockAndUpdate(floor, Blocks.SMOOTH_STONE.defaultBlockState());
                }
                level.setBlockAndUpdate(board, BuiltInRegistries.BLOCK.getValue(McGo.id("oak_go_board")).defaultBlockState());
                level.setBlockAndUpdate(board.north().east(),
                    BuiltInRegistries.BLOCK.getValue(McGo.id("spruce_go_bowl")).defaultBlockState());
                level.setBlockAndUpdate(board.east(), BuiltInRegistries.BLOCK.getValue(McGo.id("go_counter"))
                    .defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST));
                GoBowl bowl = (GoBowl) level.getBlockEntity(board.north().east());
                bowl.put(new ItemStack(McGo.stoneItem((byte) 7), 6), (byte) 7);
                player.teleportTo(board.getX() + .5, board.getY(), board.getZ() - 1.5);
                player.getInventory().setItem(8, new ItemStack(McGo.CLEANER));
                player.getInventory().setItem(1, new ItemStack(McGo.VIEWER));
                player.getInventory().setItem(2, new ItemStack(McGo.stoneItem((byte) 10), 2));
                player.getInventory().setItem(3, new ItemStack(McGo.RECORDER));
                player.getInventory().setItem(4, new ItemStack(McGo.RECORD));
                player.getInventory().setSelectedSlot(0);
            });
            BlockPos board = center.get();
            context.waitFor(client -> client.player != null && client.player.getY() >= 119
                && client.level.getBlockEntity(board) instanceof GoBoard);
            context.waitTicks(5);
            use(context, board, GoBoard.HEIGHT);
            context.runOnClient(client -> {
                client.player.setYRot(0);
                client.player.setXRot(36);
            });
            use(context, board.north().east(), .375);
            context.waitFor(client -> McGo.stone(client.player.getMainHandItem()) == 7);
            context.takeScreenshot("go-bowl-pickup");
            context.waitTicks(20);
            context.takeScreenshot("go-held-stone");
            use(context, board, GoBoard.HEIGHT);
            context.waitFor(client -> ((GoBoard) client.level.getBlockEntity(board)).game().lastPlacedPoint() == 180);
            context.waitTicks(9);
            context.runOnClient(client -> {
                client.player.getInventory().setSelectedSlot(2);
                Vec3 point = Vec3.atLowerCornerOf(board).add(GoBoard.x(181), GoBoard.HEIGHT, GoBoard.z(181));
                client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(point, Direction.UP, board, false));
            });
            context.waitFor(client -> ((GoBoard) client.level.getBlockEntity(board)).game().lastPlacedPoint() == 181);
            context.runOnClient(client -> {
                client.player.getInventory().setSelectedSlot(5);
                Vec3 point = Vec3.atLowerCornerOf(board).add(GoBoard.x(181), GoBoard.HEIGHT, GoBoard.z(181));
                client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(point, Direction.UP, board, false));
            });
            context.waitFor(client -> McGo.stone(client.player.getMainHandItem()) == 10
                && ((GoBoard) client.level.getBlockEntity(board)).game().lastPlacedPoint() == -1);
            context.takeScreenshot("go-board-pickup");
            context.waitTicks(20);
            context.runOnClient(client -> {
                Vec3 point = Vec3.atLowerCornerOf(board).add(GoBoard.x(181), GoBoard.HEIGHT, GoBoard.z(181));
                client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(point, Direction.UP, board, false));
            });
            context.waitFor(client -> ((GoBoard) client.level.getBlockEntity(board)).game().lastPlacedPoint() == 181);
            world.getServer().runOnServer(server -> {
                var level = server.getPlayerList().getPlayers().getFirst().level();
                GoBoard counted = (GoBoard) level.getBlockEntity(board);
                for (int point : new int[] {3, 22, 41, 60, 59, 58, 57}) {
                    counted.game().play(point, (byte) 7, GoGame.BLACK);
                    counted.game().play(GoGame.POINTS - 1 - point, (byte) 10, GoGame.WHITE);
                }
                counted.sync();
            });
            context.waitFor(client -> ((GoBoard) client.level.getBlockEntity(board)).game().at(3) == 7);
            context.runOnClient(client -> client.player.getInventory().setSelectedSlot(1));
            use(context, board, GoBoard.HEIGHT);
            context.waitFor(client -> client.screen != null
                && client.screen.getTitle().getString().equals("Handheld Go Counter"));
            context.takeScreenshot("go-counter");
            context.runOnClient(client -> client.setScreen(null));
            for (int count = 0; count < 2; count++) {
                use(context, board.east(), .75);
                context.waitFor(client -> client.screen != null
                    && client.screen.getTitle().getString().equals("Go Scoring Station"));
                if (count == 0) {
                    context.takeScreenshot("go-desktop-scoring");
                    context.waitFor(client -> client.screen != null && client.screen.children().stream()
                        .anyMatch(widget -> widget instanceof net.minecraft.client.gui.components.Button button
                            && button.active && button.getMessage().getString().equals("Announce Result")), 600);
                    context.clickScreenButton("Announce Result");
                    context.waitFor(client -> settlement.get() != null);
                    context.takeScreenshot("go-katago-scoring");
                }
                context.runOnClient(client -> client.setScreen(null));
            }
            context.runOnClient(client -> client.player.getInventory().setSelectedSlot(3));
            use(context, board, GoBoard.HEIGHT);
            context.waitFor(client -> client.player.getMainHandItem().has(McGo.KIFU));
            context.runOnClient(client -> client.gameMode.useItem(client.player, InteractionHand.MAIN_HAND));
            context.waitFor(client -> client.player.containerMenu instanceof GoRecorderMenu);
            context.runOnClient(client -> client.gameMode.handleContainerInput(client.player.containerMenu.containerId, 32, 0,
                ContainerInput.QUICK_MOVE, client.player));
            context.waitFor(client -> client.player.containerMenu.getSlot(0).hasItem());
            context.takeScreenshot("go-blank-record-model");
            context.clickScreenButton("Write Position Map");
            context.waitFor(client -> client.player.containerMenu.getSlot(0).getItem().has(McGo.KIFU));
            context.takeScreenshot("go-record-writer");
            context.runOnClient(client -> client.player.closeContainer());
            world.getServer().runOnServer(server -> {
                var inventory = server.getPlayerList().getPlayers().getFirst().getInventory();
                inventory.setItem(3, new ItemStack(McGo.KIFU_RECORDER));
                inventory.setItem(6, new ItemStack(McGo.KIFU_PAPER));
            });
            context.waitFor(client -> client.player.getMainHandItem().is(McGo.KIFU_RECORDER));
            use(context, board, GoBoard.HEIGHT);
            context.waitFor(client -> client.player.getMainHandItem().has(McGo.KIFU)
                && !client.player.getMainHandItem().get(McGo.KIFU).moves().isEmpty());
            context.runOnClient(client -> client.gameMode.useItem(client.player, InteractionHand.MAIN_HAND));
            context.waitFor(client -> client.player.containerMenu instanceof GoRecorderMenu);
            context.runOnClient(client -> client.gameMode.handleContainerInput(client.player.containerMenu.containerId, 34, 0,
                ContainerInput.QUICK_MOVE, client.player));
            context.waitFor(client -> client.player.containerMenu.getSlot(0).getItem().is(McGo.KIFU_PAPER));
            context.clickScreenButton("Write Game Record");
            context.waitFor(client -> client.player.containerMenu.getSlot(0).getItem().has(McGo.KIFU));
            context.runOnClient(client -> client.player.closeContainer());
            context.runOnClient(client -> client.player.getInventory().setSelectedSlot(8));
            use(context, board, GoBoard.HEIGHT);
            context.waitFor(client -> ((GoBoard) client.level.getBlockEntity(board)).game().lastPlacedPoint() == -1);
            context.waitFor(client -> client.player.getInventory().getNonEquipmentItems().stream()
                .anyMatch(stack -> stack.is(McGo.KIFU_PAPER) && stack.has(McGo.KIFU)));
            context.runOnClient(client -> {
                var inventory = client.player.getInventory();
                for (int slot = 0; slot < 9; slot++) {
                    if (inventory.getItem(slot).is(McGo.KIFU_PAPER) && inventory.getItem(slot).has(McGo.KIFU)) {
                        inventory.setSelectedSlot(slot);
                        break;
                    }
                }
            });
            context.waitFor(client -> net.minecraft.world.item.MapItem.getSavedData(client.player.getMainHandItem(), client.level) != null);
            context.waitTicks(12);
            context.takeScreenshot("go-kifu-held-map");
            context.runOnClient(client -> client.gameMode.useItem(client.player, InteractionHand.MAIN_HAND));
            context.waitFor(client -> client.screen != null && client.screen.getTitle().getString().equals("Go Game Record"));
            context.takeScreenshot("go-kifu-replay");
            context.runOnClient(client -> client.setScreen(null));
            context.getInput().holdKeyFor(options -> options.keyShift, 2);
            context.waitFor(client -> !(client.player.getVehicle() instanceof GoSeat));
            context.getInput().holdKey(options -> options.keyShift);
            context.waitFor(client -> client.player.isShiftKeyDown());
            use(context, board.north().east(), .375);
            context.waitFor(client -> ((GoBowl) client.level.getBlockEntity(board.north().east())).size() == 0);
            context.getInput().releaseKey(options -> options.keyShift);
            testLargeBoard(context, world, board.south(7));
            testDisplayAndElder(context, world, board.south(14));
            testMetalBoards(context, world, board.south(24));
            testTurnBell(context, world, board.south(36));
            testRobotAndPracticeGear(context, world, board.south(44));
            testMatchDirector(context, world, board.south(70));
            var guest = testObserverAndNigiri(context, world, board.south(100));
            testFoldingFan(context, world, board.south(100), guest);
            testSpiritBoards(context, world, board.south(130), guest);
            world.getServer().runOnServer(server -> server.getPlayerList().remove(guest));
            testCompactBoardsAndGomoku(context, world, board.south(145));
            testLargeNinePlacement(context, world, board.south(157));
            testBoardMaker(context, world, board.south(150));
        }
    }

    private static void testLargeBoard(ClientGameTestContext context, TestSingleplayerContext world, BlockPos origin) {
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var level = player.level();
            for (BlockPos floor : BlockPos.betweenClosed(origin.offset(-2, -1, -2), origin.offset(3, -1, 3))) {
                level.setBlockAndUpdate(floor, Blocks.SMOOTH_STONE.defaultBlockState());
            }
            level.setBlockAndUpdate(origin.north(), McGo.CUSHION.defaultBlockState());
            player.teleportTo(origin.getX() + 1, origin.getY(), origin.getZ() - 1.5);
            player.getInventory().setItem(5, new ItemStack(BuiltInRegistries.ITEM.getValue(McGo.id("oak_big_go_board"))));
            player.getInventory().setItem(6, ItemStack.EMPTY);
            player.getInventory().setItem(7, new ItemStack(McGo.stoneItem((byte) 9), 12));
        });
        context.waitFor(client -> client.player.getZ() > origin.getZ() - 2);
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(5));
        use(context, origin.below(), 1);
        BlockPos near = origin.east();
        BlockPos far = origin.east().south();
        context.waitFor(client -> GoFurniture.boardAt(client.level, far) != null);
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(6));
        use(context, origin.north(), 5/16.0);
        context.waitFor(client -> client.player.getVehicle() instanceof GoSeat seat && seat.board().equals(origin.north()));
            context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
            context.waitTicks(12);
            context.takeScreenshot("go-third-person-seated");
            context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        context.waitTicks(9);
        context.runOnClient(client -> { client.player.setYRot(-17); client.player.setXRot(39); });
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(7));
        use(context, far, GoBoard.HEIGHT);
        int point = 14 + 14 * GoGame.SIZE;
        context.waitFor(client -> GoFurniture.boardAt(client.level, far).game().at(point) == 9);
        context.waitTicks(16);
        context.takeScreenshot("go-large-board");
        context.getInput().holdKeyFor(options -> options.keyShift, 2);
        context.waitFor(client -> !(client.player.getVehicle() instanceof GoSeat));
        BlockPos upperLeft = origin.offset(1, 2, 3);
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var level = player.level();
            GoGame sample = new GoGame();
            sample.play(180, (byte) 1, GoGame.BLACK);
            sample.play(60, (byte) 2, GoGame.WHITE);
            sample.play(300, (byte) 1, GoGame.BLACK);
            for (int tile = 1; tile <= 4; tile++) {
                BlockPos pos = upperLeft.offset(-((tile - 1) % 2), -(tile - 1) / 2, 0);
                level.setBlockAndUpdate(pos.south(), Blocks.SMOOTH_STONE.defaultBlockState());
                var frame = new net.minecraft.world.entity.decoration.ItemFrame(level, pos, Direction.NORTH);
                ItemStack map = new ItemStack(McGo.RECORD);
                GoKifu tileRecord = GoKifuMap.quarter(sample, tile);
                map.set(McGo.KIFU, tileRecord);
                GoKifuMap.attach(level, map, tileRecord);
                frame.setItem(map);
                level.addFreshEntity(frame);
            }
            player.teleportTo(origin.getX() + 1, origin.getY(), origin.getZ());
        });
        context.waitFor(client -> client.level.getEntitiesOfClass(net.minecraft.world.entity.decoration.ItemFrame.class,
            new net.minecraft.world.phys.AABB(upperLeft).inflate(2)).stream()
            .filter(frame -> net.minecraft.world.item.MapItem.getSavedData(frame.getItem(), client.level) != null).count() == 4);
        context.runOnClient(client -> {
            client.player.setYRot(0);
            client.player.setXRot(-8);
        });
        context.waitTicks(28);
        context.takeScreenshot("go-framed-kifu");
    }

    private static void testDisplayAndElder(ClientGameTestContext context, TestSingleplayerContext world, BlockPos origin) {
        BlockPos screen = origin.north(3).above();
        BlockPos giantCorner = origin.offset(2, 0, 2);
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var level = player.level();
            for (BlockPos floor : BlockPos.betweenClosed(origin.offset(-3, -1, -6), origin.offset(8, -1, 8))) {
                level.setBlockAndUpdate(floor, Blocks.SMOOTH_STONE.defaultBlockState());
            }
            for (int y = 0; y < 3; y++) {
                for (int x = 0; x < 4; x++) level.setBlockAndUpdate(screen.east(x).above(y),
                    McGo.DISPLAY_BLOCK.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
            }
            player.teleportTo(origin.getX() + 1.5, origin.getY(), origin.getZ() - 1.5);
            player.getInventory().setItem(0, new ItemStack(BuiltInRegistries.ITEM.getValue(McGo.id("oak_giant_go_board"))));
            player.getInventory().setItem(1, new ItemStack(BuiltInRegistries.ITEM.getValue(McGo.id("go_display_linker"))));
            player.getInventory().setItem(2, new ItemStack(BuiltInRegistries.ITEM.getValue(McGo.id("go_player_4"))));
            player.getInventory().setItem(3, new ItemStack(McGo.stoneItem((byte) 1), 8));
        });
        context.waitFor(client -> client.player.getZ() > origin.getZ() - 2
            && client.level.getBlockEntity(screen) instanceof GoDisplay);
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(0));
        use(context, origin.below(), 1);
        context.waitFor(client -> GoFurniture.boardAt(client.level, giantCorner) instanceof GoBoard giant && giant.span() == 3);
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(1));
        use(context, origin, GoBoard.HEIGHT);
        context.waitFor(client -> client.player.getMainHandItem().has(McGo.DISPLAY_SOURCE));
        use(context, screen.east().above(), .5);
        context.waitFor(client -> ((GoDisplay) client.level.getBlockEntity(screen)).reading() != null);

        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(2));
        use(context, origin.east().north().below(), 1);
        context.waitFor(client -> !client.level.getEntitiesOfClass(GoElder.class,
            new net.minecraft.world.phys.AABB(origin).inflate(8)).isEmpty());
        world.getServer().runOnServer(server -> {
            var level = server.getPlayerList().getPlayers().getFirst().level();
            var board = GoFurniture.boardAt(level, origin);
            if (board.elder() != null) throw new AssertionError("A ranked player cannot challenge without an invitation");
            board.game().play(0, (byte) GoGame.BLACK, GoGame.BLACK);
            board.sync();
        });
        context.waitFor(client -> GoFurniture.boardAt(client.level, origin).game().at(0) == GoGame.BLACK);
        talkToElder(context, world, origin);
        context.clickScreenButton("Invite to Play");
        context.waitFor(client -> GoFurniture.boardAt(client.level, origin).game().lastPlacedPoint() == -1);
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(3));
        use(context, origin, GoBoard.HEIGHT);
        context.waitFor(client -> GoFurniture.boardAt(client.level, origin).game().turn() == GoGame.WHITE);
        context.waitFor(client -> ((GoDisplay) client.level.getBlockEntity(screen)).reading().position().territory(false)
            .score().whiteStones() >= 1);
        context.waitFor(client -> ((GoDisplay) client.level.getBlockEntity(screen)).reading().analysis().ready());
        context.runOnClient(client -> {
            var analysis = ((GoDisplay) client.level.getBlockEntity(screen)).reading().analysis();
            boolean hasWeakOwnership = java.util.stream.IntStream.range(0, GoGame.POINTS)
                .mapToDouble(point -> Math.abs(analysis.biasAt(point))).anyMatch(bias -> bias >= .075 && bias < .55);
            if (!hasWeakOwnership) throw new AssertionError("Spectator displays must receive weak ownership from KataGo");
        });
        context.waitFor(client -> {
            GoGame game = GoFurniture.boardAt(client.level, origin).game();
            int latest = game.lastPlacedPoint();
            return latest >= 0 && GoGame.color(game.at(latest)) == GoGame.WHITE;
        });
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            player.teleportTo(screen.getX() + 2, origin.getY(), screen.getZ() + 6);
        });
        context.runOnClient(client -> { client.player.setYRot(180); client.player.setXRot(-8); });
        context.waitTicks(12);
        context.takeScreenshot("go-spectator-display");
        talkToElder(context, world, origin);
        context.takeScreenshot("go-elder-dialogue");
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            if (GoFurniture.boardAt(player.level(), origin).elder() == null)
                throw new AssertionError("Opening dialogue alone must not end the match");
            player.getInventory().setItem(6, new ItemStack(net.minecraft.world.item.Items.EMERALD, 2));
            var game = GoFurniture.boardAt(player.level(), origin).game();
            for (int z = 1; z < 9; z++) {
                for (int x = 1; x < 14; x++) game.play(x + z * GoGame.SIZE, (byte) GoGame.BLACK, GoGame.BLACK);
            }
        });
        context.clickScreenButton("Count the Game");
        context.waitFor(client -> client.player.getInventory().getNonEquipmentItems().stream().anyMatch(stack -> stack.is(McGo.headband(4))));
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            if (GoFurniture.boardAt(player.level(), origin).elder() != null)
                throw new AssertionError("Counting should end the match");
        });
        talkToElder(context, world, origin);
        context.clickScreenButton("Offer 1 Emerald and Invite");
        context.waitFor(client -> client.player.getInventory().getItem(6).getCount() == 1);
        context.waitTicks(100);
        talkToElder(context, world, origin);
        context.clickScreenButton("Resign");
        context.waitTicks(5);
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            if (GoFurniture.boardAt(player.level(), origin).elder() != null)
                throw new AssertionError("Resigning should end the match");
            player.level().destroyBlock(screen.east(2).above(), false);
        });
        context.waitFor(client -> ((GoDisplay) client.level.getBlockEntity(screen)).reading() == null);
    }

    private static void testMetalBoards(ClientGameTestContext context, TestSingleplayerContext world, BlockPos origin) {
        BlockPos wall = origin.west(2).above();
        BlockPos far = origin.offset(4, 0, 4);
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var level = player.level();
            for (BlockPos floor : BlockPos.betweenClosed(origin.offset(-4, -1, -5), origin.offset(7, -1, 7))) {
                level.setBlockAndUpdate(floor, Blocks.SMOOTH_STONE.defaultBlockState());
            }
            level.setBlockAndUpdate(wall.north(), Blocks.SMOOTH_STONE.defaultBlockState());
            player.teleportTo(origin.getX() + .5, origin.getY(), origin.getZ() - 1.5);
            player.getInventory().setItem(0, new ItemStack(BuiltInRegistries.ITEM.getValue(McGo.id("gold_grand_go_board"))));
            player.getInventory().setItem(1, new ItemStack(BuiltInRegistries.ITEM.getValue(McGo.id("diamond_wall_go_board"))));
            player.getInventory().setItem(2, new ItemStack(McGo.stoneItem((byte) 1), 3));
            player.getInventory().setItem(3, ItemStack.EMPTY);
        });
        context.waitFor(client -> client.player.getZ() > origin.getZ() - 2);
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(0));
        use(context, origin.below(), 1);
        context.waitFor(client -> GoFurniture.boardAt(client.level, far) instanceof GoBoard board && board.span() == 5);
        context.runOnClient(client -> {
            client.player.getInventory().setSelectedSlot(1);
            client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(wall.north().getCenter().relative(Direction.SOUTH, .5), Direction.SOUTH, wall.north(), false));
        });
        context.waitFor(client -> GoFurniture.boardAt(client.level, wall) instanceof GoBoard board && board.face() == Direction.SOUTH);
        placeOrTakeWallStone(context, wall, 2);
        context.waitFor(client -> GoFurniture.boardAt(client.level, wall).game().lastPlacedPoint() == 181);
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            player.teleportTo(wall.getX() + 1.5, origin.getY(), wall.getZ() + 3);
        });
        context.runOnClient(client -> { client.player.setYRot(158); client.player.setXRot(3); });
        context.waitTicks(16);
        context.takeScreenshot("go-wall-board");
        placeOrTakeWallStone(context, wall, 3);
        context.waitFor(client -> GoFurniture.boardAt(client.level, wall).game().lastPlacedPoint() == -1
            && McGo.stone(client.player.getMainHandItem()) == 1);
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            player.teleportTo(far.getX() + .5, far.getY(), far.getZ() + 1.5);
        });
        context.waitFor(client -> client.player.getZ() > far.getZ() + 1);
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(2));
        use(context, far, GoBoard.HEIGHT);
        int farPoint = 17 * GoGame.SIZE + 17;
        context.waitFor(client -> GoFurniture.boardAt(client.level, origin).game().lastPlacedPoint() == farPoint);
        BlockPos overlook = origin.offset(2, 3, -2);
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            player.level().setBlockAndUpdate(overlook.below(), Blocks.SMOOTH_STONE.defaultBlockState());
            player.teleportTo(overlook.getX() + .5, overlook.getY(), overlook.getZ() + .5);
        });
        context.waitFor(client -> client.player.getY() >= overlook.getY());
        context.runOnClient(client -> { client.player.setYRot(0); client.player.setXRot(40); });
        context.waitTicks(12);
        context.takeScreenshot("go-five-by-five");
        world.getServer().runOnServer(server -> {
            var level = server.getPlayerList().getPlayers().getFirst().level();
            level.destroyBlock(far, true);
            level.destroyBlock(wall.north(), true);
        });
        context.waitFor(client -> client.level.getBlockState(origin).isAir() && client.level.getBlockState(wall).isAir());
    }

    private static void testTurnBell(ClientGameTestContext context, TestSingleplayerContext world, BlockPos pos) {
        var bell = BuiltInRegistries.BLOCK.getValue(McGo.id("go_turn_bell"));
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var level = player.level();
            for (BlockPos floor : BlockPos.betweenClosed(pos.offset(-2, -1, -2), pos.offset(2, -1, 2))) {
                level.setBlockAndUpdate(floor, Blocks.SMOOTH_STONE.defaultBlockState());
            }
            player.teleportTo(pos.getX() + .5, pos.getY(), pos.getZ() - 1.25);
            player.getInventory().setItem(0, new ItemStack(bell.asItem()));
            player.getInventory().setItem(2, new ItemStack(McGo.stoneItem((byte) GoGame.WHITE), 2));
        });
        context.waitFor(client -> client.player.getZ() > pos.getZ() - 2);
        context.runOnClient(client -> {
            client.player.getInventory().setSelectedSlot(0);
            client.player.setYRot(0);
            client.player.setXRot(32);
            client.gui.getChat().clearMessages(false);
        });
        use(context, pos.below(), 1);
        context.waitFor(client -> client.level.getBlockState(pos).is(bell)
            && !client.level.getBlockState(pos).getValue(GoTurnBell.WHITE_TURN)
            && client.player.getMainHandItem().isEmpty());
        context.waitTicks(6);
        context.takeScreenshot("go-turn-bell-black");
        use(context, pos, 12 / 16.0);
        context.waitFor(client -> client.level.getBlockState(pos).getValue(GoTurnBell.WHITE_TURN));
        context.waitTicks(6);
        context.takeScreenshot("go-turn-bell-white");
        context.runOnClient(client -> client.player.getInventory().setSelectedSlot(2));
        use(context, pos, 12 / 16.0);
        context.waitFor(client -> !client.level.getBlockState(pos).getValue(GoTurnBell.WHITE_TURN));
        context.runOnClient(client -> {
            if (client.player.getMainHandItem().getCount() != 2)
                throw new AssertionError("Ringing the bell must preserve held stones");
        });
    }

    private static void testRobotAndPracticeGear(ClientGameTestContext context, TestSingleplayerContext world, BlockPos pos) {
        BlockPos machine = pos.east(), bell = pos.west();
        var robotBlock = BuiltInRegistries.BLOCK.getValue(McGo.id("go_robot"));
        var bellBlock = BuiltInRegistries.BLOCK.getValue(McGo.id("go_turn_bell"));
        var rank = BuiltInRegistries.ITEM.getValue(McGo.id("go_headband_9"));
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var level = player.level();
            for (BlockPos floor : BlockPos.betweenClosed(pos.offset(-3, -1, -3), pos.offset(3, -1, 3))) {
                level.setBlockAndUpdate(floor, Blocks.SMOOTH_STONE.defaultBlockState());
            }
            level.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.getValue(McGo.id("oak_go_board")).defaultBlockState());
            var board = GoFurniture.boardAt(level, pos);
            board.game().play(0, (byte) GoGame.WHITE, GoGame.WHITE);
            board.sync();
            level.setBlockAndUpdate(bell, bellBlock.defaultBlockState().setValue(GoTurnBell.WHITE_TURN, true));
            player.teleportTo(pos.getX() + .5, pos.getY(), pos.getZ() - 1.35);
            player.getInventory().setItem(0, new ItemStack(robotBlock.asItem()));
            player.getInventory().setItem(2, new ItemStack(McGo.stoneItem((byte) GoGame.BLACK), 4));
            player.getInventory().setItem(3, new ItemStack(McGo.stoneItem((byte) GoGame.WHITE), 4));
            player.getInventory().setItem(6, new ItemStack(McGo.GUIDE_STICK));
            player.getInventory().setItem(7, new ItemStack(rank));
        });
        context.waitFor(client -> client.player.getZ() > pos.getZ() - 2);
        context.runOnClient(client -> {
            client.player.getInventory().setSelectedSlot(0);
            client.player.setYRot(0);
            client.player.setXRot(36);
            client.gui.getChat().clearMessages(false);
        });
        use(context, machine.below(), 1);
        context.waitFor(client -> client.level.getBlockState(machine).is(robotBlock));
        use(context, machine, .65);
        context.waitFor(client -> client.screen != null && client.screen.getTitle().getString().equals("AlphaGo"));
        context.clickScreenButton("Hard");
        context.takeScreenshot("go-robot-menu");
        context.clickScreenButton("Start");
        context.waitFor(client -> !client.level.getBlockState(bell).getValue(GoTurnBell.WHITE_TURN)
            && GoFurniture.boardAt(client.level, pos).game().at(0) == 0);
        AtomicReference<Integer> humanColor = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            GoBoard board = GoFurniture.boardAt(server.getPlayerList().getPlayers().getFirst().level(), pos);
            humanColor.set(board.robot().humanColor());
        });
        int color = humanColor.get();
        if (color == GoGame.BLACK) {
            context.runOnClient(client -> client.player.getInventory().setSelectedSlot(2));
            use(context, pos, GoBoard.HEIGHT);
        }
        int computerColor = GoGame.opposite(color);
        context.waitFor(client -> client.level.getBlockEntity(machine) instanceof GoRobot robot
            && robot.target() != null && robot.animationColor() == computerColor, 400);
        context.waitTicks(3);
        context.takeScreenshot("go-robot-arm");
        context.waitFor(client -> {
            var game = GoFurniture.boardAt(client.level, pos).game();
            int point = game.lastPlacedPoint();
            return point >= 0 && GoGame.color(game.at(point)) == computerColor
                && client.level.getBlockState(bell).getValue(GoTurnBell.WHITE_TURN) == (color == GoGame.WHITE);
        });
        use(context, machine, .65);
        context.waitFor(client -> client.screen != null && client.screen.getTitle().getString().equals("AlphaGo"));
        context.clickScreenButton("End Match");
        context.runOnClient(client -> {
            client.player.getInventory().setSelectedSlot(7);
            client.gameMode.useItem(client.player, InteractionHand.MAIN_HAND);
        });
        context.waitFor(client -> client.player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(rank));
        context.runOnClient(client -> {
            client.player.getInventory().setSelectedSlot(6);
            client.player.setYRot(0);
            client.player.setXRot(38);
        });
        context.getInput().holdKey(options -> options.keyUse);
        context.waitFor(client -> client.player.isUsingItem() && client.player.getUseItem().is(McGo.GUIDE_STICK));
        context.waitTicks(8);
        context.takeScreenshot("go-guide-stick");
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
        context.waitTicks(6);
        context.takeScreenshot("go-rank-headband");
        context.getInput().releaseKey(options -> options.keyUse);
        context.waitFor(client -> !client.player.isUsingItem());
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
    }

    private static void testMatchDirector(ClientGameTestContext context, TestSingleplayerContext world, BlockPos pos) {
        var area = new net.minecraft.world.phys.AABB(pos).inflate(5);
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var level = player.level();
            for (BlockPos floor : BlockPos.betweenClosed(pos.offset(-4, -1, -4), pos.offset(4, -1, 4))) {
                level.setBlockAndUpdate(floor, Blocks.SMOOTH_STONE.defaultBlockState());
            }
            level.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.getValue(McGo.id("oak_go_board")).defaultBlockState());
            var board = GoFurniture.boardAt(level, pos);
            board.game().play(180, (byte) GoGame.BLACK, GoGame.BLACK);
            board.sync();
            level.setBlockAndUpdate(pos.north(), McGo.CUSHION.defaultBlockState());
            level.setBlockAndUpdate(pos.south(), McGo.CUSHION.defaultBlockState());
            McGo.ELDER.spawn(level, npc -> npc.setRank(1), pos.north(2),
                net.minecraft.world.entity.EntitySpawnReason.SPAWN_ITEM_USE, true, false);
            McGo.ELDER.spawn(level, npc -> npc.setRank(2), pos.south(2),
                net.minecraft.world.entity.EntitySpawnReason.SPAWN_ITEM_USE, true, false);
            player.teleportTo(pos.getX() + 2.5, pos.getY(), pos.getZ() + .5);
            player.getInventory().setItem(6, new ItemStack(McGo.MATCH_DIRECTOR));
            player.getInventory().setSelectedSlot(6);
        });
        context.waitFor(client -> client.player.getMainHandItem().is(McGo.MATCH_DIRECTOR)
            && client.level.getEntitiesOfClass(GoElder.class, area).size() == 2);
        directPlayer(context, area, 1);
        context.waitFor(client -> client.player.getMainHandItem().has(McGo.DIRECTOR_SELECTION));
        context.getInput().holdKey(options -> options.keyShift);
        context.waitFor(client -> client.player.isShiftKeyDown());
        context.runOnClient(client -> client.gameMode.useItem(client.player, InteractionHand.MAIN_HAND));
        context.waitFor(client -> !client.player.getMainHandItem().has(McGo.DIRECTOR_SELECTION));
        context.getInput().releaseKey(options -> options.keyShift);
        context.waitFor(client -> !client.player.isShiftKeyDown());
        directPlayer(context, area, 1);
        context.waitFor(client -> client.player.getMainHandItem().has(McGo.DIRECTOR_SELECTION));
        directPlayer(context, area, 1);
        directPlayer(context, area, 2);
        context.waitTicks(6);
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var board = GoFurniture.boardAt(player.level(), pos);
            if (!player.getMainHandItem().has(McGo.DIRECTOR_SELECTION)
                || board.elder() != null || board.game().at(180) != GoGame.BLACK) {
                throw new AssertionError("The director must keep the selection and preserve an unfinished game");
            }
            board.clear();
        });
        directPlayer(context, area, 2);
        context.waitFor(client -> !client.player.getMainHandItem().has(McGo.DIRECTOR_SELECTION)
            && client.screen == null && client.level.getEntitiesOfClass(GoElder.class, area).stream()
                .allMatch(npc -> npc.getVehicle() instanceof GoSeat
                    && npc.matchSide().getString().contains(npc.rank() == 1 ? "Black" : "White")));
        context.waitFor(client -> {
            GoGame game = GoFurniture.boardAt(client.level, pos).game();
            int latest = game.lastPlacedPoint();
            if (latest < 0 || GoGame.color(game.at(latest)) != GoGame.WHITE) return false;
            for (int point = 0; point < GoGame.POINTS; point++) {
                if (GoGame.color(game.at(point)) == GoGame.BLACK) return true;
            }
            return false;
        }, 400);
        context.runOnClient(client -> client.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
            pos.getCenter().add(0, .35, 0)));
        context.waitFor(client -> {
            var white = client.level.getEntitiesOfClass(GoElder.class, area, npc -> npc.rank() == 2).getFirst();
            return client.getEntityRenderDispatcher().extractEntity(white, 0)
                instanceof net.minecraft.client.renderer.entity.state.HumanoidRenderState pose && pose.xRot > 26;
        });
        context.takeScreenshot("go-match-director");
        context.waitTicks(12);
        context.runOnClient(client -> {
            var white = client.level.getEntitiesOfClass(GoElder.class, area, npc -> npc.rank() == 2).getFirst();
            if (!(client.getEntityRenderDispatcher().extractEntity(white, 0)
                instanceof net.minecraft.client.renderer.entity.state.HumanoidRenderState pose) || pose.xRot != 22) {
                throw new AssertionError("The seated player must return to a steady pitch after one nod");
            }
        });
    }

    private static void directPlayer(ClientGameTestContext context, net.minecraft.world.phys.AABB area, int rank) {
        context.runOnClient(client -> {
            var npc = client.level.getEntitiesOfClass(GoElder.class, area, elder -> elder.rank() == rank).getFirst();
            client.gameMode.interact(client.player, npc, new net.minecraft.world.phys.EntityHitResult(npc),
                InteractionHand.MAIN_HAND);
        });
    }

    private static net.minecraft.server.level.ServerPlayer testObserverAndNigiri(
            ClientGameTestContext context, TestSingleplayerContext world, BlockPos pos) {
        BlockPos draw = pos.east().north();
        AtomicReference<net.minecraft.server.level.ServerPlayer> guest = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            var viewer = server.getPlayerList().getPlayers().getFirst();
            var level = viewer.level();
            for (BlockPos floor : BlockPos.betweenClosed(pos.offset(-4, -1, -4), pos.offset(4, -1, 4))) {
                level.setBlockAndUpdate(floor, Blocks.SMOOTH_STONE.defaultBlockState());
            }
            level.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.getValue(McGo.id("oak_go_board")).defaultBlockState());
            level.setBlockAndUpdate(draw, McGo.NIGIRI_BLOCK.defaultBlockState());
            viewer.teleportTo(pos.getX() + 3.5, pos.getY(), pos.getZ() + .5);
            viewer.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

            var profile = new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "DrawGuest");
            var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false);
            var remote = new net.minecraft.server.level.ServerPlayer(server, level, profile, cookie.clientInformation());
            var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
            new io.netty.channel.embedded.EmbeddedChannel(connection);
            server.getPlayerList().placeNewPlayer(connection, remote, cookie);
            remote.teleportTo(pos.getX() + .5, pos.getY(), pos.getZ() - .70);
            remote.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(McGo.stoneItem((byte) GoGame.BLACK)));
            guest.set(remote);
        });
        context.waitFor(client -> client.player.getMainHandItem().isEmpty()
            && client.level.getEntity(guest.get().getId()) instanceof net.minecraft.client.player.RemotePlayer
            && client.level.getBlockState(draw).is(McGo.NIGIRI_BLOCK));
        context.runOnClient(client -> client.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
            pos.getCenter().add(0, .3, -.25)));
        world.getServer().runOnServer(server -> {
            var remote = guest.get();
            var board = GoFurniture.boardAt(remote.level(), pos);
            board.play(remote, remote.getOffhandItem(), 180, InteractionHand.OFF_HAND);
        });
        context.waitFor(client -> {
            var player = client.level.getEntity(guest.get().getId());
            var state = client.getEntityRenderDispatcher().extractEntity(player, 0);
            if (!(state instanceof GoAvatarPose avatar) || avatar.mcgogame$placement() == null) return false;
            return !avatar.mcgogame$placement().right() && avatar.mcgogame$placement().stone() != null;
        });
        context.waitTicks(3);
        context.takeScreenshot("go-observer-placement");
        context.waitFor(client -> GoFurniture.boardAt(client.level, pos).game().at(180) == GoGame.BLACK);
        // Take and replace the same stone while the guest's arm is still moving.
        use(context, pos, GoBoard.HEIGHT);
        context.waitFor(client -> GoFurniture.boardAt(client.level, pos).game().at(180) == 0
            && McGo.stone(client.player.getMainHandItem()) == GoGame.BLACK);
        use(context, pos, GoBoard.HEIGHT);
        context.waitFor(client -> dev.mcgogame.client.GoPlayerPlacement.placing(client.player, InteractionHand.MAIN_HAND));
        context.runOnClient(client -> {
            var remote = client.level.getEntity(guest.get().getId());
            var state = client.getEntityRenderDispatcher().extractEntity(remote, 0);
            if (state instanceof GoAvatarPose pose && pose.mcgogame$placement() != null) {
                throw new AssertionError("Replacing a stone reactivated the previous player's arm");
            }
        });
        use(context, draw, .4);
        context.waitFor(client -> client.level.getBlockState(draw).getValue(GoNigiriBlock.WAITING));
        use(context, draw, .4);
        context.waitTicks(4);
        world.getServer().runOnServer(server -> {
            var remote = guest.get();
            var level = remote.level();
            var state = level.getBlockState(draw);
            if (!state.getValue(GoNigiriBlock.WAITING)) throw new AssertionError("One player cannot finish the draw");
            var hit = new BlockHitResult(draw.getCenter(), Direction.UP, draw, false);
            ((GoNigiriBlock) state.getBlock()).useWithoutItem(state, level, draw, remote, hit);
            if (level.getBlockState(draw).getValue(GoNigiriBlock.WAITING))
                throw new AssertionError("Two distinct players should finish and reset the draw");
        });
        context.waitFor(client -> !client.level.getBlockState(draw).getValue(GoNigiriBlock.WAITING));
        use(context, draw, .4);
        context.waitFor(client -> client.level.getBlockState(draw).getValue(GoNigiriBlock.WAITING));
        context.getInput().holdKey(options -> options.keyShift);
        context.waitFor(client -> client.player.isShiftKeyDown());
        use(context, draw, .4);
        context.waitFor(client -> !client.level.getBlockState(draw).getValue(GoNigiriBlock.WAITING));
        context.getInput().releaseKey(options -> options.keyShift);
        return guest.get();
    }

    private static void testFoldingFan(ClientGameTestContext context, TestSingleplayerContext world, BlockPos pos,
                                       net.minecraft.server.level.ServerPlayer guest) {
        var localFan = BuiltInRegistries.ITEM.getValue(McGo.id("go_sky_fan"));
        var guestFan = BuiltInRegistries.ITEM.getValue(McGo.id("go_cosmic_fan"));
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(McGo.stoneItem((byte) GoGame.WHITE), 2));
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(localFan));
            guest.teleportTo(pos.getX() + .5, pos.getY(), pos.getZ() - 1.5);
            guest.setYRot(-75);
            guest.setXRot(-15);
            guest.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(guestFan));
            guestFan.use(guest.level(), guest, InteractionHand.OFF_HAND);
            if (!guest.getOffhandItem().has(McGo.FAN_ACTIVE))
                throw new AssertionError("The remote player's air use must activate its fan");
            // The embedded connection is outside the normal network tick list.
            guest.doTick();
        });
        context.waitFor(client -> client.player.getOffhandItem().is(localFan)
            && McGo.stone(client.player.getMainHandItem()) == GoGame.WHITE && !client.player.isShiftKeyDown());
        context.runOnClient(client -> client.player.setXRot(-20));
        context.waitTicks(4);
        context.getInput().holdKey(options -> options.keyUse);
        context.waitFor(client -> client.player.getOffhandItem().has(McGo.FAN_ACTIVE));
        context.waitTicks(20);
        context.runOnClient(client -> {
            if (!client.player.getOffhandItem().has(McGo.FAN_ACTIVE) || client.player.isUsingItem())
                throw new AssertionError("The fan should remain active without occupying the use action");
        });
        context.getInput().releaseKey(options -> options.keyUse);
        context.runOnClient(client -> client.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
            GoFurniture.boardAt(client.level, pos).surface(181, GoBoard.HEIGHT)));
        context.waitTicks(3);
        context.runOnClient(client -> {
            Vec3 next = GoFurniture.boardAt(client.level, pos).surface(181, GoBoard.HEIGHT);
            client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(next, Direction.UP, pos, false));
        });
        context.waitFor(client -> GoFurniture.boardAt(client.level, pos).game().at(181) == GoGame.WHITE
            && client.player.getOffhandItem().has(McGo.FAN_ACTIVE));
        context.waitFor(client -> client.level.getEntity(guest.getId()) instanceof net.minecraft.client.player.RemotePlayer remote
            && remote.getOffhandItem().has(McGo.FAN_ACTIVE));
        context.runOnClient(client -> {
            var remote = client.level.getEntity(guest.getId());
            if (!(client.getEntityRenderDispatcher().extractEntity(remote, 0) instanceof GoAvatarPose pose)
                || !pose.mcgogame$isFanning()) throw new AssertionError("The observer must extract the fan pose");
        });
        context.runOnClient(client -> {
            var remote = client.level.getEntity(guest.getId());
            client.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                remote.position().add(0, 1.15, 0));
        });
        context.waitTicks(5);
        context.takeScreenshot("go-folding-fan-observer");
        context.runOnClient(client -> client.player.setXRot(-25));
        context.waitTicks(4);
        context.getInput().holdKeyFor(options -> options.keyUse, 2);
        context.waitFor(client -> !client.player.getOffhandItem().has(McGo.FAN_ACTIVE));
        world.getServer().runOnServer(server -> {
            guest.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            guest.doTick();
        });
    }

    private static void testSpiritBoards(ClientGameTestContext context, TestSingleplayerContext world, BlockPos pos,
                                         net.minecraft.server.level.ServerPlayer guest) {
        var anchors = new BlockPos[] {pos.north(), pos.north().west(2), pos.north().east(2)};
        var kinds = GoSpiritKind.values();
        var scene = new net.minecraft.world.phys.AABB(pos).inflate(9);
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var level = player.level();
            for (BlockPos floor : BlockPos.betweenClosed(pos.offset(-5, -1, -5), pos.offset(7, -1, 5))) {
                level.setBlockAndUpdate(floor, Blocks.SMOOTH_STONE.defaultBlockState());
            }
            level.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.getValue(McGo.id("oak_go_board")).defaultBlockState());
            for (int i = 0; i < kinds.length; i++) {
                var block = BuiltInRegistries.BLOCK.getValue(McGo.id(kinds[i].id() + "_spirit_board"));
                level.setBlockAndUpdate(anchors[i], block.defaultBlockState());
                if (GoFurniture.boardAt(level, anchors[i]) != null)
                    throw new AssertionError("A spirit vessel cannot serve as a playable board");
            }
            var board = GoFurniture.boardAt(level, pos);
            board.game().play(180, (byte) GoGame.BLACK, GoGame.BLACK);
            board.game().play(60, (byte) GoGame.WHITE, GoGame.WHITE);
            board.game().play(300, (byte) GoGame.BLACK, GoGame.BLACK);
            board.game().take(180);
            board.sync();
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            player.teleportTo(pos.getX() + .5, pos.getY(), pos.getZ() + 2.5);
        });
        context.waitFor(client -> client.player.getZ() > pos.getZ() + 2
            && client.level.getBlockState(anchors[0]).hasProperty(GoSpiritBoardBlock.ACTIVE)
            && GoFurniture.boardAt(client.level, pos) instanceof GoBoard board && board.game().at(60) == GoGame.WHITE);
        context.runOnClient(client -> client.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
            pos.getCenter().add(0, .5, 0)));
        for (int i = 0; i < kinds.length; i++) {
            GoSpiritKind kind = kinds[i];
            use(context, anchors[i], .31);
            context.waitFor(client -> client.level.getEntitiesOfClass(GoSpirit.class, scene, spirit -> spirit.kind() == kind).size() == 1);
        }
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            player.teleportTo(pos.getX() + 5.5, pos.getY(), pos.getZ() + 2.5);
        });
        context.waitFor(client -> {
            var spirits = client.level.getEntitiesOfClass(GoSpirit.class, scene);
            return client.player.getX() > pos.getX() + 5 && spirits.size() == 3
                && spirits.stream().allMatch(spirit -> follows(spirit, client.player));
        });
        context.waitTicks(14);
        context.takeScreenshot("go-spirit-third-person-follow");
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            player.teleportTo(pos.getX() + .5, pos.getY(), pos.getZ() + 2.5);
        });
        context.waitFor(client -> Math.abs(client.player.getX() - (pos.getX() + .5)) < .25
            && client.level.getEntitiesOfClass(GoSpirit.class, scene).stream().allMatch(spirit -> follows(spirit, client.player)));
        context.waitTicks(12);
        use(context, pos, GoBoard.HEIGHT);
        context.waitFor(client -> GoFurniture.boardAt(client.level, pos) instanceof GoBoard board
            && GoSpiritHints.visible(board) != null
            && board.game().turn() == GoGame.WHITE && board.game().at(180) == 0 && board.game().at(300) == GoGame.BLACK, 480);
        context.takeScreenshot("go-spirit-katago-hint");
        use(context, anchors[0], .31);
        context.waitFor(client -> !client.level.getBlockState(anchors[0]).getValue(GoSpiritBoardBlock.ACTIVE)
            && client.level.getEntitiesOfClass(GoSpirit.class, scene, spirit -> spirit.kind() == GoSpiritKind.SAI).isEmpty());
        world.getServer().runOnServer(server ->
            server.getPlayerList().getPlayers().getFirst().level().destroyBlock(anchors[1], false));
        context.waitFor(client -> client.level.getEntitiesOfClass(GoSpirit.class, scene, spirit -> spirit.kind() == GoSpiritKind.CHU_YING).isEmpty());
        world.getServer().runOnServer(server -> {
            guest.teleportTo(pos.getX() + 2.5, pos.getY(), pos.getZ() - 2.5);
            guest.setYRot(-90);
            ((GoSpiritBoard) guest.level().getBlockEntity(anchors[0])).toggle(guest, GoSpiritKind.SAI);
            guest.teleportTo(pos.getX() + 4.5, pos.getY(), pos.getZ() - 2.5);
        });
        context.waitFor(client -> client.level.getEntity(guest.getId()) instanceof net.minecraft.client.player.RemotePlayer remote
            && remote.getX() > pos.getX() + 4
            && client.level.getEntitiesOfClass(GoSpirit.class, scene,
                spirit -> spirit.kind() == GoSpiritKind.SAI && follows(spirit, remote)).size() == 1);
        context.runOnClient(client -> {
            var remote = client.level.getEntity(guest.getId());
            client.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                remote.position().add(-.6, 1.6, 0));
        });
        context.waitTicks(3);
        context.takeScreenshot("go-spirit-observer-follow");
    }

    private static boolean follows(GoSpirit spirit, net.minecraft.world.entity.player.Player player) {
        Vec3 delta = spirit.position().subtract(player.position());
        return delta.lengthSqr() < 10 && delta.y > .35
            && delta.dot(Vec3.directionFromRotation(0, player.getYRot())) < -.5;
    }

    private static void placeOrTakeWallStone(ClientGameTestContext context, BlockPos wall, int slot) {
        context.runOnClient(client -> {
            client.player.getInventory().setSelectedSlot(slot);
            GoBoard board = GoFurniture.boardAt(client.level, wall);
            client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(board.surface(181, GoBoard.HEIGHT), Direction.SOUTH, wall, false));
        });
    }

    private static void talkToElder(ClientGameTestContext context, TestSingleplayerContext world, BlockPos origin) {
        var search = new net.minecraft.world.phys.AABB(origin).inflate(12);
        AtomicReference<Vec3> meetingPoint = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var elder = player.level().getEntitiesOfClass(GoElder.class, search).getFirst();
            Vec3 near = elder.position().add(.85, 0, 0);
            meetingPoint.set(near);
            player.teleportTo(near.x, near.y, near.z);
        });
        context.waitFor(client -> client.player.position().distanceToSqr(meetingPoint.get()) < 1);
        context.runOnClient(client -> {
            var elder = client.level.getEntitiesOfClass(GoElder.class, search).getFirst();
            client.gameMode.interact(client.player, elder, new net.minecraft.world.phys.EntityHitResult(elder),
                InteractionHand.MAIN_HAND);
        });
        context.waitFor(client -> client.screen != null && client.screen.getTitle().getString().equals("Go Expert · 4 Dan"));
    }

    private static void testCompactBoardsAndGomoku(ClientGameTestContext context, TestSingleplayerContext world,
                                                   BlockPos gomoku) {
        var single = BuiltInRegistries.ITEM.getValue(McGo.id("black_diamond_stone_single_convex"));
        var dual = BuiltInRegistries.ITEM.getValue(McGo.id("white_iron_stone_double_convex"));
        byte black = McGo.stone(new ItemStack(single));
        byte white = McGo.stone(new ItemStack(dual));
        BlockPos nine = gomoku.west(2);
        BlockPos thirteen = gomoku.east(2);
        Vec3 stand = Vec3.atLowerCornerOf(gomoku).add(.5, 0, -2.5);
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var level = player.level();
            for (BlockPos floor : BlockPos.betweenClosed(gomoku.offset(-4, -1, -5), gomoku.offset(5, -1, 4))) {
                level.setBlockAndUpdate(floor, Blocks.SMOOTH_STONE.defaultBlockState());
            }
            level.setBlockAndUpdate(nine, BuiltInRegistries.BLOCK.getValue(McGo.id("gold_9_go_board")).defaultBlockState());
            var large = BuiltInRegistries.BLOCK.getValue(McGo.id("cherry_13_big_go_board"));
            for (int part = 0; part < 4; part++) {
                level.setBlockAndUpdate(thirteen.offset(part % 2, 0, part / 2), large.defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.from2DDataValue(part ^ 2)));
            }
            for (GoBoard board : new GoBoard[]{GoFurniture.boardAt(level, nine), GoFurniture.boardAt(level, thirteen)}) {
                int center = board.game().points() / 2;
                board.game().play(center, black, GoGame.BLACK);
                board.game().play(center + 1, white, GoGame.WHITE);
                board.game().play(center + 2, (byte) 7, GoGame.BLACK);
                board.sync();
            }
            level.setBlockAndUpdate(gomoku, McGo.GOMOKU_BOARD.defaultBlockState());
            player.teleportTo(stand.x, stand.y, stand.z);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(single));
        });
        // The nearby chunks and inventory can arrive before the teleport is acknowledged.
        context.waitFor(client -> client.player.position().distanceToSqr(stand) < .25
            && client.level.getBlockEntity(gomoku) instanceof GoGomoku
            && GoFurniture.boardAt(client.level, nine) != null && GoFurniture.boardAt(client.level, thirteen) != null
            && client.player.getMainHandItem().is(single));
        context.waitTicks(2);
        context.runOnClient(client -> {
            client.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            client.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
                gomoku.getCenter().add(.25, -.32, .2));
        });
        use(context, gomoku, GoBoard.HEIGHT);
        context.waitFor(client -> client.level.getBlockEntity(gomoku) instanceof GoGomoku game
            && game.stoneAt(GoGomoku.POINTS / 2) == black && game.turn() == GoGame.WHITE
            && dev.mcgogame.client.GoPlayerPlacement.placing(client.player, InteractionHand.MAIN_HAND));
        context.waitTicks(19);
        context.takeScreenshot("go-compact-and-gomoku-boards");
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
        use(context, gomoku, GoBoard.HEIGHT);
        context.waitFor(client -> client.level.getBlockEntity(gomoku) instanceof GoGomoku game
            && game.stoneAt(GoGomoku.POINTS / 2) == 0 && client.player.getMainHandItem().is(single)
            && client.getEntityRenderDispatcher().extractEntity(client.player, 0) instanceof GoAvatarPose pose
            && pose.mcgogame$placement() != null);
        context.takeScreenshot("gomoku-third-person-pickup");
        context.runOnClient(client -> client.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        context.waitTicks(20);
        use(context, gomoku, GoBoard.HEIGHT);
        context.waitFor(client -> client.level.getBlockEntity(gomoku) instanceof GoGomoku game
            && game.stoneAt(GoGomoku.POINTS / 2) == black);
        world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().getFirst()
            .setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(McGo.CLEANER)));
        context.waitFor(client -> client.player.getMainHandItem().is(McGo.CLEANER));
        use(context, gomoku, GoBoard.HEIGHT);
        context.waitFor(client -> client.level.getBlockEntity(gomoku) instanceof GoGomoku game
            && game.stoneAt(GoGomoku.POINTS / 2) == 0 && game.turn() == GoGame.BLACK);
    }

    private static void testLargeNinePlacement(ClientGameTestContext context, TestSingleplayerContext world, BlockPos pos) {
        var item = BuiltInRegistries.ITEM.getValue(McGo.id("white_gold_stone_double_convex"));
        var block = BuiltInRegistries.BLOCK.getValue(McGo.id("oak_9_big_go_board"));
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var level = player.level();
            for (BlockPos floor : BlockPos.betweenClosed(pos.offset(-1, -1, -2), pos.offset(2, -1, 2)))
                level.setBlockAndUpdate(floor, Blocks.SMOOTH_STONE.defaultBlockState());
            for (int i = 0; i < 4; i++) {
                level.setBlockAndUpdate(pos.offset(i % 2, 0, i / 2), block.defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.from2DDataValue(i ^ 2)));
            }
            player.teleportTo(pos.getX() + .6, pos.getY(), pos.getZ() - .6);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item, 2));
        });
        context.waitFor(client -> client.player.getMainHandItem().is(item)
            && GoFurniture.boardAt(client.level, pos) != null && client.player.getZ() > pos.getZ() - 1);
        context.runOnClient(client -> client.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,
            GoFurniture.boardAt(client.level, pos).surface(22, GoBoard.HEIGHT)));
        context.waitTicks(3);
        context.takeScreenshot("go-hand-skin");
        context.runOnClient(client -> {
            Vec3 target = GoFurniture.boardAt(client.level, pos).surface(22, GoBoard.HEIGHT);
            client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(target, Direction.UP, BlockPos.containing(target), false));
        });
        context.waitFor(client -> dev.mcgogame.client.GoPlayerPlacement.placing(client.player, InteractionHand.MAIN_HAND));
        context.waitTicks(3);
        context.takeScreenshot("go-large-nine-placement");
        context.waitTicks(16);
        context.takeScreenshot("go-large-nine-released");
    }

    private static void testBoardMaker(ClientGameTestContext context, TestSingleplayerContext world, BlockPos maker) {
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var level = player.level();
            for (BlockPos floor : BlockPos.betweenClosed(maker.offset(-2, -1, -3), maker.offset(2, -1, 1))) {
                level.setBlockAndUpdate(floor, Blocks.SMOOTH_STONE.defaultBlockState());
            }
            level.setBlockAndUpdate(maker, McGo.BOARD_MAKER.defaultBlockState());
            player.teleportTo(maker.getX() + .5, maker.getY(), maker.getZ() - 1.5);
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        });
        context.waitFor(client -> client.level.getBlockState(maker).is(McGo.BOARD_MAKER)
            && client.player.getMainHandItem().isEmpty() && client.player.getZ() > maker.getZ() - 2);
        use(context, maker, 1);
        context.waitFor(client -> client.screen != null && client.player.containerMenu instanceof GoBoardMakerMenu);
        world.getServer().runOnServer(server -> {
            var menu = (GoBoardMakerMenu) server.getPlayerList().getPlayers().getFirst().containerMenu;
            menu.getSlot(GoBoardMakerMenu.MATERIAL).set(new ItemStack(net.minecraft.world.item.Items.CHERRY_PLANKS, 8));
            menu.getSlot(GoBoardMakerMenu.INK).set(new ItemStack(net.minecraft.world.item.Items.INK_SAC, 2));
            menu.getSlot(GoBoardMakerMenu.WATER).set(new ItemStack(net.minecraft.world.item.Items.WATER_BUCKET));
            menu.broadcastChanges();
        });
        context.runOnClient(client -> {
            int id = client.player.containerMenu.containerId;
            client.gameMode.handleInventoryButtonClick(id, GoBoardMakerMenu.THIRTEEN);
            client.gameMode.handleInventoryButtonClick(id, GoBoardMakerMenu.SIZE_BUTTON + 1);
        });
        var board = BuiltInRegistries.ITEM.getValue(McGo.id("cherry_13_big_go_board"));
        context.waitFor(client -> client.player.containerMenu instanceof GoBoardMakerMenu menu
            && menu.preview().is(board) && menu.canCraft());
        context.takeScreenshot("go-board-maker");
        context.runOnClient(client -> client.gameMode.handleInventoryButtonClick(client.player.containerMenu.containerId, GoBoardMakerMenu.CRAFT));
        context.waitFor(client -> client.player.getInventory().countItem(board) == 1
            && client.player.getInventory().countItem(net.minecraft.world.item.Items.BUCKET) == 1);
        context.runOnClient(client -> client.player.closeContainer());
        context.waitFor(client -> client.screen == null);
    }

    private static void use(ClientGameTestContext context, BlockPos pos, double height) {
        Vec3 surface = Vec3.atLowerCornerOf(pos).add(.5, height, .5);
        context.runOnClient(client -> client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND,
            new BlockHitResult(surface, Direction.UP, pos, false)));
    }
}
