package dev.mcgogame;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

final class GoVillagePlayers {
    private static final AttachmentType<Boolean> CHECKED = AttachmentRegistry.createPersistent(
        McGo.id("village_player_checked"), Codec.BOOL);
    private static final long VILLAGE_SALT = 728453156053L;

    private GoVillagePlayers() {}

    static void register() { ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> populate(level, chunk)); }

    private static void populate(ServerLevel level, LevelChunk chunk) {
        if (!level.dimension().equals(Level.OVERWORLD) || chunk.hasAttached(CHECKED) || chunk.getAllStarts().isEmpty()) return;
        var structures = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        boolean village = chunk.getAllStarts().entrySet().stream()
            .anyMatch(entry -> entry.getValue().isValid() && structures.wrapAsHolder(entry.getKey()).is(StructureTags.VILLAGE));
        if (!village) return;
        var random = randomFor(level.getSeed(), chunk.getPos());
        // Only the start chunk rolls. The persistent attachment also records unsuccessful rolls.
        chunk.setAttached(CHECKED, true);
        if (random.nextInt(100) >= 60) return;
        BlockPos position = findPosition(level, chunk, random);
        if (position == null) return;
        var npc = McGo.ELDER.create(level, EntitySpawnReason.STRUCTURE);
        if (npc == null) return;
        npc.setRank(GoElder.randomRank(random));
        npc.setPos(position.getX() + .5, position.getY(), position.getZ() + .5);
        level.addFreshEntity(npc);
    }

    static boolean shouldPopulate(long seed, net.minecraft.world.level.ChunkPos chunk) {
        return randomFor(seed, chunk).nextInt(100) < 60;
    }

    private static RandomSource randomFor(long seed, net.minecraft.world.level.ChunkPos chunk) {
        return RandomSource.create(seed ^ chunk.pack() ^ VILLAGE_SALT);
    }

    private static BlockPos findPosition(ServerLevel level, LevelChunk chunk, RandomSource random) {
        int minX = chunk.getPos().getMiddleBlockX() - 7;
        int minZ = chunk.getPos().getMiddleBlockZ() - 7;
        BlockPos fallback = null;
        for (int i = 0; i < 40; i++) {
            int x = minX + 2 + random.nextInt(12), z = minZ + 2 + random.nextInt(12);
            int feet = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) + 1;
            BlockPos pos = new BlockPos(x, feet, z);
            if (!level.isInWorldBounds(pos) || !chunk.getBlockState(pos).isAir()
                || !chunk.getBlockState(pos.above()).isAir()) continue;
            var floor = chunk.getBlockState(pos.below());
            if (floor.is(Blocks.DIRT_PATH) || floor.is(Blocks.GRASS_BLOCK) || floor.is(Blocks.SAND)
                || floor.is(Blocks.PODZOL) || floor.is(Blocks.SNOW_BLOCK)) return pos;
            if (fallback == null && floor.isSolidRender() && floor.getFluidState().isEmpty()) fallback = pos;
        }
        return fallback;
    }
}
