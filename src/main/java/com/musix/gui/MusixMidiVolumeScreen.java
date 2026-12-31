package com.musix.gui;

import com.musix.input.MidiVolumeBindings;
import com.musix.input.MusixMidi;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * v5.10.0: MIDI 신호로 음량을 조절하도록 학습시키는 화면.
 * 행을 클릭하면 학습 대기 → 패드/노브/휠/피치벤드 중 원하는 걸 움직이면 그 신호가 잡힌다.
 */
public class MusixMidiVolumeScreen extends MusixScreen {
    private static final int ROW_HEIGHT = 16;
    private static final int CLEAR_X = 40;

    private int scroll = 0;

    public MusixMidiVolumeScreen(Screen parent) {
        super(Text.literal("Musix MIDI 음량"), parent);
    }

    @Override
    protected void initContent() { contentScrolled(0, 0, 0); }

    @Override
    protected void renderContent(DrawContext context, int mouseX, int mouseY) {
        TextRenderer tr = this.textRenderer;
        boolean learning = MidiVolumeBindings.isLearning();
        String message = learning ? "패드, 노브, 휠 중 하나를 움직이세요 · ESC 취소"
                : !MusixMidi.isConnected() ? "연결된 MIDI 장치가 없습니다. MIDI 메뉴에서 먼저 연결하세요" : null;
        header(context, "MIDI 음량", "동작을 누른 뒤 쓸 패드나 노브를 움직이면 연결됩니다",
                message, learning ? MusixTheme.ACCENT : MusixTheme.DANGER);

        int x = contentX(), w = contentW();
        MusixTheme.panel(context, x, CONTENT_Y, w, contentBottom() - CONTENT_Y);
        MusixTheme.scissor(context, x + 1, CONTENT_Y + 1, x + w - 1, contentBottom() - 1);
        List<MidiVolumeBindings.ActionInfo> actions = MidiVolumeBindings.allActions();
        int signalX = x + Math.min(140, w * 2 / 5);
        int hovered = rowAt(mouseX, mouseY);
        for (int i = 0; i < actions.size(); i++) {
            MidiVolumeBindings.ActionInfo a = actions.get(i);
            int y = CONTENT_Y + 8 + i * ROW_HEIGHT - scroll;
            boolean waiting = MidiVolumeBindings.learningAction() == a.id();
            if (waiting || i == hovered) MusixTheme.roundRect(context, x + 4, y - 4, w - 8, ROW_HEIGHT, 4,
                    waiting ? MusixTheme.withAlpha(MusixTheme.ACCENT, 0.18) : MusixTheme.RAISED);
            context.drawText(tr, MusixTheme.fit(tr, a.label(), signalX - x - 16), x + 10, y, MusixTheme.TEXT, false);
            MidiVolumeBindings.Signal sig = MidiVolumeBindings.get(a.id());
            String signal = waiting ? "신호를 기다리는 중" : sig == null ? "-" : sig.display();
            context.drawText(tr, MusixTheme.fit(tr, signal, x + w - CLEAR_X - 6 - signalX), signalX, y,
                    waiting ? MusixTheme.ACCENT : sig == null ? MusixTheme.MUTED : MusixTheme.OK, false);
            if (sig != null && !waiting) MusixTheme.chip(context, tr, "해제", x + w - CLEAR_X, y, MusixTheme.DANGER);
        }
        context.disableScissor();
    }

    private int rowAt(double mouseX, double mouseY) {
        if (mouseX < contentX() || mouseX >= contentX() + contentW()
                || mouseY < CONTENT_Y + 4 || mouseY >= contentBottom()) return -1;
        int row = (int) (mouseY - CONTENT_Y - 4 + scroll) / ROW_HEIGHT;
        return row < MidiVolumeBindings.allActions().size() ? row : -1;
    }

    @Override
    protected boolean contentClicked(double mouseX, double mouseY, int button) {
        MidiVolumeBindings.cancelLearn();
        int row = button == 0 ? rowAt(mouseX, mouseY) : -1;
        if (row < 0) return false;
        int id = MidiVolumeBindings.allActions().get(row).id();
        if (mouseX >= contentX() + contentW() - CLEAR_X && MidiVolumeBindings.get(id) != null) {
            MidiVolumeBindings.clear(id);
        } else {
            MidiVolumeBindings.startLearn(id);
        }
        return true;
    }

    @Override
    protected void contentScrolled(double mouseX, double mouseY, double amount) {
        int content = MidiVolumeBindings.allActions().size() * ROW_HEIGHT + 8;
        scroll = Math.max(0, Math.min(scroll - (int) (amount * ROW_HEIGHT), content - (contentBottom() - CONTENT_Y)));
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && MidiVolumeBindings.isLearning()) {
            MidiVolumeBindings.cancelLearn();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /** 다른 메뉴로 넘어가도 학습 대기가 남지 않게 한다. */
    @Override
    public void removed() {
        MidiVolumeBindings.cancelLearn();
        super.removed();
    }
}
