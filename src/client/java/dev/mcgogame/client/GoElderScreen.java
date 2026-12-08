package dev.mcgogame.client;

import dev.mcgogame.GoElder;
import dev.mcgogame.GoElderDialogue;
import dev.mcgogame.GoElderDialogue.Choice;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;

final class GoElderScreen extends Screen {
    private final GoElderDialogue dialogue;

    GoElderScreen(GoElderDialogue dialogue) {
        super(GoElder.rankTitle(dialogue.rank()));
        this.dialogue = dialogue;
    }

    @Override
    protected void init() {
        int x = width / 2, y = height / 2;
        if (dialogue.status() == GoElderDialogue.MATCH) {
            choice("rank_button_count", Choice.COUNT, x - 102, y + 1, 77);
            choice("rank_button_pass", Choice.PASS, x - 20, y + 1, 59);
            choice("rank_button_resign", Choice.RESIGN, x + 44, y + 1, 58);
        } else if (dialogue.status() == GoElderDialogue.ARRIVING) {
            choice("rank_button_cancel", Choice.RESIGN, x - 102, y + 1, 204);
        } else if (dialogue.status() == GoElderDialogue.READY || dialogue.status() == GoElderDialogue.EXHIBITION) {
            choice("rank_button_invite", Choice.INVITE, x - 102, y + 1, 204);
        } else if (dialogue.status() == GoElderDialogue.RESTING) {
            var button = choice("rank_button_offer", Choice.INVITE, x - 102, y + 1, 204);
            button.active = minecraft.player != null && (minecraft.player.getOffhandItem().is(Items.EMERALD)
                || minecraft.player.getInventory().getNonEquipmentItems().stream().anyMatch(stack -> stack.is(Items.EMERALD)));
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), button -> onClose())
            .bounds(x - 102, y + 27, 204, 20).build());
    }

    private Button choice(String label, int action, int x, int y, int width) {
        return addRenderableWidget(Button.builder(Component.translatable("mcgogame." + label), button -> {
            ClientPlayNetworking.send(new Choice(dialogue.elder(), dialogue.revision(), action));
            onClose();
        }).bounds(x, y, width, 20).build());
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int x = width / 2, y = height / 2;
        graphics.fill(x - 114, y - 55, x + 114, y + 55, 0xff805f39);
        graphics.fill(x - 112, y - 53, x + 112, y + 53, 0xff251e17);
        graphics.centeredText(font, title, x, y - 43, 0xffffdba6);
        String line = switch (dialogue.status()) {
            case GoElderDialogue.MATCH -> "rank_dialogue_match";
            case GoElderDialogue.RESTING -> "rank_dialogue_rest";
            case GoElderDialogue.RESERVED -> "rank_board_reserved";
            case GoElderDialogue.ANGRY -> "rank_dialogue_angry";
            case GoElderDialogue.EXHIBITION -> "rank_dialogue_exhibition";
            case GoElderDialogue.ARRIVING -> "rank_arriving";
            default -> "rank_dialogue_ready";
        };
        var lines = font.split(Component.translatable("mcgogame." + line), 200);
        for (int i = 0; i < lines.size(); i++) {
            graphics.centeredText(font, lines.get(i), x, y - 28 + i * 10, 0xffe6d7c4);
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }
}
