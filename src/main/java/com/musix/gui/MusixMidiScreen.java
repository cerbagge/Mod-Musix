package com.musix.gui;

import com.musix.MusixClient;
import com.musix.config.MusixConfig;
import com.musix.input.MusixMidi;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import javax.sound.midi.MidiDevice;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * v4.0.0: MIDI 입력 설정 화면.
 * - 사용 가능한 MIDI 장치 목록
 * - 클릭으로 연결 / 연결 해제
 * - MIDI 입력 활성화 토글
 * - 현재 연결 상태 표시
 */
public class MusixMidiScreen extends MusixScreen {
    private static final int COLOR_TITLE   = MusixTheme.TEXT;
    private static final int COLOR_HEADER  = MusixTheme.ACCENT;
    private static final int COLOR_LABEL   = MusixTheme.MUTED;
    private static final int COLOR_VALUE   = MusixTheme.TEXT;
    private static final int COLOR_DIM     = MusixTheme.MUTED;
    private static final int COLOR_OK      = MusixTheme.OK;
    private static final int COLOR_WARN    = MusixTheme.DANGER;
    private static final int ROW_HEIGHT    = 18;

    private volatile List<MidiDevice.Info> devices = java.util.Collections.emptyList();
    private int listX, listY, listW, listH;
    private int rowYEnable;

    private volatile String flashMessage = null;
    private volatile long flashUntil = 0;
    private volatile boolean flashSuccess = true;

    /** v4.0.1: 비동기 작업 중 (true) 일 때 추가 클릭 차단. */
    private final AtomicBoolean busy = new AtomicBoolean(false);
    private volatile String busyMessage = null;

    public MusixMidiScreen(Screen parent) {
        super(Text.literal("Musix MIDI 입력"), parent);
    }

    @Override
    protected void initContent() {
        // 초기 장치 스캔도 비동기 — 화면 열 때 hang 방지
        scanAsync();

        headerButton("새로고침", 56, this::scanAsync);
    }

    /** v4.0.1: 별도 스레드에서 MIDI 장치 스캔. 결과는 메인 스레드에서 반영. */
    private void scanAsync() {
        if (!busy.compareAndSet(false, true)) return;
        busyMessage = "장치 검색 중...";
        new Thread(() -> {
            try {
                List<MidiDevice.Info> found = MusixMidi.scanInputDevices();
                MinecraftClient.getInstance().execute(() -> {
                    devices = found;
                    busy.set(false);
                    busyMessage = null;
                    flash("✓ 장치 검색 완료 (" + found.size() + "개)", true);
                });
            } catch (Throwable t) {
                MinecraftClient.getInstance().execute(() -> {
                    busy.set(false);
                    busyMessage = null;
                    flash("✗ 검색 실패: " + t.getMessage(), false);
                });
            }
        }, "musix-midi-scan").start();
    }

    /** v4.0.1: 별도 스레드에서 MIDI 연결. 메인 스레드 차단 방지. */
    private void connectAsync(MidiDevice.Info info) {
        if (!busy.compareAndSet(false, true)) {
            flash("⏳ 작업 중 — 잠시 후 다시 시도", false);
            return;
        }
        busyMessage = "연결 중: " + info.getName();
        new Thread(() -> {
            boolean ok;
            try {
                ok = MusixMidi.connect(info.getName());
            } catch (Throwable t) {
                ok = false;
            }
            final boolean okFinal = ok;
            MinecraftClient.getInstance().execute(() -> {
                busy.set(false);
                busyMessage = null;
                if (okFinal) {
                    MusixClient.config().setMidiDeviceName(info.getName());
                    if (!MusixClient.config().midiEnabled) {
                        MusixClient.config().setMidiEnabled(true);
                    }
                    flash("✓ 연결: " + info.getName(), true);
                } else {
                    flash("✗ 연결 실패: " + info.getName(), false);
                }
            });
        }, "musix-midi-connect").start();
    }

    /** v4.0.1: 별도 스레드에서 MIDI 연결 해제. */
    private void disconnectAsync() {
        if (!busy.compareAndSet(false, true)) {
            flash("⏳ 작업 중 — 잠시 후 다시 시도", false);
            return;
        }
        busyMessage = "연결 해제 중...";
        new Thread(() -> {
            try { MusixMidi.disconnect(); } catch (Throwable ignored) {}
            MinecraftClient.getInstance().execute(() -> {
                busy.set(false);
                busyMessage = null;
                MusixClient.config().setMidiDeviceName("");
                flash("✓ 연결 해제", true);
            });
        }, "musix-midi-disconnect").start();
    }

    private void flash(String msg, boolean ok) {
        flashMessage = msg;
        flashSuccess = ok;
        flashUntil = System.currentTimeMillis() + 4000L;
    }

    @Override
    protected void renderContent(DrawContext context, int mouseX, int mouseY) {
        TextRenderer tr = this.textRenderer;
        boolean flashing = flashMessage != null && System.currentTimeMillis() < flashUntil;
        String message = busy.get() && busyMessage != null ? "⏳ " + busyMessage : flashing ? flashMessage : null;
        header(context, "MIDI", "MIDI 건반을 연결하면 악기 상자에서 바로 연주할 수 있습니다",
                message, busy.get() ? COLOR_HEADER : flashSuccess ? COLOR_OK : COLOR_WARN);

        MusixConfig cfg = MusixClient.config();

        // 토글 박스
        int topY = CONTENT_Y, topX = contentX(), topW = contentW(), topH = 38;
        MusixTheme.panel(context, topX, topY, topW, topH);

        rowYEnable = topY + 8;
        context.drawText(tr, "MIDI 입력", topX + 10, rowYEnable, COLOR_LABEL, false);
        MusixTheme.toggle(context, topX + topW - 32, rowYEnable - 1, cfg.midiEnabled);

        context.drawText(tr, "연결된 장치", topX + 10, rowYEnable + 14, COLOR_LABEL, false);
        String connName = MusixMidi.connectedDeviceName();
        if (connName != null && MusixMidi.isConnected()) {
            context.drawText(tr, MusixTheme.fit(tr, connName, topW - 90), topX + 80, rowYEnable + 14, COLOR_OK, false);
        } else {
            context.drawText(tr, "없음", topX + 80, rowYEnable + 14, COLOR_DIM, false);
        }

        // 장치 목록 박스
        listX = contentX();
        listY = topY + topH + 6;
        listW = contentW();
        listH = contentBottom() - listY;

        MusixTheme.panel(context, listX, listY, listW, listH);

        context.drawText(tr, "사용 가능한 MIDI 장치 (" + devices.size() + ")",
                listX + 8, listY + 6, COLOR_HEADER, false);

        if (devices.isEmpty()) {
            context.drawText(tr,
                    "MIDI 장치가 감지되지 않았습니다.",
                    listX + 8, listY + 22, COLOR_DIM, false);
            context.drawText(tr,
                    "건반을 연결한 뒤 [새로고침]을 누르세요.",
                    listX + 8, listY + 34, COLOR_DIM, false);
            context.drawText(tr,
                    "가상 MIDI (loopMIDI 등)도 쓸 수 있습니다.",
                    listX + 8, listY + 46, COLOR_DIM, false);
        } else {
            int dy = listY + 22;
            for (int i = 0; i < devices.size(); i++) {
                MidiDevice.Info info = devices.get(i);
                int y = dy + i * ROW_HEIGHT;
                if (y > listY + listH - ROW_HEIGHT) break;
                boolean isConn = MusixMidi.isConnected()
                        && info.getName().equals(MusixMidi.connectedDeviceName());
                boolean hover = mouseY >= y - 1 && mouseY < y + ROW_HEIGHT - 1
                        && mouseX >= listX + 4 && mouseX < listX + listW - 4;
                if (hover) context.fill(listX + 4, y - 1, listX + listW - 4, y + ROW_HEIGHT - 1, 0x33FFFFFF);

                String name = info.getName();
                name = MusixTheme.fit(tr, name, listW - 82);
                int nameColor = isConn ? COLOR_OK : COLOR_VALUE;
                context.drawText(tr, name, listX + 10, y + 4, nameColor, false);

                String action = isConn ? "연결 해제" : "연결";
                int actColor = isConn ? COLOR_WARN : COLOR_OK;
                MusixTheme.chip(context, tr, action, listX + listW - 62, y + 4, actColor);
            }
        }

    }

    @Override
    protected boolean contentClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return false;
        // 비동기 작업 진행 중에는 추가 클릭 거부 (중복 연결 시도 방지)
        if (busy.get()) {
            flash("⏳ 작업 중 — 잠시 기다려 주세요", false);
            return true;
        }

        // 활성화 토글 (DB 만 쓰는 동기 작업이라 그대로 OK)
        if (mouseY >= rowYEnable && mouseY < rowYEnable + 11
                && mouseX >= contentX() && mouseX < contentX() + contentW()) {
            MusixConfig cfg = MusixClient.config();
            cfg.setMidiEnabled(!cfg.midiEnabled);
            flash("MIDI 입력 " + (cfg.midiEnabled ? "활성화" : "비활성화"), true);
            return true;
        }

        // 장치 목록 클릭 → 비동기 connect/disconnect
        int dy = listY + 22;
        for (int i = 0; i < devices.size(); i++) {
            MidiDevice.Info info = devices.get(i);
            int y = dy + i * ROW_HEIGHT;
            if (mouseY < y - 1 || mouseY >= y + ROW_HEIGHT - 1) continue;
            int rx = listX + listW - 62;
            if (mouseX < rx || mouseX >= listX + listW - 4) continue;
            boolean isConn = MusixMidi.isConnected()
                    && info.getName().equals(MusixMidi.connectedDeviceName());
            if (isConn) {
                disconnectAsync();
            } else {
                connectAsync(info);
            }
            return true;
        }
        return false;
    }
}
