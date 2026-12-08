package dev.mcgogame.client.mixin;

import dev.mcgogame.client.GoAvatarPose;
import dev.mcgogame.client.GoPlayerPlacement;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(AvatarRenderState.class)
abstract class AvatarStateMixin implements GoAvatarPose {
    @Unique private boolean mcgogame$seated;
    @Unique private float mcgogame$reach;
    @Unique private GoPlayerPlacement.Pose mcgogame$placement;
    @Unique private boolean mcgogame$fanning;

    @Override
    public boolean mcgogame$isSeated() {
        return mcgogame$seated;
    }

    @Override
    public void mcgogame$setSeated(boolean seated) {
        mcgogame$seated = seated;
    }

    @Override
    public float mcgogame$reach() { return mcgogame$reach; }

    @Override
    public void mcgogame$setReach(float reach) { mcgogame$reach = reach; }

    @Override
    public GoPlayerPlacement.Pose mcgogame$placement() { return mcgogame$placement; }

    @Override
    public void mcgogame$setPlacement(GoPlayerPlacement.Pose placement) { mcgogame$placement = placement; }

    @Override
    public boolean mcgogame$isFanning() { return mcgogame$fanning; }

    @Override
    public void mcgogame$setFanning(boolean fanning) { mcgogame$fanning = fanning; }
}
