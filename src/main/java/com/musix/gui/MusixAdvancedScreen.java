package com.musix.gui;

import com.musix.MusixClient;
import com.musix.config.MusixConfig;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/** v3.6.0 ~ : 켜고 끄는 설정 모음. v5.9.0: 설명이 붙은 스위치 목록으로 변경. */
public class MusixAdvancedScreen extends MusixScreen {
    private static final int ROW_HEIGHT = 27;

    private record Option(String label, String description, Predicate<MusixConfig> get,
                          BiConsumer<MusixConfig, Boolean> set) {}

    private static final List<Option> OPTIONS = List.of(
            new Option("악기 모양 화면", "끄면 기본 상자 화면으로 연주합니다",
                    c -> c.skinScreen, MusixConfig::setSkinScreen),
            new Option("상자를 열 때 자동 매핑", "모든 음의 이름이 맞을 때만 적용합니다",
                    c -> c.autoMapOnOpen, MusixConfig::setAutoMapOnOpen),
            new Option("상자를 열 때 음량 " + MusixConfig.VOLUME_DEFAULT + " 로 맞추기", "/instruments 명령을 보냅니다",
                    c -> c.autoVolumeOnOpen, MusixConfig::setAutoVolumeOnOpen),
            new Option("건반 세기로 음량 조절", "MIDI 건반을 세게 칠수록 크게 납니다",
                    c -> c.midiVelocity, MusixConfig::setMidiVelocity),
            new Option("범위 밖 음 무시", "F#2~F#6 밖의 MIDI 음은 소리 내지 않습니다",
                    c -> c.ignoreOutOfRange, MusixConfig::setIgnoreOutOfRange),
            new Option("낮은 건반 자동 정렬", "낮은 건반을 누르면 이조를 옥타브씩 올립니다",
                    c -> c.midiAutoAlign, MusixConfig::setMidiAutoAlign),
            new Option("범위 밖 음 옥타브 접기", "무시가 켜져 있으면 적용되지 않습니다",
                    c -> c.octaveFold, MusixConfig::setOctaveFold),
            new Option("디버그 모드", "동작 기록을 채팅에 표시합니다",
                    c -> c.debugMode, MusixConfig::setDebugMode));

    private int scroll = 0;

    public MusixAdvancedScreen(Screen parent) {
        super(Text.literal("Musix 고급 설정"), parent);
    }

    @Override
    protected void initContent() {
        clampScroll();
    }

    private int panelBottom() { return Math.min(contentBottom(), CONTENT_Y + OPTIONS.size() * ROW_HEIGHT + 4); }

    private void clampScroll() {
        scroll = Math.max(0, Math.min(scroll, OPTIONS.size() * ROW_HEIGHT + 4 - (panelBottom() - CONTENT_Y)));
    }

    @Override
    protected void renderContent(DrawContext context, int mouseX, int mouseY) {
        header(context, "고급 설정", "연주 방식과 자동 동작을 정합니다", null, 0);
        MusixConfig cfg = MusixClient.config();
        int x = contentX(), w = contentW(), bottom = panelBottom();
        MusixTheme.panel(context, x, CONTENT_Y, w, bottom - CONTENT_Y);
        MusixTheme.scissor(context, x + 1, CONTENT_Y + 1, x + w - 1, bottom - 1);
        int hovered = optionAt(mouseX, mouseY);
        for (int i = 0; i < OPTIONS.size(); i++) {
            Option o = OPTIONS.get(i);
            int y = CONTENT_Y + 2 + i * ROW_HEIGHT - scroll;
            if (i > 0) context.fill(x + 10, y, x + w - 10, y + 1, MusixTheme.LINE);
            context.drawText(this.textRenderer, MusixTheme.fit(this.textRenderer, o.label, w - 54), x + 10, y + 5,
                    i == hovered ? MusixTheme.ACCENT : MusixTheme.TEXT, false);
            context.drawText(this.textRenderer, MusixTheme.fit(this.textRenderer, o.description, w - 54), x + 10, y + 16,
                    MusixTheme.MUTED, false);
            MusixTheme.toggle(context, x + w - 30, y + 9, o.get.test(cfg));
        }
        context.disableScissor();
    }

    private int optionAt(double mouseX, double mouseY) {
        if (mouseX < contentX() || mouseX >= contentX() + contentW()
                || mouseY < CONTENT_Y + 2 || mouseY >= panelBottom()) return -1;
        int i = (int) (mouseY - CONTENT_Y - 2 + scroll) / ROW_HEIGHT;
        return i < OPTIONS.size() ? i : -1;
    }

    @Override
    protected boolean contentClicked(double mouseX, double mouseY, int button) {
        int i = button == 0 ? optionAt(mouseX, mouseY) : -1;
        if (i < 0) return false;
        MusixConfig cfg = MusixClient.config();
        OPTIONS.get(i).set.accept(cfg, !OPTIONS.get(i).get.test(cfg));
        return true;
    }

    @Override
    protected void contentScrolled(double mouseX, double mouseY, double amount) {
        scroll -= (int) (amount * ROW_HEIGHT);
        clampScroll();
    }
}
