package dev.mcgogame;

import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;

final class GoMatchDirector extends Item {
    GoMatchDirector(Properties properties) {
        super(properties.component(DataComponents.LORE, new ItemLore(List.of(
            Component.translatable("mcgogame.director_tooltip").withStyle(ChatFormatting.GRAY),
            Component.translatable("mcgogame.director_tooltip_cancel").withStyle(ChatFormatting.GRAY)))));
    }

    static void select(ServerPlayer player, ItemStack stack, GoElder target) {
        UUID selected = stack.get(McGo.DIRECTOR_SELECTION);
        if (player.isShiftKeyDown()) {
            clear(player, stack);
        } else if (target.getUUID().equals(selected)) {
            GoFurniture.message(player, "director_other");
        } else if (!target.isFreeForMatch()) {
            GoFurniture.message(player, "director_busy", target.getDisplayName());
        } else if (selected == null) {
            stack.set(McGo.DIRECTOR_SELECTION, target.getUUID());
            GoFurniture.message(player, "director_selected", target.getDisplayName());
        } else if (!(player.level().getEntity(selected) instanceof GoElder first) || !first.isFreeForMatch()) {
            stack.remove(McGo.DIRECTOR_SELECTION);
            GoFurniture.message(player, "director_stale");
        } else if (first.startDirectedMatch(player.level(), target)) {
            stack.remove(McGo.DIRECTOR_SELECTION);
            GoFurniture.message(player, "director_started", first.getDisplayName(), target.getDisplayName());
        } else {
            GoFurniture.message(player, "director_need_board");
        }
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown() || !stack.has(McGo.DIRECTOR_SELECTION)) return InteractionResult.PASS;
        if (player instanceof ServerPlayer serverPlayer) clear(serverPlayer, stack);
        return InteractionResult.SUCCESS;
    }

    private static void clear(ServerPlayer player, ItemStack stack) {
        if (stack.remove(McGo.DIRECTOR_SELECTION) != null) GoFurniture.message(player, "director_cleared");
    }
}
