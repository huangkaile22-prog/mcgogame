package dev.mcgogame;

import net.minecraft.network.chat.Component;

public enum GoSpiritKind {
    SAI("sai", 0xffc3a3ff),
    CHU_YING("chu_ying", 0xff80f1df),
    KE_JIE("ke_jie", 0xff85cfff);

    private static final GoSpiritKind[] VALUES = values();
    private final String id;
    private final int tint;

    GoSpiritKind(String id, int tint) {
        this.id = id;
        this.tint = tint;
    }

    public String id() { return id; }
    public int tint() { return tint; }
    public Component title() { return Component.translatable("mcgogame.spirit." + id); }
    public static GoSpiritKind byId(int index) { return VALUES[Math.clamp(index, 0, VALUES.length - 1)]; }
}
