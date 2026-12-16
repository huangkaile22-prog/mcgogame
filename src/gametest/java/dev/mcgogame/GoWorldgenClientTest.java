package dev.mcgogame;

import com.mojang.logging.LogUtils;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;

public final class GoWorldgenClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        for (boolean flat : new boolean[] {true, false}) {
            try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false)
                    .adjustSettings(settings -> {
                        var preset = flat ? WorldPresets.FLAT : WorldPresets.NORMAL;
                        settings.setWorldType(settings.getNormalPresetList().stream()
                            .filter(entry -> entry.preset().is(preset)).findFirst().orElseThrow());
                        settings.setSeed("148728145");
                        settings.setGenerateStructures(true);
                    }).create()) {
                world.getClientLevel().waitForChunksRender();
                verifyHall(context, world, false, flat, new BlockPos(4800, 0, -3600));
                if (flat) {
                    verifyHall(context, world, true, true, BlockPos.ZERO);
                    verifyVillage(context, world);
                }
            }
        }
    }

    private static void verifyHall(ClientGameTestContext context, TestSingleplayerContext world,
                                   boolean large, boolean flat, BlockPos origin) {
        AtomicReference<AABB> bounds = new AtomicReference<>();
        AtomicReference<BlockPos> station = new AtomicReference<>();
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var level = player.level();
            String name = large ? "large_go_hall" : "small_go_hall";
            var structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE)
                .getOrThrow(ResourceKey.create(Registries.STRUCTURE, McGo.id(name)));
            var found = level.getChunkSource().getGenerator()
                .findNearestMapStructure(level, HolderSet.direct(structure), origin, 10, false);
            if (found == null) throw new AssertionError("Cannot locate " + name + " (flat=" + flat + ")");
            if (!origin.equals(BlockPos.ZERO) && found.getFirst().distSqr(BlockPos.ZERO) < 3500 * 3500) {
                throw new AssertionError("Expected a hall thousands of blocks from spawn, found " + found.getFirst());
            }
            LogUtils.getLogger().info("Located {} for flat={} near {} at {}", name, flat, origin, found.getFirst());
            ChunkPos chunk = ChunkPos.containing(found.getFirst());
            var start = level.getChunk(chunk.x(), chunk.z()).getStartForStructure(structure.value());
            if (start == null || !start.isValid()) throw new AssertionError("Located hall has no valid start");
            var box = start.getPieces().getFirst().getBoundingBox();
            var min = ChunkPos.containing(new BlockPos(box.minX(), box.minY(), box.minZ()));
            var max = ChunkPos.containing(new BlockPos(box.maxX(), box.maxY(), box.maxZ()));
            for (int cz = min.z(); cz <= max.z(); cz++) for (int cx = min.x(); cx <= max.x(); cx++) level.getChunk(cx, cz);
            var chunks = new AABB(box.minX(), box.minY(), box.minZ(), box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1);
            bounds.set(chunks);
            int boards = 0, filledBowls = 0, doors = 0, spiritBoards = 0;
            for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(box.minX(), box.minY(), box.minZ()),
                     new BlockPos(box.maxX(), box.maxY(), box.maxZ()))) {
                if (level.getBlockEntity(pos) instanceof GoBoard go && go.isHallBoard()) {
                    boards++;
                    station.compareAndSet(null, pos.immutable());
                }
                if (level.getBlockEntity(pos) instanceof GoBowl bowl && bowl.size() == 88) filledBowls++;
                if (level.getBlockEntity(pos) instanceof GoSpiritBoard) spiritBoards++;
                var block = level.getBlockState(pos);
                if (block.is(McGo.CUSHION) && block.hasBlockEntity())
                    throw new AssertionError("Seat advertises nonexistent block entity at " + pos);
                if (block.is(Blocks.BLUE_GLAZED_TERRACOTTA)) throw new AssertionError("Unprocessed spirit board marker");
                if (block.is(Blocks.DARK_OAK_DOOR) && block.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
                    if (!level.getBlockState(pos.above()).is(Blocks.DARK_OAK_DOOR))
                        throw new AssertionError("Generated door is missing its upper half at " + pos);
                    if (level.isEmptyBlock(pos.above(2))) throw new AssertionError("Missing door lintel at " + pos);
                    doors++;
                }
            }
            if (boards != (large ? 5 : 3) || filledBowls != 2 * boards)
                throw new AssertionError("Generated furnishings missing: " + boards + " boards and " + filledBowls + " bowls");
            if (spiritBoards > 1) throw new AssertionError("A hall generated more than one spirit board");
            if (doors != (large ? 6 : 4)) throw new AssertionError("Generated hall has " + doors + " door leaves");
            // Check all four wall runs regardless of template rotation.
            for (int x = box.minX() + 2; x <= box.maxX() - 2; x++) {
                for (int z = box.minZ() + 2; z <= box.maxZ() - 2; z++) {
                    if (x != box.minX() + 2 && x != box.maxX() - 2 && z != box.minZ() + 2 && z != box.maxZ() - 2) continue;
                    for (int y = 1; y <= 6; y++) {
                        var wall = new BlockPos(x, station.get().getY() + y - 1, z);
                        if (level.isEmptyBlock(wall)) throw new AssertionError("Gap in hall wall at " + wall);
                    }
                }
            }
            var pos = station.get();
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                if (level.isEmptyBlock(pos.offset(x, 5, z))) throw new AssertionError("Open ceiling above hall station");
            }
            player.teleportTo(pos.getX() + 3.5, pos.getY(), pos.getZ() + .5);
        });
        context.waitFor(client -> client.level.getEntitiesOfClass(GoElder.class, bounds.get()).size() >= (large ? 4 : 2), 400);
        context.runOnClient(client -> client.player.lookAt(EntityAnchorArgument.Anchor.EYES,
            station.get().getCenter().add(0, .35, 0)));
        context.waitTicks(16);
        if (flat) {
            context.takeScreenshot(large ? "go-large-hall-interior" : "go-small-hall-interior");
            AtomicReference<BlockPos> exhibition = new AtomicReference<>();
            context.waitFor(client -> {
                var seated = client.level.getEntitiesOfClass(GoElder.class, bounds.get()).stream()
                    .filter(npc -> npc.getVehicle() instanceof GoSeat && !npc.matchOpponent().getString().isEmpty())
                    .toList();
                for (GoElder npc : seated) {
                    long age = client.level.getGameTime() - npc.animationStart();
                    if (npc.animationPoint() >= 0 && age >= 4 && age < GoElder.PLACE_RELEASE_TICK
                        && seated.stream().anyMatch(other -> other != npc && sameMatch(npc, other))) {
                        exhibition.set(npc.animationBoard());
                        return true;
                    }
                }
                return false;
            }, 600);
            context.runOnClient(client -> client.player.lookAt(EntityAnchorArgument.Anchor.EYES,
                exhibition.get().getCenter().add(0, .35, 0)));
            context.takeScreenshot(large ? "go-large-hall-seated-move" : "go-small-hall-seated-move");
            context.waitFor(client -> {
                var box = bounds.get();
                for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ),
                         BlockPos.containing(box.maxX - 1, box.maxY - 1, box.maxZ - 1))) {
                    if (client.level.getBlockEntity(pos) instanceof GoBoard board && board.game().lastPlacedPoint() >= 0) return true;
                }
                return false;
            }, 480);
            context.takeScreenshot(large ? "go-large-hall-exhibition" : "go-small-hall-exhibition");
        }
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            player.setGameMode(GameType.SPECTATOR);
            AABB area = bounds.get();
            player.teleportTo(area.minX - 5, station.get().getY() + 12, area.minZ - 8);
        });
        context.waitTicks(15);
        context.runOnClient(client -> client.player.lookAt(EntityAnchorArgument.Anchor.EYES, bounds.get().getCenter()));
        context.waitTicks(15);
        context.takeScreenshot(large ? "go-large-hall" : flat ? "go-small-hall" : "go-hall-overworld");
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            BlockPos floor = station.get();
            player.teleportTo(floor.getX() + 3.5, floor.getY(), floor.getZ() + .5);
            player.setGameMode(GameType.SURVIVAL);
        });
    }

    private static boolean sameMatch(GoElder first, GoElder second) {
        var left = (net.minecraft.network.chat.contents.TranslatableContents) first.matchSide().getContents();
        var right = (net.minecraft.network.chat.contents.TranslatableContents) second.matchSide().getContents();
        return left.getArgs()[0].equals(right.getArgs()[0]) && !left.getArgs()[1].equals(right.getArgs()[1]);
    }

    private static void verifyVillage(ClientGameTestContext context, TestSingleplayerContext world) {
        AtomicReference<AABB> expected = new AtomicReference<>();
        for (int i = 0; i < 7 && expected.get() == null; i++) {
            int index = i;
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                ServerLevel level = player.level();
                BlockPos found = level.findNearestMapStructure(StructureTags.VILLAGE, new BlockPos(750 + index * 900, 0, 0), 8, false);
                if (found == null) throw new AssertionError("Superflat should still generate villages");
                ChunkPos chunk = ChunkPos.containing(found);
                level.getChunk(chunk.x(), chunk.z());
                if (!GoVillagePlayers.shouldPopulate(level.getSeed(), chunk)) return;
                BlockPos meeting = chunk.getMiddleBlockPosition(level.getHeight(
                    net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, found.getX(), found.getZ()) + 2);
                var area = new AABB(meeting).inflate(25, 15, 25);
                expected.set(area);
                player.teleportTo(meeting.getX() + .5, meeting.getY(), meeting.getZ() + .5);
            });
        }
        if (expected.get() == null) throw new AssertionError("No village selected for a ranked player");
        context.waitFor(client -> client.level.getEntitiesOfClass(GoElder.class, expected.get()).size() == 1, 400);
        world.getServer().runOnServer(server -> {
            var player = server.getPlayerList().getPlayers().getFirst();
            var npcs = player.level().getEntitiesOfClass(GoElder.class, expected.get());
            if (npcs.size() != 1) throw new AssertionError("A village must have only one ranked player");
            var npc = npcs.getFirst();
            player.teleportTo(npc.getX() + 1, npc.getY(), npc.getZ() + 3);
        });
        context.waitTicks(12);
        context.runOnClient(client -> {
            var npcs = client.level.getEntitiesOfClass(GoElder.class, expected.get());
            if (!npcs.isEmpty()) client.player.lookAt(EntityAnchorArgument.Anchor.EYES, npcs.getFirst().getEyePosition());
        });
        context.waitTicks(10);
        context.takeScreenshot("go-player-in-village");
    }
}
