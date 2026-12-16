package dev.mcgogame;

import java.util.Base64;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class GoGameTests {
    @GameTest
    public void compactBoardsKeepDimensionsThroughPlacementAndRecording(GameTestHelper helper) {
        var world = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(1, 1, 1));
        for (int roads : new int[]{9, 13}) {
            int span = roads == 9 ? 1 : 2;
            var pos = origin.offset(0, 0, roads == 9 ? 0 : 2);
            var item = BuiltInRegistries.ITEM.getValue(McGo.id("oak_" + roads + (span == 1 ? "_go_board" : "_big_go_board")));
            world.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
            var hit = new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.UP, pos.below(), false);
            ((net.minecraft.world.item.BlockItem) item).place(new net.minecraft.world.item.context.BlockPlaceContext(
                player, InteractionHand.MAIN_HAND, player.getMainHandItem(), hit));

            var board = GoFurniture.boardAt(world, pos);
            var corner = pos.offset(span - 1, 0, span - 1);
            helper.assertTrue(board != null && board.span() == span && board == GoFurniture.boardAt(world, corner)
                && board.game().size() == roads, "Each compact board must resolve to the correct game");
            GoGame game = board.game();
            for (int point = 0; point < game.points(); point++) {
                helper.assertTrue(board.point(board.surface(point, GoBoard.HEIGHT)) == point,
                    "Every intersection must snap to the correct coordinates");
            }
            game.play(0, (byte) 2, GoGame.WHITE);
            game.play(1, (byte) 1, GoGame.BLACK);
            helper.assertTrue(game.play(roads, (byte) 1, GoGame.BLACK).captures().equals(List.of((byte) 2)),
                "Compact boards must apply Go captures");
            int last = game.points() - 1;
            game.play(last, (byte) 4, GoGame.WHITE);
            helper.assertTrue(GoReading.from(game, true).position().size() == roads,
                "Counting must see the true board size");
            helper.assertTrue(GoScoring.estimate(game, GoAnalysis.PENDING).territory().owners().length == game.points(),
                "Influence must report one owner per intersection");

            var encoded = GoKifu.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, game.kifu()).getOrThrow();
            var record = GoKifu.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, encoded).getOrThrow();
            helper.assertTrue(record.size() == roads && record.lastPosition().boardData().equals(game.boardData()),
                "A serialized compact record must reproduce the entire position");
            helper.assertTrue(GoKataGo.commands(record, GoGame.BLACK).startsWith("boardsize " + roads + "\n"),
                "KataGo must use the actual number of lines");
            helper.assertTrue(GoKifuMap.pixels(GoKifuMap.snapshot(game, span == 1 ? 0 : 4)).length == 128 * 128,
                "Recording a compact board must generate a full map tile");
            world.destroyBlock(corner, true);
            var drops = world.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(3));
            helper.assertTrue(drops.stream().filter(drop -> drop.getItem().is(item))
                    .mapToInt(drop -> drop.getItem().getCount()).sum() == 1,
                "Breaking a compact board must drop exactly one of its own item");
        }
        helper.succeed();
    }

    @GameTest
    public void convexStonesKeepTheirShapeInCapturesAndMixedRecords(GameTestHelper helper) {
        var single = BuiltInRegistries.ITEM.getValue(McGo.id("white_diamond_stone_single_convex"));
        var dual = BuiltInRegistries.ITEM.getValue(McGo.id("black_gold_stone_double_convex"));
        byte white = McGo.stone(new ItemStack(single));
        byte black = McGo.stone(new ItemStack(dual));
        helper.assertTrue(white > 0 && white < 11 && black > 20 && GoGame.color(white) == GoGame.WHITE && GoGame.color(black) == GoGame.BLACK
            && single.getDefaultMaxStackSize() == 64 && dual.getDefaultMaxStackSize() == 64,
            "Convex variants must be independently registered in stacks of 64");
        var game = new GoGame();
        game.play(0, white, GoGame.WHITE);
        game.play(1, (byte) 1, GoGame.BLACK);
        helper.assertTrue(game.play(game.size(), black, GoGame.BLACK).captures().equals(List.of(white))
            && McGo.stoneItem(white) == single, "A capture must return the exact shape and material");
        int oldLast = GoGame.POINTS - 1;
        game.play(oldLast, (byte) 2, GoGame.WHITE);
        var record = game.kifu();
        helper.assertTrue(record.moves().getLast() == 2 + oldLast * 11 + 2
            && record.lastPosition().boardData().equals(game.boardData()),
            "Old move codes must remain stable alongside new shapes in the same record");
        helper.assertTrue(McGo.stoneItem((byte) (white + 10)) == single, "Previous single-convex codes must stay valid");
        var world = helper.getLevel();
        var player = helper.makeMockServerPlayerInLevel();
        var legacy = new ItemStack(BuiltInRegistries.ITEM.getValue(McGo.id("white_diamond_stone")), 13);
        player.getInventory().setItem(10, legacy);
        legacy.getItem().inventoryTick(legacy, world, player, null);
        helper.assertTrue(player.getInventory().getItem(10).is(single) && player.getInventory().getItem(10).getCount() == 13,
            "An old regular stack must migrate to equivalent single-convex stones");
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        world.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.getValue(McGo.id("oak_go_bowl")).defaultBlockState());
        var bowl = (GoBowl) world.getBlockEntity(pos);
        bowl.put(new ItemStack(dual, 64), black);
        helper.assertTrue(bowl.size() == 64 && bowl.peek(0).is(dual), "A bowl must keep the convex item");
        helper.succeed();
    }

    @GameTest
    public void boardMakerValidatesSelectionsAndConsumesMaterials(GameTestHelper helper) {
        var world = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        world.setBlockAndUpdate(pos, McGo.BOARD_MAKER.defaultBlockState());
        var player = helper.makeMockServerPlayerInLevel();
        player.teleportTo(pos.getX() + .5, pos.getY(), pos.getZ() + 1.5);
        var menu = new GoBoardMakerMenu(1, player.getInventory(), net.minecraft.world.inventory.ContainerLevelAccess.create(world, pos));
        helper.assertTrue(!menu.clickMenuButton(player, 99) && !menu.clickMenuButton(player, GoBoardMakerMenu.CRAFT),
            "Unrecognized actions and empty crafting must fail");
        var material = menu.getSlot(GoBoardMakerMenu.MATERIAL);
        helper.assertTrue(material.mayPlace(new ItemStack(Items.IRON_INGOT))
            && material.mayPlace(new ItemStack(Items.GOLD_INGOT)) && material.mayPlace(new ItemStack(Items.DIAMOND))
            && !material.mayPlace(new ItemStack(Items.IRON_BLOCK)) && !material.mayPlace(new ItemStack(Items.GOLD_BLOCK)),
            "The maker uses individual ingots and diamonds");
        material.set(new ItemStack(Items.IRON_INGOT, 50));
        menu.getSlot(GoBoardMakerMenu.INK).set(new ItemStack(Items.INK_SAC, 5));
        menu.getSlot(GoBoardMakerMenu.WATER).set(new ItemStack(Items.WATER_BUCKET));
        menu.clickMenuButton(player, GoBoardMakerMenu.SIZE_BUTTON + 3);
        helper.assertTrue(menu.preview().is(BuiltInRegistries.ITEM.getValue(McGo.id("iron_grand_go_board")))
            && menu.materialCost() == 50 && menu.inkCost() == 5 && menu.canCraft(), "5×5 iron must use the correct output and costs");
        menu.clickMenuButton(player, GoBoardMakerMenu.NINE);
        helper.assertTrue(menu.size() == 0 && !menu.clickMenuButton(player, GoBoardMakerMenu.SIZE_BUTTON + 3),
            "A small line count must reject unsupported footprints");
        menu.clickMenuButton(player, GoBoardMakerMenu.SIZE_BUTTON + 1);
        var output = BuiltInRegistries.ITEM.getValue(McGo.id("iron_9_big_go_board"));
        helper.assertTrue(menu.clickMenuButton(player, GoBoardMakerMenu.CRAFT)
            && menu.getSlot(GoBoardMakerMenu.MATERIAL).getItem().getCount() == 42
            && menu.getSlot(GoBoardMakerMenu.INK).getItem().getCount() == 3
            && menu.getSlot(GoBoardMakerMenu.WATER).getItem().isEmpty()
            && player.getInventory().countItem(output) == 1 && player.getInventory().countItem(Items.BUCKET) == 1,
            "Crafting must charge eight materials, two ink sacs, and one bucket of water");
        helper.assertTrue(!menu.clickMenuButton(player, GoBoardMakerMenu.CRAFT), "The used water must not be reused");
        helper.assertTrue(!menu.clickMenuButton(player, 4), "The old spirit design cannot be selected by a network button");
        menu.clickMenuButton(player, GoBoardMakerMenu.GOMOKU);
        material.set(new ItemStack(Items.OAK_PLANKS, 2));
        menu.getSlot(GoBoardMakerMenu.WATER).set(new ItemStack(Items.WATER_BUCKET));
        helper.assertTrue(menu.clickMenuButton(player, GoBoardMakerMenu.CRAFT)
            && player.getInventory().countItem(McGo.GOMOKU_BOARD.asItem()) == 1, "Gomoku must remain craftable");
        // Leave one slot: the board must be kept before returning the empty bucket.
        for (int i = 0; i < 35; i++) player.getInventory().setItem(i, new ItemStack(Items.COBBLESTONE, 64));
        player.getInventory().setItem(35, ItemStack.EMPTY);
        material.set(new ItemStack(Items.OAK_PLANKS, 2));
        menu.getSlot(GoBoardMakerMenu.INK).set(new ItemStack(Items.INK_SAC, 3));
        menu.getSlot(GoBoardMakerMenu.WATER).set(new ItemStack(Items.WATER_BUCKET));
        helper.assertTrue(menu.clickMenuButton(player, GoBoardMakerMenu.CRAFT)
            && player.getInventory().getItem(35).is(McGo.GOMOKU_BOARD.asItem()), "Last slot is for the board");
        player.getInventory().setItem(0, ItemStack.EMPTY);
        world.removeBlock(pos, false);
        helper.assertTrue(!menu.stillValid(player), "Breaking the station must invalidate the session");
        menu.removed(player);
        helper.assertTrue(player.getInventory().countItem(Items.INK_SAC) == 2, "Closing returns unused ingredients");
        helper.succeed();
    }

    @GameTest
    public void hallSpiritBoardRollsOneAmongThreeRareResults(GameTestHelper helper) {
        var world = helper.getLevel();
        var id = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.PROCESSOR_LIST,
            McGo.id("go_hall_spirit_board"));
        var processor = world.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.PROCESSOR_LIST)
            .getOrThrow(id).value().list().getFirst();
        var outcomes = new java.util.HashMap<net.minecraft.world.level.block.Block, Integer>();
        var settings = new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings();
        BlockPos origin = helper.absolutePos(BlockPos.ZERO);
        int x0 = origin.getX() & ~15, z0 = origin.getZ() & ~15;
        for (int i = 0; i < 2048; i++) {
            var position = new BlockPos(x0 + i % 16, origin.getY() + i / 256, z0 + i / 16 % 16);
            var marker = new net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo(
                position, Blocks.BLUE_GLAZED_TERRACOTTA.defaultBlockState(), null);
            var result = processor.processBlock(world, BlockPos.ZERO, BlockPos.ZERO, marker, marker, settings).state();
            outcomes.merge(result.getBlock(), 1, Integer::sum);
        }
        int misses = outcomes.getOrDefault(Blocks.AIR, 0);
        helper.assertTrue(misses > 1700 && misses < 1950 && outcomes.size() == 4,
            "A single slot must usually produce air and sometimes each of the three spirit boards");
        for (GoSpiritKind spirit : GoSpiritKind.values()) {
            var board = BuiltInRegistries.BLOCK.getValue(McGo.id(spirit.id() + "_spirit_board"));
            helper.assertTrue(outcomes.getOrDefault(board, 0) > 40, "Every spirit must have its own chance to generate");
        }
        helper.succeed();
    }

    @GameTest
    public void gomokuHasIndependentRulesAndPersistsItsWinner(GameTestHelper helper) {
        var world = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var state = McGo.GOMOKU_BOARD.defaultBlockState();
        world.setBlockAndUpdate(pos, state);
        var board = (GoGomoku) world.getBlockEntity(pos);
        helper.assertTrue(GoFurniture.boardAt(world, pos) == null, "Go tools must never resolve a Gomoku board");
        helper.assertTrue(!board.place(1, (byte) 2) && board.place(1, (byte) 1), "Black must go first");
        helper.assertTrue(!board.place(1, (byte) 2) && board.place(0, (byte) 2)
            && board.place(15, (byte) 3) && board.stoneAt(0) == 2,
            "Gomoku must reject occupied points and leave surrounded stones in place");
        for (int i = 0; i < 5; i++) {
            helper.assertTrue(board.place(45 + i, (byte) 2), "White must be able to complete a five");
            if (i != 4) helper.assertTrue(board.place(75 + i, (byte) 1), "Black must be able to take its turn");
        }
        helper.assertTrue(board.winner() == GoGame.WHITE && !board.place(106, (byte) 1),
            "A completed five must lock the game");
        var loaded = new GoGomoku(pos, state);
        loaded.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(
            net.minecraft.util.ProblemReporter.DISCARDING, world.registryAccess(), board.getUpdateTag(world.registryAccess())));
        helper.assertTrue(loaded.winner() == GoGame.WHITE && loaded.stoneAt(15) == 3,
            "The update packet must preserve the winner and stone material");
        helper.assertTrue(board.take(47) == GoGame.WHITE && !board.finished() && board.turn() == GoGame.WHITE,
            "Picking up a stone that breaks the winning line must restore play");
        var cleanerUser = helper.makeMockServerPlayerInLevel();
        var brush = new ItemStack(McGo.CLEANER);
        ((GoGomokuBlock) state.getBlock()).useItemOn(brush, state, world, pos, cleanerUser, InteractionHand.MAIN_HAND,
            new BlockHitResult(board.surface(15, GoBoard.HEIGHT), Direction.UP, pos, false));
        helper.assertTrue(brush.getCount() == 1, "The cleaner must be reusable");
        helper.assertTrue(board.turn() == GoGame.BLACK && !board.finished() && board.stoneAt(15) == 0,
            "Resetting a finished game must clear the board and restore black's turn");
        helper.succeed();
    }

    @GameTest
    public void koSurvivesSaveAndLoad(GameTestHelper helper) {
        byte[] stones = new byte[GoGame.POINTS];
        stones[at(0, 1)] = 1;
        stones[at(1, 0)] = 3;
        stones[at(2, 1)] = 5;
        stones[at(1, 1)] = 6;
        stones[at(0, 2)] = 2;
        stones[at(2, 2)] = 4;
        stones[at(1, 3)] = 2;
        GoGame game = fixture(stones, GoGame.WHITE);

        GoGame.Move capture = game.play(at(1, 2), (byte) 3, GoGame.BLACK);
        helper.assertTrue(capture.accepted() && capture.captures().equals(List.of((byte) 6)),
            "Capturing a white diamond stone must preserve its palette entry");
        helper.assertTrue(game.play(at(1, 1), (byte) 4, GoGame.WHITE).rejection() == GoGame.Rejection.REPEAT,
            "Immediate recapture must be rejected even with a different material");
        GoGame reloaded = new GoGame();
        reloaded.load(game.boardData(), game.historyData(), game.deadData(), game.turn(), game.phase(),
            game.passes(), game.confirmed());
        helper.assertTrue(reloaded.play(at(1, 1), (byte) 2, GoGame.WHITE).rejection() == GoGame.Rejection.REPEAT,
            "Reconnecting to a saved board must preserve ko");
        helper.assertTrue(reloaded.play(at(15, 15), (byte) 2, GoGame.WHITE).accepted()
            && reloaded.play(at(16, 15), (byte) 1, GoGame.BLACK).accepted()
            && reloaded.play(at(1, 1), (byte) 2, GoGame.WHITE).accepted(),
            "Recapture after an intervening exchange must be allowed");
        helper.succeed();
    }

    @GameTest
    public void suicideAndMultipleCaptures(GameTestHelper helper) {
        byte[] stones = new byte[GoGame.POINTS];
        stones[at(1, 0)] = 2;
        stones[at(0, 1)] = 4;
        GoGame game = fixture(stones, GoGame.BLACK);
        helper.assertTrue(game.play(0, (byte) 1, GoGame.BLACK).rejection() == GoGame.Rejection.SUICIDE,
            "Playing in an empty corner surrounded by live opponents is suicide");
        stones[at(2, 0)] = 1;
        stones[at(1, 1)] = 3;
        stones[at(0, 2)] = 5;
        game = fixture(stones, GoGame.BLACK);
        GoGame.Move move = game.play(0, (byte) 1, GoGame.BLACK);
        helper.assertTrue(move.accepted() && move.captures().containsAll(List.of((byte) 2, (byte) 4))
            && move.captures().size() == 2, "Two enemy groups are removed before checking the new group's liberties");
        helper.succeed();
    }

    @GameTest
    public void scoringAndKomi(GameTestHelper helper) {
        byte[] stones = new byte[GoGame.POINTS];
        java.util.Arrays.fill(stones, 0, 185, (byte) 1);
        java.util.Arrays.fill(stones, 185, stones.length, (byte) 2);
        GoGame game = fixture(stones, GoGame.BLACK);
        helper.assertTrue(game.pass(1) && game.pass(2) && game.phase() == GoGame.Phase.SCORING,
            "Two passes must start scoring");
        helper.assertTrue(game.toggleDead(0, 1) && game.confirm(1) && game.toggleDead(0, 2)
            && game.confirmed() == 0, "Changing a dead group invalidates previous confirmations");
        helper.assertTrue(game.resume(2) && game.pass(1) && game.pass(2) && game.confirm(1)
            && game.confirm(2) && game.phase() == GoGame.Phase.FINISHED, "Both players must confirm final scoring");
        helper.assertTrue(game.score().blackMarginQuarters() == 3, "185 against 176 is Black +0.75 stones");
        helper.succeed();
    }

    @GameTest
    public void lastPlacedPointSurvivesSaveAndOlderRecords(GameTestHelper helper) {
        BlockPos position = new BlockPos(1, 1, 1);
        helper.setBlock(position, BuiltInRegistries.BLOCK.getValue(McGo.id("oak_go_board")));
        BlockPos worldPosition = helper.absolutePos(position);
        GoBoard board = (GoBoard) helper.getLevel().getBlockEntity(worldPosition);
        GoGame game = board.game();
        int first = at(3, 3), latest = at(4, 3);
        helper.assertTrue(game.lastPlacedPoint() == -1, "A new board should have no last stone");
        game.play(first, (byte) GoGame.BLACK, GoGame.BLACK);
        game.play(latest, (byte) GoGame.WHITE, GoGame.WHITE);
        game.preview(at(4, 4), (byte) GoGame.BLACK, GoGame.BLACK);
        game.play(first, (byte) GoGame.BLACK, GoGame.BLACK);
        game.pass(GoGame.BLACK);
        game.take(first);
        helper.assertTrue(game.lastPlacedPoint() == latest,
            "A preview, rejected move, pass, or pickup of another stone must preserve the marker");

        var registries = helper.getLevel().registryAccess();
        var saved = board.saveWithoutMetadata(registries);
        GoBoard reloaded = new GoBoard(worldPosition, board.getBlockState());
        reloaded.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(
            net.minecraft.util.ProblemReporter.DISCARDING, registries, saved));
        helper.assertTrue(reloaded.game().lastPlacedPoint() == latest, "The game save must preserve the last stone");

        saved.remove("last_placed_point");
        reloaded.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(
            net.minecraft.util.ProblemReporter.DISCARDING, registries, saved));
        helper.assertTrue(reloaded.game().lastPlacedPoint() == latest,
            "Existing boards should recover the last stone from their game record");
        game.take(latest);
        helper.assertTrue(game.lastPlacedPoint() == -1, "Picking up the marked stone should remove the marker");
        helper.succeed();
    }

    @GameTest
    public void bowlOverflowAndRemoval(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        BlockPos worldPos = helper.absolutePos(pos);
        helper.setBlock(pos, BuiltInRegistries.BLOCK.getValue(McGo.id("oak_go_bowl")));
        GoBowl bowl = (GoBowl) helper.getLevel().getBlockEntity(worldPos);
        for (int i = 0; i < 4; i++) bowl.put(new ItemStack(McGo.stoneItem((byte) 1), 64), (byte) 1);
        bowl.put(new ItemStack(McGo.stoneItem((byte) 1), 43), (byte) 1);
        ItemStack remaining = new ItemStack(McGo.stoneItem((byte) 6), 64);
        helper.assertTrue(bowl.put(remaining, (byte) 6) == 1 && remaining.getCount() == 63 && bowl.size() == 300,
            "A 299-stone bowl must accept exactly one stone");
        helper.assertTrue(McGo.stone(bowl.peek(2)) == 6, "Removing a white stone must preserve its material");
        bowl.removeOne((byte) 6);
        helper.setBlock(pos, Blocks.AIR);
        int dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(worldPos).inflate(1))
            .stream().mapToInt(item -> item.getItem().getCount()).sum();
        helper.assertTrue(dropped == 299, "Breaking a bowl must release its remaining stones");
        helper.succeed();
    }

    @GameTest
    public void twoSeatsAndOverflowCapture(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos pos = new BlockPos(1, 1, 1);
        BlockPos worldPos = helper.absolutePos(pos);
        GoFurniture block = (GoFurniture) BuiltInRegistries.BLOCK.getValue(McGo.id("oak_go_board"));
        helper.setBlock(pos, block);
        level.setBlockAndUpdate(worldPos.north().below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(worldPos.south().below(), Blocks.STONE.defaultBlockState());
        GoBoard board = (GoBoard) level.getBlockEntity(worldPos);
        var black = helper.makeMockServerPlayerInLevel();
        var white = helper.makeMockServerPlayerInLevel();
        black.setPos(Vec3.atBottomCenterOf(worldPos.north()));
        white.setPos(Vec3.atBottomCenterOf(worldPos.south()));
        var boardState = level.getBlockState(worldPos);
        var centerHit = new BlockHitResult(Vec3.atLowerCornerOf(worldPos).add(.5, GoBoard.HEIGHT, .5),
            Direction.UP, worldPos, false);
        block.useWithoutItem(boardState, level, worldPos, black, centerHit);
        block.useWithoutItem(boardState, level, worldPos, white, centerHit);
        helper.assertTrue(!black.isPassenger() && !white.isPassenger(), "Boards must not seat players");

        byte[] position = new byte[GoGame.POINTS];
        position[at(0, 0)] = 6;
        position[at(1, 0)] = 1;
        board.game().load(Base64.getEncoder().encodeToString(position), List.of(), "", GoGame.BLACK,
            GoGame.Phase.PLAY, 0, 0);
        for (int slot = 0; slot < black.getInventory().getNonEquipmentItems().size(); slot++) {
            black.getInventory().setItem(slot, new ItemStack(Items.DIRT, 64));
        }
        black.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(McGo.stoneItem((byte) 1), 64));
        int target = at(0, 1);
        Vec3 hit = Vec3.atLowerCornerOf(worldPos).add(GoBoard.x(target), GoBoard.HEIGHT, GoBoard.z(target));
        block.useItemOn(black.getMainHandItem(), boardState, level, worldPos, black, InteractionHand.MAIN_HAND,
            new BlockHitResult(hit, Direction.UP, worldPos, false));
        helper.assertTrue(board.game().at(target) == 1 && board.game().at(0) == 0
            && black.getMainHandItem().getCount() == 63 && board.game().turn() == GoGame.WHITE,
            "One accepted move should consume exactly one stone and switch turns");
        int dropped = level.getEntitiesOfClass(ItemEntity.class, new AABB(worldPos).inflate(3))
            .stream().filter(item -> McGo.stone(item.getItem()) == 6).mapToInt(item -> item.getItem().getCount()).sum();
        helper.assertTrue(dropped == 1, "The full inventory must drop the captured white diamond stone");

        var extra = new ItemStack(McGo.stoneItem((byte) 9));
        block.useItemOn(extra, boardState, level, worldPos, black, InteractionHand.MAIN_HAND, centerHit);
        helper.assertTrue(board.game().at(180) == 9, "Black can play consecutive moves");
        block.useWithoutItem(boardState, level, worldPos, white, centerHit);
        helper.assertTrue(McGo.stone(white.getMainHandItem()) == 9 && board.game().at(180) == 0,
            "Empty hand must lift the actual stone");
        var kifu = board.game().kifu();
        var replay = kifu.start();
        kifu.moves().forEach(move -> GoKifu.replay(replay, move));
        helper.assertTrue(replay.at(0) == 0 && replay.at(target) == 1, "Kifu replay must include captures");
        helper.assertTrue(replay.at(180) == 0, "The recording must replay manual pickups");
        block.useItemOn(new ItemStack(McGo.CLEANER), boardState, level, worldPos, black, InteractionHand.MAIN_HAND, centerHit);
        helper.assertTrue(board.game().at(target) == 0, "Brush must clear the board");
        int cleared = level.getEntitiesOfClass(ItemEntity.class, new AABB(worldPos).inflate(3))
            .stream().filter(item -> McGo.stone(item.getItem()) == 1).mapToInt(item -> item.getItem().getCount()).sum();
        helper.assertTrue(cleared == 2, "Clearing must return all remaining stones exactly once");
        helper.succeed();
    }

    @GameTest
    public void areaIncludesLiveStonesAndEnclosedPoints(GameTestHelper helper) {
        byte[] stones = new byte[GoGame.POINTS];
        stones[at(1, 0)] = 7;
        stones[at(1, 2)] = 9;
        stones[at(0, 1)] = 7;
        stones[at(2, 1)] = 9;
        stones[at(17, 17)] = 10;
        GoGame game = fixture(stones, GoGame.BLACK);
        GoGame.Territory territory = game.territory(false);
        GoGame.Score score = territory.score();
        helper.assertTrue(score.blackStones() == 4 && score.whiteStones() == 1 && score.blackEmpty() == 2
            && score.whiteEmpty() == 0 && score.unassigned() == 354, "Area includes enclosed territory and shared points");
        GoGame read = GoReading.from(game, true).position();
        GoGame.Territory handheld = GoReading.from(game, false).position().territory(false);
        helper.assertTrue(handheld.score().blackEmpty() == 2 && territory.ownerAt(at(0, 0)) == GoGame.BLACK
            && territory.ownerAt(at(8, 8)) == 0 && territory.ownerAt(at(17, 17)) == GoGame.WHITE,
            "The two devices must count the corner and agree on territory ownership");
        read.markForCounting(at(17, 17));
        helper.assertTrue(read.score(false).whiteStones() == 0 && read.territory(false).ownerAt(at(17, 17)) == GoGame.BLACK
            && game.at(at(17, 17)) == 10,
            "Counting dead stones must leave the actual game untouched");
        helper.succeed();
    }

    private static int at(int x, int z) { return x + z * GoGame.SIZE; }

    @GameTest
    public void openPositionUsesKataGoLeadAndOwnership(GameTestHelper helper) {
        byte[] stones = new byte[GoGame.POINTS];
        for (int p : new int[] {at(16, 2), at(10, 6), at(9, 8)}) stones[p] = 1;
        for (int p : new int[] {at(4, 1), at(2, 3), at(4, 6)}) stones[p] = 2;
        GoGame game = fixture(stones, GoGame.BLACK);
        char[] owners = new char[GoGame.POINTS];
        java.util.Arrays.fill(owners, GoAnalysis.encodeOwnership(0));
        owners[at(2, 2)] = GoAnalysis.encodeOwnership(-1);
        owners[at(16, 3)] = GoAnalysis.encodeOwnership(1);
        var analysis = new GoAnalysis(new String(owners), 32);
        var estimate = GoScoring.count(game, analysis);
        helper.assertTrue(!estimate.exact() && estimate.blackMarginTenths() == 32
            && estimate.territory().score().blackEmpty() == 1 && estimate.territory().score().whiteEmpty() == 1,
            "The winner and margin must come from KataGo even when the marked area is equal");
        helper.assertTrue(estimate.territory().ownerAt(at(2, 2)) == GoGame.WHITE
            && estimate.territory().ownerAt(at(16, 3)) == GoGame.BLACK
            && estimate.territory().ownerAt(at(17, 17)) == 0, "Only KataGo-owned points should receive markers");
        helper.assertTrue(!GoScoring.count(game, GoAnalysis.UNAVAILABLE).ready(),
            "An unfinished board must have no result if KataGo is unavailable");
        helper.succeed();
    }

    @GameTest
    public void settledAreaCountsEyesAndSharesSeki(GameTestHelper helper) {
        byte[] stones = new byte[81];
        for (int point = 0; point < stones.length; point++) stones[point] = (byte) (point % 9 < 5 ? 1 : 2);
        stones[20] = stones[38] = stones[24] = stones[42] = 0;
        var game = new GoGame(9);
        game.load(java.util.Base64.getEncoder().encodeToString(stones), java.util.List.of(), "", GoGame.BLACK,
            GoGame.Phase.PLAY, 0, 0);
        var exact = GoScoring.count(game, GoAnalysis.UNAVAILABLE);
        helper.assertTrue(exact.exact() && exact.blackArea() == 45 && exact.whiteArea() == 36
            && exact.blackMarginTenths() == 15, "Chinese scoring counts living stones and eyes and subtracts komi");
        stones[20] = stones[38] = 1;
        stones[24] = stones[42] = 2;
        stones[32] = stones[50] = 0;
        game.load(java.util.Base64.getEncoder().encodeToString(stones), java.util.List.of(), "", GoGame.BLACK,
            GoGame.Phase.PLAY, 0, 0);
        var seki = GoScoring.count(game, GoAnalysis.UNAVAILABLE);
        helper.assertTrue(seki.exact() && seki.blackArea() == 46 && seki.whiteArea() == 35
            && seki.territory().score().unassigned() == 2, "Unfillable shared liberties must count half for each side");
        stones[68] = 0;
        game.load(java.util.Base64.getEncoder().encodeToString(stones), java.util.List.of(), "", GoGame.BLACK,
            GoGame.Phase.PLAY, 0, 0);
        helper.assertTrue(!GoScoring.count(game, GoAnalysis.UNAVAILABLE).exact(),
            "Playable shared liberties must route unfinished games to KataGo");
        helper.succeed();
    }

    @GameTest
    public void ownershipProtocolAndHistory(GameTestHelper helper) {
        var game = new GoGame(9);
        game.play(0, (byte) GoGame.BLACK, GoGame.BLACK);
        game.play(80, (byte) GoGame.WHITE, GoGame.WHITE);
        game.pass(GoGame.BLACK);
        game.pass(GoGame.WHITE);
        var query = com.google.gson.JsonParser.parseString(GoKataGo.ownershipQuery(game)).getAsJsonObject();
        helper.assertTrue(query.getAsJsonArray("moves").toString().equals("[[\"B\",\"A9\"],[\"W\",\"J1\"]]"),
            "Terminal passes must not force the analysis engine to score an unfinished game");
        game.take(0);
        query = com.google.gson.JsonParser.parseString(GoKataGo.ownershipQuery(game)).getAsJsonObject();
        helper.assertTrue(query.getAsJsonArray("initialStones").toString().equals("[[\"W\",\"J1\"]]"),
            "Manual edits must import the current position");
        var analysis = GoKataGo.readOwnership("{\"rootInfo\":{\"scoreLead\":-7.54},\"ownership\":[1,0.1,-0.8]}", 3);
        helper.assertTrue(analysis.ready() && analysis.blackLeadTenths() == -75 && analysis.biasAt(0) == 1
            && analysis.biasAt(1) == .1f && analysis.ownerAt(1) == 0 && analysis.biasAt(2) == -.8f,
            "Weak ownership must remain available for rendering and strong ownership must retain the engine's perspective");
        helper.succeed();
    }

    @GameTest
    public void largeKifuTilesJoinAtCenter(GameTestHelper helper) {
        GoGame game = new GoGame();
        game.play(at(9, 9), (byte) 1, GoGame.BLACK);
        game.play(at(2, 2), (byte) 2, GoGame.WHITE);
        byte center = net.minecraft.world.level.material.MapColor.COLOR_BLACK
            .getPackedId(net.minecraft.world.level.material.MapColor.Brightness.NORMAL);
        for (int tile = 1; tile <= 4; tile++) {
            var quarter = GoKifuMap.quarter(game, tile);
            helper.assertTrue(quarter.lastPosition().at(at(2, 2)) == (tile == 1 ? 2 : 0),
                "Each sheet must retain only the selected quarter");
            int x = tile % 2 == 1 ? 127 : 0;
            int z = tile <= 2 ? 127 : 0;
            helper.assertTrue(GoKifuMap.pixels(quarter)[z * 128 + x] == center,
                "A stone at the center must join across all four sheets");
            var stack = new ItemStack(McGo.RECORD);
            GoKifuMap.attach(helper.getLevel(), stack, quarter);
            var frame = new net.minecraft.world.entity.decoration.ItemFrame(helper.getLevel(), BlockPos.ZERO, Direction.NORTH);
            var data = helper.getLevel().getMapData(frame.getFramedMapId(stack));
            helper.assertTrue(data.locked && data.colors[z * 128 + x] == center,
                "A sheet must use the actual saved map read by an item frame");
        }
        helper.succeed();
    }

    @GameTest
    public void largeBoardUsesOneGameAndOneDrop(GameTestHelper helper) {
        var world = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(1, 1, 1));
        BlockPos corner = origin.south().east();
        var item = BuiltInRegistries.ITEM.getValue(McGo.id("oak_big_go_board"));
        world.setBlockAndUpdate(origin.below(), Blocks.STONE.defaultBlockState());
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(origin), Direction.UP, origin.below(), false);
        var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
        var context = new net.minecraft.world.item.context.BlockPlaceContext(player, InteractionHand.MAIN_HAND,
            player.getMainHandItem(), hit);
        world.setBlockAndUpdate(corner, Blocks.STONE.defaultBlockState());
        ((net.minecraft.world.item.BlockItem) item).place(context);
        helper.assertTrue(world.getBlockState(origin).isAir() && world.getBlockState(corner).is(Blocks.STONE),
            "A blocked corner must prevent placement without replacing any blocks");
        world.setBlockAndUpdate(corner, Blocks.AIR.defaultBlockState());
        ((net.minecraft.world.item.BlockItem) item).place(context);
        GoBoard board = GoFurniture.boardAt(world, origin);
        helper.assertTrue(board != null && board.span() == 2 && board == GoFurniture.boardAt(world, corner)
            && board == GoFurniture.boardAt(world, origin.east()) && board == GoFurniture.boardAt(world, origin.south()),
            "Each large board quarter must resolve to the same game");
        for (int point = 0; point < GoGame.POINTS; point++) {
            Vec3 surface = Vec3.atLowerCornerOf(origin).add(2 * GoBoard.x(point), GoBoard.HEIGHT, 2 * GoBoard.z(point));
            helper.assertTrue(board.point(surface) == point, "All intersections must use the expanded geometry");
        }
        board.game().play(360, (byte) 7, GoGame.BLACK);
        var brushUser = helper.makeMockServerPlayerInLevel();
        var large = (GoFurniture) world.getBlockState(corner).getBlock();
        large.useItemOn(new ItemStack(McGo.CLEANER), world.getBlockState(corner), world, corner,
            brushUser, InteractionHand.MAIN_HAND, new BlockHitResult(corner.getCenter(), Direction.UP, corner, false));
        helper.assertTrue(board.game().at(360) == 0, "A brush on a satellite corner must clear the shared board");
        world.destroyBlock(corner, true);
        helper.assertTrue(world.getBlockState(origin).isAir() && world.getBlockState(origin.east()).isAir()
            && world.getBlockState(origin.south()).isAir() && world.getBlockState(corner).isAir(),
            "Breaking a corner must remove the entire board");
        var drops = world.getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(2));
        helper.assertTrue(drops.stream().filter(drop -> drop.getItem().is(item)).mapToInt(drop -> drop.getItem().getCount()).sum() == 1
            && drops.stream().filter(drop -> McGo.stone(drop.getItem()) == 7).mapToInt(drop -> drop.getItem().getCount()).sum() == 1,
            "Breaking any corner must drop one board item and all remaining stones once");
        helper.succeed();
    }

    @GameTest
    public void giantKifuKeepsNineIndependentTiles(GameTestHelper helper) {
        GoGame game = new GoGame();
        for (int tile = 5; tile <= 13; tile++) {
            int x = 3 + (tile - 5) % 3 * 6;
            int z = 3 + (tile - 5) / 3 * 6;
            game.play(at(x, z), (byte) 1, GoGame.BLACK);
        }
        for (int tile = 5; tile <= 13; tile++) {
            var sheet = GoKifuMap.quarter(game, tile);
            var position = sheet.lastPosition();
            int x = 3 + (tile - 5) % 3 * 6;
            int z = 3 + (tile - 5) / 3 * 6;
            helper.assertTrue(sheet.tile() == tile && position.at(at(x, z)) == 1
                && position.score(false).blackStones() == 1,
                "Each giant-board sheet must retain its own portion of the position");
        }
        helper.succeed();
    }

    @GameTest
    public void elderReadsAtariBeforePlayingElsewhere(GameTestHelper helper) {
        byte[] stones = new byte[GoGame.POINTS];
        stones[at(4, 3)] = stones[at(3, 4)] = stones[at(5, 4)] = GoGame.WHITE;
        stones[at(4, 4)] = GoGame.BLACK;
        GoGame game = fixture(stones, GoGame.WHITE);
        helper.assertTrue(GoElderAi.choose(game, GoGame.WHITE) == at(4, 5),
            "The elder must capture the black stone in atari");
        for (int i = 0; i < stones.length; i++) if (stones[i] != 0) stones[i] = (byte) GoGame.opposite(stones[i]);
        game = fixture(stones, GoGame.WHITE);
        helper.assertTrue(GoElderAi.choose(game, GoGame.WHITE) == at(4, 5),
            "The elder must extend its threatened white stone");
        helper.succeed();
    }

    @GameTest
    public void grandKifuUsesTwentyFiveSlices(GameTestHelper helper) {
        var game = new GoGame();
        for (int tile = 0; tile < 25; tile++) {
            int x = 1 + 4 * (tile % 5);
            int z = 1 + 4 * (tile / 5);
            game.play(at(x, z), (byte) GoGame.WHITE, GoGame.WHITE);
        }
        for (int tile = 0; tile < 25; tile++) {
            var sheet = GoKifuMap.quarter(game, GoKifuMap.firstTile(5) + tile);
            int x = 1 + 4 * (tile % 5);
            int z = 1 + 4 * (tile / 5);
            helper.assertTrue(sheet.lastPosition().at(at(x, z)) == GoGame.WHITE
                && GoKifuMap.pixels(sheet).length == 128 * 128, "Each grand slice must contain its own intersection");
        }
        helper.succeed();
    }

    private static GoGame fixture(byte[] stones, int turn) {
        GoGame game = new GoGame();
        game.load(Base64.getEncoder().encodeToString(stones), List.of(), "", turn, GoGame.Phase.PLAY, 0, 0);
        return game;
    }
}
