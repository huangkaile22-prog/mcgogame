package dev.mcgogame.client;

import dev.mcgogame.GoRobotControl;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class GoRobotScreen extends Screen {
    private final GoRobotControl.Menu menu;
    private int difficulty = 1;

    GoRobotScreen(GoRobotControl.Menu menu) {
        super(Component.translatable("block.mcgogame.go_robot"));
        this.menu = menu;
    }

    @Override
    protected void init() {
        int x = width / 2, y = height / 2;
        if (menu.status() == GoRobotControl.Menu.IDLE) {
            String[] labels = {"robot_easy", "robot_medium", "robot_hard"};
            Button[] options = new Button[labels.length];
            for (int i = 0; i < labels.length; i++) {
                int option = i;
                options[i] = addRenderableWidget(Button.builder(text(labels[i]), button -> {
                    difficulty = option;
                    for (int j = 0; j < options.length; j++) options[j].active = j != option;
                }).bounds(x - 108 + i * 73, y - 11, 70, 20).build());
                options[i].active = i != difficulty;
            }
            addRenderableWidget(Button.builder(text("robot_start"), button -> send(difficulty)).bounds(x - 108, y + 16, 216, 20).build());
        } else if (menu.status() == GoRobotControl.Menu.PLAYER) {
            addRenderableWidget(Button.builder(text("robot_player_pass"), button -> send(GoRobotControl.PASS))
                .bounds(x - 108, y + 1, 105, 20).build());
            addRenderableWidget(Button.builder(text("robot_stop"), button -> send(GoRobotControl.STOP))
                .bounds(x + 3, y + 1, 105, 20).build());
        }
    }

    private void send(int action) {
        ClientPlayNetworking.send(new GoRobotControl(menu.pos(), menu.session(), action));
        onClose();
    }

    private static Component text(String key) { return Component.translatable("mcgogame." + key); }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int x = width / 2, y = height / 2;
        graphics.fill(x - 122, y - 59, x + 122, y + 51, 0xff426169);
        graphics.fill(x - 120, y - 57, x + 120, y + 49, 0xff101c22);
        if (menu.status() == GoRobotControl.Menu.IDLE) {
            int selected = x - 108 + difficulty * 73;
            graphics.fill(selected, y + 9, selected + 70, y + 11, 0xff83dabb);
        }
        graphics.centeredText(font, title, x, y - 45, 0xffbce7e9);
        graphics.centeredText(font, text(menu.status() == GoRobotControl.Menu.IDLE ? "robot_choose"
            : menu.status() == GoRobotControl.Menu.PLAYER ? "robot_in_progress" : "robot_reserved"),
            x, y - 28, 0xffc7d5d7);
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }
}
