package com.musix.gui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** v5.8.0: 바닐라 텍스처 대신 MusixTheme 로 그리는 버튼. */
final class MusixButton extends ButtonWidget {
    /** 선택된 항목이면 강조색으로 채운다. */
    boolean selected = false;
    /** 왼쪽 메뉴 항목이면 아이콘 이름 (빈 문자열 = 아이콘 없음). null 이면 일반 버튼. */
    private String navIcon = null;

    MusixButton(int x, int y, int width, int height, Text label, PressAction action) {
        super(x, y, width, height, label, action, DEFAULT_NARRATION_SUPPLIER);
    }

    MusixButton asNav(String icon, boolean current) {
        this.navIcon = icon;
        this.selected = current;
        return this;
    }

    static Builder create(Text label, PressAction action) { return new Builder(label, action); }

    @Override
    //? if >=1.20.2 {
    protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
    //?} else
    /*protected void renderButton(DrawContext context, int mouseX, int mouseY, float delta) {*/
        TextRenderer tr = MinecraftClient.getInstance().textRenderer;
        boolean hot = isHovered();
        // 포커스 테두리는 Tab/방향키로 이동할 때만 표시한다 (마우스로 누른 뒤에는 남기지 않는다)
        boolean keyboardFocus = isFocused() && MinecraftClient.getInstance().getNavigationType().isKeyboard();
        if (keyboardFocus) MusixTheme.roundRect(context, getX() - 1, getY() - 1, width + 2, height + 2, 5, MusixTheme.MUTED);
        if (navIcon != null) {
            // 배경이 없거나 반투명이라, 테두리 색이 글자 뒤로 비치지 않게 안쪽을 먼저 메운다
            if (keyboardFocus) MusixTheme.roundRect(context, getX(), getY(), width, height, 4, MusixTheme.SIDEBAR);
            if (selected || hot) MusixTheme.roundRect(context, getX(), getY(), width, height, 4,
                    selected ? MusixTheme.withAlpha(MusixTheme.ACCENT, 0.18) : MusixTheme.RAISED);
            int navColor = selected ? MusixTheme.ACCENT : hot ? MusixTheme.TEXT : 0xFFD2CCBD;
            int textX = getX() + 7;
            if (!navIcon.isEmpty()) {
                MusixTheme.icon(context, navIcon, textX, getY() + 4, navColor);
                textX += 14;
            }
            context.drawText(tr, MusixTheme.fit(tr, getMessage().getString(), getX() + width - 5 - textX),
                    textX, getY() + (height - 8) / 2, navColor, false);
            return;
        }
        int fill = selected ? MusixTheme.ACCENT : hot ? MusixTheme.HOVER : MusixTheme.RAISED;
        MusixTheme.roundRect(context, getX(), getY(), width, height, 4, fill);
        int color = selected ? MusixTheme.ON_ACCENT : hot ? MusixTheme.ACCENT : MusixTheme.TEXT;
        String label = MusixTheme.fit(tr, getMessage().getString(), width - 8);
        MusixTheme.centered(context, tr, label, getX() + width / 2, getY() + (height - 8) / 2, color);
    }

    static final class Builder {
        private final Text label;
        private final PressAction action;
        private int x, y, width, height;

        private Builder(Text label, PressAction action) {
            this.label = label;
            this.action = action;
        }

        Builder dimensions(int x, int y, int width, int height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            return this;
        }

        MusixButton build() { return new MusixButton(x, y, width, height, label, action); }
    }
}
