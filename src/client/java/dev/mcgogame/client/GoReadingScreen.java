package dev.mcgogame.client;

import dev.mcgogame.GoGame;
import dev.mcgogame.GoAnalysis;
import dev.mcgogame.GoReading;
import dev.mcgogame.GoScoreAnnounce;
import dev.mcgogame.GoScoring;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

final class GoReadingScreen extends Screen {
    private final GoReading reading;
    private final GoGame position;
    private GoAnalysis analysis;
    private GoScoring.Evaluation estimate, settlement;

    GoReadingScreen(GoReading reading) {
        super(Component.translatable(reading.desktop() ? "block.mcgogame.go_counter" : "mcgogame.viewer_title"));
        this.reading = reading;
        position = reading.position();
        analysis = reading.analysis();
        recount();
    }

    private int panelWidth() { return 314; }
    private int panelHeight() { return reading.desktop() ? 198 : 174; }
    private int left() { return (width - panelWidth()) / 2; }
    private int top() { return (height - panelHeight()) / 2; }

    @Override
    protected void init() {
        if (!reading.desktop()) return;
        addRenderableWidget(Button.builder(label("score_announce"), button -> send(true))
            .bounds(left() + 159, top() + 171, 141, 19).build());
    }

    private void send(boolean announce) {
        ClientPlayNetworking.send(new GoScoreAnnounce(reading.counter(), reading.stones(), position.deadData(), announce));
    }

    void update(GoReading updated) {
        if (updated.desktop() != reading.desktop() || !updated.counter().equals(reading.counter())
            || !updated.stones().equals(reading.stones()) || !updated.dead().equals(position.deadData())) return;
        analysis = updated.analysis();
        recount();
    }

    private void recount() {
        estimate = GoScoring.estimate(position, analysis);
        settlement = reading.desktop() ? GoScoring.count(position, analysis) : estimate;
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
                analysis = GoAnalysis.PENDING;
                recount();
                send(false);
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
        GoGrid.draw(graphics, position, x + 16, y + 32, -1, analysis);
        GoGame.Score score = settlement.territory().score();
        int textX = x + 159;
        graphics.text(font, label("score_judgment"), textX, y + 28, 0xff93b6a9);
        if (reading.desktop()) {
            graphics.text(font, estimate.result(), textX, y + 42, 0xff8de0b9);
            graphics.text(font, label(settlement.exact() ? "score_exact" : "score_early"), textX, y + 57, 0xffabc0b7);
            graphics.text(font, settlement.exact() ? settlement.result() : label("score_continued_play"),
                textX, y + 71, 0xffe9e6c9);
        } else if (!estimate.ready()) {
            graphics.text(font, estimate.result(), textX, y + 42, 0xffabc0b7);
        }
        int start = y + (reading.desktop() ? 88 : 60);
        boolean ready = settlement.ready();
        row(graphics, textX, start, "score_stones", score.blackStones(), score.whiteStones(), ready);
        row(graphics, textX, start + 15, "score_empty", score.blackEmpty(), score.whiteEmpty(), ready);
        row(graphics, textX, start + 30, "score_prisoners", reading.blackPrisoners(), reading.whitePrisoners(), true);
        row(graphics, textX, start + 45, "score_area", settlement.blackArea(), settlement.whiteArea(), ready);
        if (ready) graphics.text(font, Component.translatable(
            settlement.exact() ? "mcgogame.score_shared" : "mcgogame.score_uncertain", score.unassigned()),
            textX, start + 60, 0xffabc0b7);
        if (reading.desktop()) {
            graphics.text(font, label("score_komi"), x + 11, y + 165, 0xffabc0b7);
            graphics.text(font, label("score_mark"), x + 11, y + 178, 0xffabc0b7);
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }


    private void row(GuiGraphicsExtractor g, int x, int y, String key, double black, double white, boolean ready) {
        g.text(font, label(key), x, y, 0xffd4ded9);
        String values = ready ? format(black) + " / " + format(white) : "— / —";
        g.text(font, values, x + 141 - font.width(values), y, 0xffe9e6c9);
    }

    private static Component label(String key) { return Component.translatable("mcgogame." + key); }
    private static String format(double value) {
        return value == (int) value ? Integer.toString((int) value) : Double.toString(value);
    }
}
