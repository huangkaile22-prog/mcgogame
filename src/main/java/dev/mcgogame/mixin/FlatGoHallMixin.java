package dev.mcgogame.mixin;

import dev.mcgogame.McGo;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FlatLevelSource.class)
abstract class FlatGoHallMixin {
    private static final ResourceKey<StructureSet> GO_HALLS = ResourceKey.create(Registries.STRUCTURE_SET, McGo.id("go_halls"));
    private static final ResourceKey<StructureSet> VILLAGES = ResourceKey.create(Registries.STRUCTURE_SET,
        Identifier.withDefaultNamespace("villages"));

    @Inject(method = "createState", at = @At("HEAD"), cancellable = true)
    private void mcgogame$addGoHalls(HolderLookup<StructureSet> lookup, RandomState random, long seed,
                                     CallbackInfoReturnable<ChunkGeneratorStructureState> result) {
        FlatLevelSource flat = (FlatLevelSource) (Object) this;
        var overrides = flat.settings().structureOverrides();
        if (overrides.isEmpty()) return;
        // Keep the selected flat preset's other structures and honor Generate Structures.
        Stream<Holder<StructureSet>> selected = Stream.concat(
            overrides.get().stream().filter(holder -> !holder.is(GO_HALLS) && !holder.is(VILLAGES)),
            Stream.of(VILLAGES, GO_HALLS).flatMap(key -> lookup.get(key).stream()));
        result.setReturnValue(ChunkGeneratorStructureState.createForFlat(random, seed, flat.getBiomeSource(), selected));
    }
}
