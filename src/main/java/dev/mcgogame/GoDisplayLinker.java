package dev.mcgogame;

import net.minecraft.core.GlobalPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

public final class GoDisplayLinker extends Item {
    public GoDisplayLinker(Properties properties) { super(properties); }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var stack = context.getItemInHand();
        GoBoard board = GoFurniture.boardAt(level, pos);
        if (board == null && !level.getBlockState(pos).is(McGo.DISPLAY_BLOCK)) return InteractionResult.PASS;
        if (level.isClientSide() || context.getPlayer() == null) return InteractionResult.SUCCESS;
        if (board != null) {
            stack.set(McGo.DISPLAY_SOURCE, GlobalPos.of(level.dimension(), board.getBlockPos()));
            GoFurniture.message(context.getPlayer(), "display_selected");
        } else {
            GlobalPos source = stack.get(McGo.DISPLAY_SOURCE);
            if (source == null || !source.dimension().equals(level.dimension()) || !level.isLoaded(source.pos())
                || (board = GoFurniture.boardAt(level, source.pos())) == null) {
                GoFurniture.message(context.getPlayer(), "display_need_board");
            } else {
                GoFurniture.message(context.getPlayer(), GoDisplay.link(level, pos, board)
                    ? "display_linked" : "display_invalid");
            }
        }
        return InteractionResult.SUCCESS;
    }
}
