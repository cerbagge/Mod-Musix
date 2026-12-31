package com.musix.gui;

import com.musix.MusixClient;
import com.musix.config.KeyLayouts;
import com.musix.mixin.HandledScreenAccessor;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/** v5.8.0: 악기 상자 화면 왼쪽 위의 키 프리셋 선택 버튼. 누르면 최근 사용 순 목록이 펼쳐진다. */
public final class LayoutPicker {
    private static final int X = 4, Y = 4, ROW = 16, SETTINGS_W = 36;

    private LayoutPicker() {}

    /** 상자를 닫지 않고 설정으로 간다. 설정 화면을 닫으면 이 악기 화면으로 돌아온다. */
    private static MusixButton settingsButton(GenericContainerScreen screen, int viewW) {
        return MusixButton.create(Text.literal("설정"),
                btn -> MinecraftClient.getInstance().setScreen(new MusixMenuScreen(screen)))
                .dimensions(viewW - SETTINGS_W - 6, Y, SETTINGS_W, ROW).build();
    }

    /** 악기 화면 상단 막대: 프리셋을 최근 사용 순으로 한 줄에 펼쳐 둔다. */
    private static void attachTopBar(GenericContainerScreen screen, int viewW) {
        TextRenderer tr = MinecraftClient.getInstance().textRenderer;
        List<MusixButton> chips = new ArrayList<>();
        int x = InstrumentScreen.PRESET_X;
        for (String name : KeyLayouts.names()) {
            String label = KeyLayouts.label(name);
            int w = Math.max(34, Math.min(100, tr.getWidth(label) + 14));
            if (x + w > viewW - SETTINGS_W - 12) break; // 최근 사용 순이라 오래된 것부터 생략된다
            MusixButton chip = MusixButton.create(Text.literal(label), btn -> {
                if (KeyLayouts.use(name)) MusixClient.reloadConfig();
                for (MusixButton c : chips) c.selected = c == btn;
            }).dimensions(x, 4, w, 16).build();
            chip.selected = name.equals(KeyLayouts.active());
            chips.add(chip);
            x += w + 4;
        }
        Screens.getButtons(screen).addAll(chips);
        Screens.getButtons(screen).add(settingsButton(screen, viewW));
    }

    public static void attach(GenericContainerScreen screen) {
        if (screen instanceof InstrumentScreen inst) {
            attachTopBar(screen, inst.viewW);
            return;
        }
        int width = Math.max(50, Math.min(110, ((HandledScreenAccessor) screen).musix$getX() - X * 2));
        List<MusixButton> rows = new ArrayList<>();
        MusixButton main = MusixButton.create(mainLabel(), btn -> {
            String active = KeyLayouts.label(KeyLayouts.active());
            for (MusixButton row : rows) {
                row.visible = !row.visible;
                row.selected = row.getMessage().getString().equals(active);
            }
        }).dimensions(X, Y, width, ROW - 1).build();

        int maxRows = Math.max(1, (screen.height - Y * 2) / ROW - 1);
        for (String name : KeyLayouts.names()) {
            if (rows.size() >= maxRows) break; // 최근 사용 순이라 오래된 것부터 생략된다
            MusixButton row = MusixButton.create(Text.literal(KeyLayouts.label(name)), btn -> {
                if (KeyLayouts.use(name)) MusixClient.reloadConfig();
                main.setMessage(mainLabel());
                for (MusixButton r : rows) r.visible = false;
            }).dimensions(X, Y + ROW * (rows.size() + 1), width, ROW - 1).build();
            row.visible = false;
            rows.add(row);
        }
        Screens.getButtons(screen).add(main);
        Screens.getButtons(screen).addAll(rows);
        Screens.getButtons(screen).add(settingsButton(screen, screen.width));
    }

    private static Text mainLabel() {
        return Text.literal("▼ " + KeyLayouts.label(KeyLayouts.active()));
    }
}
