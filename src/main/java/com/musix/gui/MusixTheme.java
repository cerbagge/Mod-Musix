package com.musix.gui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/** v5.8.0: Musix 화면 공통 색과 도형. 텍스처 없이 그려 리소스팩의 영향을 받지 않는다. */
final class MusixTheme {
    static final int BACKDROP  = 0xFF100F0D;
    static final int SURFACE   = 0xFF1C1A16;
    static final int RAISED    = 0xFF2A2720;
    static final int HOVER     = 0xFF39352B;
    static final int LINE      = 0xFF38342B;
    static final int TEXT      = 0xFFF4F1E8;
    static final int MUTED     = 0xFFA59E8E;
    static final int ACCENT    = 0xFFF6C935;
    static final int ON_ACCENT = 0xFF1E1804;
    static final int OK        = 0xFF78D6A0;
    static final int DANGER    = 0xFFF07878;

    static final int SIDEBAR   = 0xFF16140F;

    /** 8×8 메뉴 아이콘 (한 줄 = 1바이트, 왼쪽이 높은 비트). */
    private static final java.util.Map<String, int[]> ICONS = java.util.Map.of(
            "keys",     new int[]{0xFF, 0xA5, 0xA5, 0xA5, 0xBD, 0x99, 0x99, 0xFF},
            "bookmark", new int[]{0x7E, 0x42, 0x42, 0x42, 0x42, 0x5A, 0x66, 0x42},
            "folder",   new int[]{0x00, 0x70, 0x8F, 0x81, 0x81, 0x81, 0x81, 0xFF},
            "sliders",  new int[]{0x20, 0xFF, 0x20, 0x00, 0x04, 0xFF, 0x04, 0x00},
            "midi",     new int[]{0x3C, 0x42, 0xA5, 0x81, 0x99, 0x81, 0x42, 0x3C},
            "knob",     new int[]{0x3C, 0x42, 0x89, 0x89, 0x81, 0x81, 0x42, 0x3C},
            "gamepad",  new int[]{0x00, 0x7E, 0x81, 0xA5, 0xF1, 0xA5, 0x99, 0x66},
            "chart",    new int[]{0x01, 0x01, 0x05, 0x05, 0x15, 0x55, 0x55, 0xFF},
            "open",     new int[]{0x0F, 0x03, 0xE5, 0x89, 0x90, 0x84, 0x84, 0xFC},
            "close",    new int[]{0x00, 0x42, 0x24, 0x18, 0x18, 0x24, 0x42, 0x00});

    /** begin~end 사이에 추가로 적용 중인 배율. */
    private static double extraScale = 1;

    private MusixTheme() {}

    /**
     * 창이 큰데 GUI 배율이 낮으면 Musix 화면이 너무 작아지므로 그만큼 키우는 배율 (1 이상).
     * 최종 배율이 정수가 되게 골라 글자가 고르게 보인다.
     */
    static double uiScale() {
        var window = MinecraftClient.getInstance().getWindow();
        double gui = window.getScaleFactor();
        double wanted = Math.floor(Math.min(window.getFramebufferWidth() / 500.0, window.getFramebufferHeight() / 260.0));
        return Math.max(gui, wanted) / gui;
    }

    static void begin(DrawContext ctx, double scale) {
        extraScale = scale;
        ctx.getMatrices().push();
        ctx.getMatrices().scale((float) scale, (float) scale, 1f);
    }

    static void end(DrawContext ctx) {
        ctx.getMatrices().pop();
        extraScale = 1;
    }

    /** 가위 영역은 행렬 배율을 따르지 않으므로 직접 곱한다. */
    static void scissor(DrawContext ctx, int x1, int y1, int x2, int y2) {
        ctx.enableScissor((int) (x1 * extraScale), (int) (y1 * extraScale), (int) (x2 * extraScale), (int) (y2 * extraScale));
    }

    static void icon(DrawContext ctx, String name, int x, int y, int color) {
        int[] rows = ICONS.get(name);
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                int from = c;
                while (c < 8 && (rows[r] >> (7 - c) & 1) != 0) c++;
                if (c > from) ctx.fill(x + from, y + r, x + c, y + r + 1, color);
            }
        }
    }

    /** 왼쪽 메뉴 바탕 + 상표. */
    static void sidebar(DrawContext ctx, TextRenderer tr, int width, int height, String caption) {
        ctx.fill(0, 0, width, height, SIDEBAR);
        ctx.fill(width - 1, 0, width, height, LINE);
        roundRect(ctx, 8, 7, 13, 13, 4, ACCENT);
        ctx.drawText(tr, "♪", 12, 10, ON_ACCENT, false);
        ctx.drawText(tr, "Musix", 26, 10, TEXT, false);
        ctx.drawText(tr, caption, width - 8 - tr.getWidth(caption), 10, MUTED, false);
    }

    /** 폭을 넘으면 … 으로 줄인다. */
    static String fit(TextRenderer tr, String text, int width) {
        if (tr.getWidth(text) <= width) return text;
        return tr.trimToWidth(text, Math.max(0, width - tr.getWidth("…"))) + "…";
    }

    /**
     * 모서리를 부드럽게 깎은 사각형. GUI 배율과 무관하게 실제 화면 픽셀 단위로 그려 계단이 보이지 않는다.
     */
    static void roundRect(DrawContext ctx, int x, int y, int w, int h, int radius, int color) {
        if (w <= 0 || h <= 0) return;
        double scale = MinecraftClient.getInstance().getWindow().getScaleFactor() * extraScale;
        int s = Math.max(1, (int) Math.round(scale));
        int pw = w * s, ph = h * s;
        int r = Math.min(radius * s, Math.min(pw, ph) / 2);
        ctx.getMatrices().push();
        ctx.getMatrices().translate(x, y, 0);
        ctx.getMatrices().scale(1f / s, 1f / s, 1f);
        ctx.fill(0, r, pw, ph - r, color);
        for (int row = 0; row < r; row++) {
            double dy = r - row - 0.5;
            double inset = r - Math.sqrt(r * (double) r - dy * dy);
            int edge = (int) inset;
            int solid = edge + 1;
            int soft = withAlpha(color, 1 - (inset - edge));
            for (int line : new int[]{row, ph - 1 - row}) {
                ctx.fill(edge, line, solid, line + 1, soft);
                ctx.fill(solid, line, pw - solid, line + 1, color);
                ctx.fill(pw - solid, line, pw - edge, line + 1, soft);
            }
        }
        ctx.getMatrices().pop();
    }

    /** 테두리가 있는 둥근 상자. */
    static void panel(DrawContext ctx, int x, int y, int w, int h) {
        roundRect(ctx, x, y, w, h, 5, LINE);
        roundRect(ctx, x + 1, y + 1, w - 2, h - 2, 4, SURFACE);
    }

    /** 켜짐/꺼짐 스위치 (20×10). */
    static void toggle(DrawContext ctx, int x, int y, boolean on) {
        roundRect(ctx, x, y, 20, 10, 5, on ? ACCENT : LINE);
        roundRect(ctx, on ? x + 12 : x + 2, y + 2, 6, 6, 3, on ? ON_ACCENT : MUTED);
    }

    /** 목록 행 안의 작은 버튼. 클릭 판정은 각 화면이 한다. */
    static void chip(DrawContext ctx, TextRenderer tr, String label, int x, int y, int color) {
        roundRect(ctx, x, y - 2, tr.getWidth(label) + 10, 12, 4, withAlpha(color, 0.16));
        ctx.drawText(tr, label, x + 5, y, color, false);
    }

    static void centered(DrawContext ctx, TextRenderer tr, String text, int cx, int y, int color) {
        ctx.drawText(tr, text, cx - tr.getWidth(text) / 2, y, color, false);
    }

    static int withAlpha(int color, double alpha) {
        return ((int) ((color >>> 24) * alpha) << 24) | (color & 0xFFFFFF);
    }
}
