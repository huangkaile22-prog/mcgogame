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
    private GoScoring.Evaluation settlement;

    GoReadingScreen(GoReading reading) {
        super(Component.translatable(reading.desktop() ? "block.mcgogame.go_counter" : "mcgogame.viewer_title"));
        this.reading = reading;
        position = reading.position();
        analysis = reading.analysis();
        recount();
    }

    private Button announce;

    private int panelWidth() { return 314; }
    private int panelHeight() { return reading.desktop() ? 198 : 174; }
    private int left() { return (width - panelWidth()) / 2; }
    private int top() { return (height - panelHeight()) / 2; }

    @Override
    protected void init() {
        if (!reading.desktop()) return;
        announce = addRenderableWidget(Button.builder(label("score_announce"), button -> send(true))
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
        settlement = reading.desktop() ? GoScoring.count(position, analysis) : GoScoring.estimate(position, analysis);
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
        graphics.fill(x, y, x + panel, bottom, 0xff527069);
        graphics.fill(x + 4, y + 4, x + panel - 4, bottom - 4, 0xff111e23);
        graphics.fill(x + 4, y + 4, x + panel - 4, y + 23, 0xff1c3537);
        graphics.fill(x + 5, y + 8, x + 7, y + 19, 0xffe4bd7b);
        graphics.text(font, title, x + 12, y + 11, 0xfff0eee1);
        GoGrid.draw(graphics, position, x + 16, y + 32, -1, settlement);
        GoGame.Score score = settlement.territory().score();
        int textX = x + 159;
        boolean ready = settlement.ready();
        graphics.fill(textX - 3, y + 27, textX + 145, y + 56, 0xff1b3033);
        graphics.text(font, label(settlement.exact() ? "score_exact" : "score_judgment"), textX, y + 30, 0xffe9d4a4);
        if (reading.desktop() || !ready) {
            graphics.text(font, settlement.result(), textX, y + 43, 0xff8de0b9);
        } else {
            graphics.text(font, label("score_continued_play"), textX, y + 43, 0xffabc0b7);
        }
        if (reading.desktop()) {
            announce.active = ready;
            graphics.text(font, label(settlement.exact() ? "score_mark" : "score_continued_play"),
                textX, y + 61, 0xffabc0b7);
        }
        int start = y + (reading.desktop() ? 85 : 70);
        graphics.fill(textX - 3, start + 42, textX + 145, start + 57, 0xff243c3c);
        row(graphics, textX, start, "score_stones", score.blackStones(), score.whiteStones(), ready);
        row(graphics, textX, start + 15, "score_empty", score.blackEmpty(), score.whiteEmpty(), ready);
        row(graphics, textX, start + 30, "score_prisoners", reading.blackPrisoners(), reading.whitePrisoners(), true);
        row(graphics, textX, start + 45, "score_area", settlement.blackArea(), settlement.whiteArea(), ready);
        if (ready) {
            int total = position.points();
            int black = (int) Math.round(141 * settlement.blackArea() / total);
            int white = (int) Math.round(141 * settlement.whiteArea() / total);
            int bar = start + 75;
            graphics.fill(textX, bar, textX + 141, bar + 5, 0xff977548);
            graphics.fill(textX, bar, textX + black, bar + 5, 0xff02040a);
            graphics.fill(textX + 141 - white, bar, textX + 141, bar + 5, 0xfffff3dc);
            graphics.text(font, Component.translatable(
                settlement.exact() ? "mcgogame.score_shared" : "mcgogame.score_uncertain", score.unassigned()),
                textX, start + 60, 0xffabc0b7);
        }
        if (reading.desktop()) {
            graphics.text(font, label("score_komi"), x + 11, y + 168, 0xffabc0b7);
            graphics.text(font, label(settlement.exact() ? "score_legend" : "score_mark"), x + 11, y + 181, 0xffabc0b7);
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
