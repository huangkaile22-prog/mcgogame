package dev.mcgogame.client;

public interface GoAvatarPose {
    static float fanWave(float age) {
        return net.minecraft.util.Mth.sin(age * .155f);
    }

    boolean mcgogame$isSeated();

    void mcgogame$setSeated(boolean seated);

    float mcgogame$reach();

    void mcgogame$setReach(float reach);

    GoPlayerPlacement.Pose mcgogame$placement();

    void mcgogame$setPlacement(GoPlayerPlacement.Pose placement);

    boolean mcgogame$isFanning();

    void mcgogame$setFanning(boolean fanning);
}
