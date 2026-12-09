package dev.mcgogame.client;

import dev.mcgogame.GoGame;
import dev.mcgogame.GoInfluence;
import dev.mcgogame.GoReading;
import dev.mcgogame.GoScoreAnnounce;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

final class GoReadingScreen extends Screen {
    private final GoReading reading;
    private final GoGame position;
    private GoGame.Territory territory;

    GoReadingScreen(GoReading reading) {
        super(Component.translatable(reading.desktop() ? "block.mcgogame.go_counter" : "mcgogame.viewer_title"));
        this.reading = reading;
        position = reading.position();
        recount();
    }

    private int panelWidth() { return reading.desktop() ? 314 : 172; }
    private int panelHeight() { return reading.desktop() ? 190 : 128; }
    private int left() { return (width - panelWidth()) / 2; }
    private int top() { return (height - panelHeight()) / 2; }

    @Override
    protected void init() {
        if (!reading.desktop()) return;
        addRenderableWidget(Button.builder(label("score_announce"), button ->
            ClientPlayNetworking.send(new GoScoreAnnounce(reading.counter(), reading.stones(), position.deadData())))
            .bounds(left() + 159, top() + 162, 141, 19).build());
    }

    private void recount() {
        territory = GoInfluence.estimate(position);
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (reading.desktop() && event.button() == 0) {
            int x = (int) Math.round((event.x() - left() - 16) * (position.size() - 1) / 126);
            int z = (int) Math.round((event.y() - top() - 32) * (position.size() - 1) / 126);
            if (x >= 0 && x < position.size() && z >= 0 && z < position.size()
                && position.markForCounting(x + z * position.size())) {
                recount();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int x = left(), y = top(), panel = panelWidth();
        int bottom = y + panelHeight();
        graphics.fill(x, y, x + panel, bottom, 0xff27343b);
        graphics.fill(x + 4, y + 4, x + panel - 4, bottom - 4, 0xff111e23);
        graphics.text(font, title, x + 12, y + 11, 0xfff0eee1);
        if (reading.desktop()) GoGrid.draw(graphics, position, x + 16, y + 32, -1, territory);
        GoGame.Score score = territory.score();
        int textX = x + (reading.desktop() ? 159 : 12);
        if (reading.desktop()) {
            graphics.text(font, label("score_judgment"), textX, y + 28, 0xff93b6a9);
            graphics.text(font, GoReading.result(score), textX, y + 44, 0xff8de0b9);
            graphics.text(font, label("score_komi"), textX, y + 59, 0xffabc0b7);
        }
        int start = y + (reading.desktop() ? 78 : 30);
        row(graphics, textX, start, "score_stones", score.blackStones(), score.whiteStones());
        row(graphics, textX, start + 15, "score_empty", score.blackEmpty(), score.whiteEmpty());
        row(graphics, textX, start + 30, "score_prisoners", reading.blackPrisoners(), reading.whitePrisoners());
        row(graphics, textX, start + 45, "score_area", score.black(), score.white());
        graphics.text(font, Component.translatable("mcgogame.score_uncertain", score.unassigned()),
            textX, start + 60, 0xffabc0b7);
        if (reading.desktop()) graphics.text(font, label("score_mark"), x + 11, y + 172, 0xffabc0b7);
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }


    private void row(GuiGraphicsExtractor g, int x, int y, String key, double black, double white) {
        g.text(font, label(key), x, y, 0xffd4ded9);
        String values = format(black) + " / " + format(white);
        g.text(font, values, x + 141 - font.width(values), y, 0xffe9e6c9);
    }

    private static Component label(String key) { return Component.translatable("mcgogame." + key); }
    private static String format(double value) {
        return value == (int) value ? Integer.toString((int) value) : Double.toString(value);
    }
}
