package dev.mcgogame.client;

import dev.mcgogame.GoBoard;
import dev.mcgogame.GoBowl;
import dev.mcgogame.GoBowlTake;
import dev.mcgogame.GoElderDialogue;
import dev.mcgogame.GoKifuView;
import dev.mcgogame.GoReading;
import dev.mcgogame.GoRobotControl;
import dev.mcgogame.GoPickup;
import dev.mcgogame.GoStonePlacement;
import dev.mcgogame.GoSpiritHint;
import dev.mcgogame.McGo;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.NoopRenderer;

public final class GoClient implements ClientModInitializer {
    public static GoBoard clickedBoard;
    public static net.minecraft.world.InteractionHand clickedHand;

    public static boolean placing(net.minecraft.world.entity.player.Player player) {
        if (clickedBoard == null || clickedBoard.isRemoved() || clickedBoard.getLevel() != player.level()
            || !player.getUUID().equals(clickedBoard.lastPlayer()) || clickedBoard.animatedPoint() < 0) return false;
        long age = player.level().getGameTime() - clickedBoard.moveTime();
        return age >= 0 && age < GoBoard.ANIMATION_TICKS;
    }

    @Override
    public void onInitializeClient() {
        BlockEntityRenderers.register(McGo.ROBOT, GoRobotRenderer::new);
        BlockEntityRenderers.register(McGo.DISPLAY, GoDisplayRenderer::new);
        BlockEntityRenderers.register(McGo.GOMOKU, GoGomokuRenderer::new);
        BlockEntityRenderers.register(McGo.BOARD, GoBoardRenderer::new);
        BlockEntityRenderers.register(McGo.BOWL, GoBowlRenderer::new);
        EntityRenderers.register(McGo.ELDER, GoElderRenderer::new);
        EntityRenderers.register(McGo.LEGACY_ELDER, GoElderRenderer::new);
        EntityRenderers.register(McGo.SEAT, NoopRenderer::new);
        EntityRenderers.register(McGo.SPIRIT, GoSpiritRenderer::new);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(McGo.id("cursor"),
            (graphics, delta) -> GoCursor.draw(graphics));
        net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents.COLLECT_SUBMITS.register(GoGuideRender::draw);
        ClientPlayNetworking.registerGlobalReceiver(GoRobotControl.Menu.TYPE, (menu, context) ->
            context.client().setScreen(new GoRobotScreen(menu)));
        ClientPlayNetworking.registerGlobalReceiver(GoElderDialogue.TYPE, (dialogue, context) ->
            context.client().setScreen(new GoElderScreen(dialogue)));
        ClientPlayNetworking.registerGlobalReceiver(GoPickup.TYPE, (pickup, context) -> GoGeometry.startPickup(pickup));
        ClientPlayNetworking.registerGlobalReceiver(GoStonePlacement.TYPE,
            (action, context) -> GoPlayerPlacement.start(context.client(), action));
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(GoPlayerPlacement::tick);
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(GoSpiritHints::tick);
        ClientPlayNetworking.registerGlobalReceiver(GoSpiritHint.TYPE,
            (hint, context) -> GoSpiritHints.receive(context.client(), hint));
        ClientPlayNetworking.registerGlobalReceiver(GoReading.TYPE, (reading, context) ->
            context.client().setScreen(new GoReadingScreen(reading)));
        ClientPlayNetworking.registerGlobalReceiver(GoKifuView.TYPE, (view, context) ->
            context.client().setScreen(new GoKifuScreen(view.recording())));
        net.minecraft.client.gui.screens.MenuScreens.register(McGo.RECORDER_MENU, GoRecorderScreen::new);
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide() && McGo.stone(player.getItemInHand(hand)) != 0
                && dev.mcgogame.GoFurniture.boardAt(level, hit.getBlockPos()) instanceof GoBoard board) {
                clickedBoard = board;
                clickedHand = hand;
            }
            if (level.isClientSide() && !player.isSpectator() && player.isShiftKeyDown()
                && hand == net.minecraft.world.InteractionHand.MAIN_HAND
                && level.getBlockEntity(hit.getBlockPos()) instanceof GoBowl) {
                ClientPlayNetworking.send(new GoBowlTake(hit.getBlockPos()));
                // The custom payload owns this click, so suppress the vanilla block-use packet.
                return net.minecraft.world.InteractionResult.FAIL;
            }
            return net.minecraft.world.InteractionResult.PASS;
        });
    }
}
