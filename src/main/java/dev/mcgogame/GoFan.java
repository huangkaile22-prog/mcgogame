package dev.mcgogame;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;

public final class GoFan extends Item {
    private final Map<ServerPlayer, Long> lastUse = new WeakHashMap<>();

    GoFan(Properties properties) { super(properties); }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (hand != InteractionHand.OFF_HAND || player.isSpectator()
            || getPlayerPOVHitResult(level, player, ClipContext.Fluid.NONE).getType() != HitResult.Type.MISS) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            long now = level.getGameTime();
            Long previous = lastUse.put(serverPlayer, now);
            // Vanilla repeats item use while the button is held.
            if (previous == null || now < previous || now - previous > 6) {
                var stack = player.getOffhandItem();
                if (stack.remove(McGo.FAN_ACTIVE) == null) stack.set(McGo.FAN_ACTIVE, net.minecraft.util.Unit.INSTANCE);
            }
        }
        return InteractionResult.CONSUME;
    }
}
