package com.musix.gui;

import com.musix.MusixClient;
import com.musix.config.KeyLayouts;
import com.musix.config.LastSeenContainer;
import com.musix.config.MusixConfig;
import com.musix.config.MusixStatus;
import com.musix.key.KeyBindings;
import com.musix.volume.VolumeController;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.option.KeybindsScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public class MusixMenuScreen extends MusixScreen {
    private static final int COLOR_TITLE        = MusixTheme.TEXT;
    private static final int COLOR_VERSION      = MusixTheme.MUTED;
    private static final int COLOR_LABEL        = MusixTheme.MUTED;
    private static final int COLOR_VALUE        = MusixTheme.TEXT;
    private static final int COLOR_OK           = MusixTheme.OK;
    private static final int COLOR_WARN         = MusixTheme.DANGER;
    private static final int COLOR_HEADER       = MusixTheme.ACCENT;
    private static final int COLOR_AWAITING     = MusixTheme.ACCENT;
    private static final int COLOR_ROW_HOVER    = 0x14FFFFFF;
    private static final int COLOR_SHARP        = 0xFFC4BCA8;
    private static final int COLOR_ROW_AWAIT    = 0x40F2B04C;
    private static final int COLOR_ROW_CONFLICT = 0x55F07878;
    private static final int ROW_HEIGHT         = 16;
    private static final long CONFLICT_FLASH_MS = 2500L;
    private static final int CONFLICT_MENU_KEY  = -2;
    private static final int CONFLICT_OTHER_TAB = -3; // v5.7.0: 음 ↔ 음량 키 충돌

    private static final String[] CLICK_ACTIONS = {"PICKUP", "QUICK_MOVE", "SWAP", "CLONE", "THROW", "PICKUP_ALL"};
    private static final String[] CLICK_BUTTONS = {"0 (좌클릭)", "1 (우클릭)", "2 (중클릭)"};

    private int scroll = 0;
    private int listX, listW, listTop, listBottom;
    private int awaitingIndex = -1;
    private int awaitingColumn = 0; // 편집 대기 중인 칸 (0=메인, 1=보조, 2=3번째)
    /** 키 칸 3개의 X 와 폭 (클릭 히트박스 공유). */
    private int keyColX, keyColW;
    private int conflictIndex = -1;
    private long conflictUntil = 0L;
    private String conflictOtherName = "";
    private int rowYClickButton, rowYClickAction, rowYDebug, rowYAutoMap, rowYPreset;
    /** v5.1.0: 상단 이조 컨트롤 줄 Y / 값 텍스트 중심 X (버튼 사이). */
    private int transposeRowY, transposeTextX;
    private String autoMapMessage = null;
    private long autoMapUntil = 0L;
    private boolean autoMapSuccess = false;
    /** 사용자가 메뉴에서 선택해서 보고 있는 preset (null=자동 활성) */
    private String selectedPreset = null;
    /** 탭 클릭 영역 (render 마다 갱신) */
    private final List<TabArea> tabAreas = new ArrayList<>();

    private record TabArea(String preset, int x1, int x2) {}

    public MusixMenuScreen(Screen parent) {
        super(Text.literal("Musix"), parent);
    }

    private String currentPreset() {
        return selectedPreset != null ? selectedPreset : KeyBindings.activePresetName();
    }

    @Override
    protected void initContent() {
        headerButton("키 초기화", 60, () -> {
            MusixClient.config().resetSettingsToDefaults();
            KeyBindings.resetPreset(currentPreset());
            awaitingIndex = -1;
            awaitingColumn = 0;
        });

        // v5.1.0: 상단 이조 컨트롤 — [-12][-1] (값) [+1][+12]. 메뉴에서만 조절.
        transposeRowY = CONTENT_Y;
        int th = 14, twS = 22, twL = 28, tg = 3, valW = 50;
        int tTotal = twL + tg + twS + tg + valW + tg + twS + tg + twL;
        int tx2 = contentX() + contentW() - tTotal;
        this.addDrawableChild(MusixButton.create(Text.literal("-12"), b -> adjustTranspose(-12))
                .dimensions(tx2, transposeRowY, twL, th).build()); tx2 += twL + tg;
        this.addDrawableChild(MusixButton.create(Text.literal("-1"), b -> adjustTranspose(-1))
                .dimensions(tx2, transposeRowY, twS, th).build()); tx2 += twS + tg;
        transposeTextX = tx2 + valW / 2; tx2 += valW + tg;
        this.addDrawableChild(MusixButton.create(Text.literal("+1"), b -> adjustTranspose(1))
                .dimensions(tx2, transposeRowY, twS, th).build()); tx2 += twS + tg;
        this.addDrawableChild(MusixButton.create(Text.literal("+12"), b -> adjustTranspose(12))
                .dimensions(tx2, transposeRowY, twL, th).build());
    }

    /** v5.1.0: 이조값 조절 (DB 즉시 저장). */
    private void adjustTranspose(int delta) {
        MusixConfig cfg = MusixClient.config();
        if (cfg != null) cfg.setTransposeSemitones(cfg.transposeSemitones + delta);
    }

    @Override
    protected void renderContent(DrawContext context, int mouseX, int mouseY) {
        TextRenderer tr = this.textRenderer;
        // v4.1.0: 상태 박스 완전 제거 → MusixStatsScreen 으로 이동
        // 자동 매핑은 advanced 화면 또는 자동매핑 기능으로 대체. 모든 row Y 비활성.
        rowYClickButton = -1;
        rowYClickAction = -1;
        rowYDebug = -1;
        rowYAutoMap = -1;

        MusixConfig cfg = MusixClient.config();
        // v5.1.0: 상단 이조 값 표시 ([-12][-1] (값) [+1][+12] 버튼은 init() 에서 추가)
        int tsv = cfg.transposeSemitones;
        String tLabel = tsv == 0 ? "원음" : (tsv > 0 ? "+" : "") + tsv + "반음";
        context.drawText(tr, "MIDI 이조", contentX(), transposeRowY + 3, COLOR_LABEL, false);
        MusixTheme.centered(context, tr, tLabel, transposeTextX, transposeRowY + 3,
                tsv == 0 ? COLOR_VERSION : COLOR_OK);
        String active = KeyBindings.activePresetName();
        String shown = currentPreset();

        // ===== preset 탭 UI (상태 박스 자리 없어져서 키 매핑 표가 위로) =====
        listX = contentX();
        listW = contentW();
        int tabsY = CONTENT_Y + 20;
        int tabH = 14;
        rowYPreset = tabsY;
        tabAreas.clear();

        int tx = listX;
        for (String preset : MusixConfig.ALL_PRESETS) {
            int noteCount = KeyBindings.getNotes(preset).size();
            String name = cfg.displayNameOf(preset) + " (" + noteCount + ")";
            String label = (preset.equals(active) ? "● " : "") + name;
            // 폭은 "● 마커 포함" 기준으로 예약 → 활성/비활성 모두 동일 폭
            int w = tr.getWidth("● " + name) + 10;
            boolean isShown = preset.equals(shown);
            int textColor = isShown ? MusixTheme.ON_ACCENT : COLOR_VALUE;
            boolean hot = mouseX >= tx && mouseX < tx + w && mouseY >= tabsY && mouseY < tabsY + tabH;
            MusixTheme.roundRect(context, tx, tabsY, w, tabH, 5,
                    isShown ? MusixTheme.ACCENT : hot ? MusixTheme.HOVER : MusixTheme.RAISED);
            // 텍스트 가운데 정렬
            int textW = tr.getWidth(label);
            int textX = tx + (w - textW) / 2;
            context.drawText(tr, label, textX, tabsY + 3, textColor, false);
            tabAreas.add(new TabArea(preset, tx, tx + w));
            tx += w + 4;
        }
        // 탭 옆 마지막 상자 제목 표시 제거 (v3.4.1)

        // 컬럼 라벨 + 리스트
        int colLabelY = tabsY + tabH + 6;
        listTop = colLabelY + 12;

        // v5.3.0: 음량 탭은 상자 슬롯/사용 횟수 개념이 없어 컬럼 구성이 다르다
        boolean volumeTab = MusixConfig.PRESET_VOLUME.equals(shown);
        listBottom = contentBottom();

        // 이름과 슬롯은 필요한 만큼만 쓰고 나머지를 키 칸에 준다 (작은 창에서 조합 키가 잘리지 않게)
        List<KeyBindings.NoteEntry> notes = KeyBindings.getNotes(shown);
        int nameW = tr.getWidth("노트");
        for (KeyBindings.NoteEntry n : notes) nameW = Math.max(nameW, tr.getWidth(n.mapping().note));
        int colNote = listX + 8, colSlot = colNote + nameW + 12, colMainKey = colSlot + (volumeTab ? 4 : 30);
        keyColX = colMainKey;
        keyColW = (listX + listW - colMainKey - 36) / 3;
        context.drawText(tr, volumeTab ? "동작" : "노트", colNote, colLabelY, COLOR_LABEL, false);
        if (!volumeTab) context.drawText(tr, "슬롯", colSlot, colLabelY, COLOR_LABEL, false);
        context.drawText(tr, "메인 키", colMainKey, colLabelY, COLOR_LABEL, false);
        context.drawText(tr, "보조 키", keyColX + keyColW, colLabelY, COLOR_LABEL, false);
        context.drawText(tr, "3번째 키", keyColX + keyColW * 2, colLabelY, COLOR_LABEL, false);
        String countHeader = volumeTab ? ("현재 음량 " + VolumeController.current()) : "사용";
        context.drawText(tr, countHeader, listX + listW - tr.getWidth(countHeader) - 10,
                colLabelY, volumeTab ? COLOR_OK : COLOR_LABEL, false);

        MusixTheme.panel(context, listX, listTop, listW, listBottom - listTop);

        long now = System.currentTimeMillis();
        boolean conflictActive = conflictUntil > now;
        if (!conflictActive) conflictIndex = -1;

        MusixTheme.scissor(context, listX + 1, listTop + 1, listX + listW - 1, listBottom - 1);
        int rowIndex = 0;
        for (KeyBindings.NoteEntry note : notes) {
            int rowY = listTop + 3 + rowIndex * ROW_HEIGHT - scroll;
            if (rowY + ROW_HEIGHT >= listTop && rowY < listBottom) {
                boolean rowHot = mouseX >= listX && mouseX < listX + listW && mouseY >= listTop && mouseY < listBottom
                        && mouseY >= rowY && mouseY < rowY + ROW_HEIGHT;
                int rowColor = rowIndex == awaitingIndex ? COLOR_ROW_AWAIT
                        : conflictActive && rowIndex == conflictIndex ? COLOR_ROW_CONFLICT
                        : rowHot ? COLOR_ROW_HOVER : 0;
                if (rowColor != 0) context.fill(listX + 1, rowY, listX + listW - 1, rowY + ROW_HEIGHT, rowColor);
                String noteName = note.mapping().note;
                // 옥타브가 바뀌는 자리에만 구분선을 긋는다
                if (rowIndex > 0 && noteName != null && noteName.matches("C\\d")) {
                    context.fill(listX + 6, rowY, listX + listW - 6, rowY + 1, MusixTheme.LINE);
                }
                int textY = rowY + 5;
                boolean isSharp = noteName != null && noteName.contains("#");
                int noteColor;
                if (conflictActive && rowIndex == conflictIndex) noteColor = COLOR_WARN;
                else if (isSharp) noteColor = COLOR_SHARP; // 반음: 조금 어둡게
                else              noteColor = COLOR_VALUE;   // 본음: 흰색
                context.drawText(tr, noteName, colNote, textY, noteColor, false);
                if (!volumeTab) {
                    context.drawText(tr, "#" + note.mapping().slot, colSlot, textY, COLOR_VERSION, false);
                }

                boolean rowConflict = conflictActive && rowIndex == conflictIndex;
                String[] labels = {note.displayKey(), note.displaySecondaryKey(), note.displayTertiaryKey()};
                boolean[] unbound = {note.isUnbound(), note.isSecondaryUnbound(), note.isTertiaryUnbound()};
                for (int col = 0; col < 3; col++) {
                    boolean waiting = rowIndex == awaitingIndex && col == awaitingColumn;
                    // 미설정: 메인 키는 경고색, 나머지는 회색 "-"
                    int keyColor = waiting ? MusixTheme.ON_ACCENT
                            : unbound[col] ? (col == 0 ? COLOR_WARN : COLOR_VERSION)
                            : rowConflict ? COLOR_WARN : COLOR_VALUE;
                    String keyText = MusixTheme.fit(tr, waiting ? "▶ 입력" : labels[col], keyColW - 11);
                    int keyX = keyColX + keyColW * col;
                    if (waiting || !unbound[col]) {
                        keyCap(context, keyX - 5, rowY + 2, tr.getWidth(keyText) + 9, ROW_HEIGHT - 3,
                                waiting ? MusixTheme.ACCENT : MusixTheme.HOVER);
                    }
                    context.drawText(tr, keyText, keyX, textY, keyColor, false);
                }
                // 사용 횟수 표시
                int cnt = MusixStatus.countOf(note.mapping().note);
                if (cnt > 0) {
                    String cntStr = "× " + cnt;
                    context.drawText(tr, cntStr, listX + listW - tr.getWidth(cntStr) - 10,
                            textY, COLOR_OK, false);
                }
            }
            rowIndex++;
        }
        context.disableScissor();

        String help;
        int helpColor;
        if (conflictActive) {
            if (conflictIndex == CONFLICT_MENU_KEY)      help = "⚠ 메뉴 키와 충돌 — 변경 거부됨";
            else if (conflictIndex == CONFLICT_OTHER_TAB)
                help = "⚠ 다른 탭의 '" + conflictOtherName + "' 이(가) 이미 사용 중";
            else if (conflictIndex >= 0 && conflictIndex < notes.size())
                help = "⚠ '" + notes.get(conflictIndex).mapping().note + "' 이미 사용 중";
            else help = "⚠ 키 충돌";
            helpColor = COLOR_WARN;
        } else if (awaitingIndex >= 0) {
            help = awaitingColumn > 0
                    ? (awaitingColumn == 1 ? "보조" : "3번째") + " 키를 누르세요 · Space 등 조합 가능 · ESC 해제"
                    : "메인 키를 누르세요 · Space 등 조합 가능 · ESC 기본값";
            helpColor = COLOR_AWAITING;
        } else if (volumeTab) {
            help = "악기 상자에서 쓰는 음량 키 · 9~10 은 들리는 거리만 늘어남";
            helpColor = COLOR_VERSION;
        } else {
            help = "프리셋 '" + KeyLayouts.label(KeyLayouts.active()) + "' · 좌클릭 변경 · 우클릭 해제";
            helpColor = COLOR_VERSION;
        }
        header(context, "키 설정", help, help, helpColor);
    }

    /** 키 이름 뒤의 작은 자판 모양. 행마다 여러 번 그리므로 roundRect 대신 사각형 두 개로 그린다. */
    private static void keyCap(DrawContext ctx, int x, int y, int w, int h, int color) {
        ctx.fill(x + 1, y, x + w - 1, y + h, color);
        ctx.fill(x, y + 1, x + w, y + h - 1, color);
    }

    @Override
    protected boolean contentClicked(double mouseX, double mouseY, int button) {
        if (button != 0 && button != 1) return false;

        // preset 탭 클릭
        if (mouseY >= rowYPreset && mouseY < rowYPreset + 14) {
            for (TabArea ta : tabAreas) {
                if (mouseX >= ta.x1 && mouseX < ta.x2) {
                    selectedPreset = ta.preset;
                    scroll = 0;
                    awaitingIndex = -1;
                    awaitingColumn = 0;
                    return true;
                }
            }
        }
        // v4.0.4: 클릭 버튼/동작 라인 메뉴에서 제거 (rowY = -1 이면 작동 안 함)
        if (rowYClickButton >= 0 && mouseY >= rowYClickButton && mouseY < rowYClickButton + ROW_HEIGHT) {
            MusixConfig cfg = MusixClient.config();
            int next = (cfg.clickButton + (button == 1 ? CLICK_BUTTONS.length - 1 : 1)) % CLICK_BUTTONS.length;
            cfg.setClickButton(next);
            return true;
        }
        if (rowYClickAction >= 0 && mouseY >= rowYClickAction && mouseY < rowYClickAction + ROW_HEIGHT) {
            MusixConfig cfg = MusixClient.config();
            int idx = indexOf(CLICK_ACTIONS, cfg.clickAction);
            int next = (idx + (button == 1 ? CLICK_ACTIONS.length - 1 : 1)) % CLICK_ACTIONS.length;
            cfg.setClickAction(CLICK_ACTIONS[next]);
            return true;
        }
        // 디버그 라인은 고급 설정 화면에서만
        // v5.3.0: rowYAutoMap 이 -1 (비활성) 일 때 화면 최상단 클릭이 자동매핑을 실행하던 버그 수정
        if (rowYAutoMap >= 0 && mouseY >= rowYAutoMap && mouseY < rowYAutoMap + ROW_HEIGHT) {
            // v3.8.0: 이름 기반 매핑 먼저 시도, 0매칭이면 인덱스 기반으로 폴백.
            KeyBindings.AutoMapResult result = KeyBindings.autoMapFromItemNames();
            if (!result.success()) {
                KeyBindings.AutoMapResult fallback = KeyBindings.autoMapFromLastContainer();
                if (fallback.success()) result = fallback;
            }
            autoMapMessage = result.message();
            autoMapSuccess = result.success();
            autoMapUntil = System.currentTimeMillis() + 4000L;
            return true;
        }

        if (mouseX >= listX && mouseX <= listX + listW
                && mouseY >= listTop && mouseY <= listBottom) {
            int relY = (int) mouseY - (listTop + 3) + scroll;
            if (relY >= 0) {
                int row = relY / ROW_HEIGHT;
                if (row >= 0 && row < KeyBindings.getNotes(currentPreset()).size()) {
                    int col = Math.max(0, Math.min(2, (int) ((mouseX - keyColX + 4) / keyColW)));
                    if (button == 1) {
                        // 우클릭 = 해당 칸 해제
                        KeyBindings.NoteEntry n = KeyBindings.getNote(currentPreset(), row);
                        if (n != null) {
                            n.setKeyForColumn(col, InputUtil.UNKNOWN_KEY, 0);
                        }
                        awaitingIndex = -1;
                        awaitingColumn = 0;
                    } else {
                        awaitingIndex = row;
                        awaitingColumn = col;
                    }
                    return true;
                }
            }
            awaitingIndex = -1;
            awaitingColumn = 0;
            return true;
        }
        return false;
    }

    private void cyclePreset(int direction) {
        List<String> all = MusixConfig.ALL_PRESETS;
        int idx = all.indexOf(currentPreset());
        if (idx < 0) idx = 0;
        idx = (idx + direction + all.size()) % all.size();
        selectedPreset = all.get(idx);
        scroll = 0;
    }

    private static int indexOf(String[] arr, String value) {
        if (value == null) return 0;
        for (int i = 0; i < arr.length; i++) if (arr[i].equals(value)) return i;
        return 0;
    }

    @Override
    protected void contentScrolled(double mouseX, double mouseY, double amount) {
        if (mouseY >= listTop && mouseY <= listBottom) {
            scroll -= (int) (amount * ROW_HEIGHT * 2);
            clampScroll();
        }
    }

    private void clampScroll() {
        int contentH = KeyBindings.getNotes(currentPreset()).size() * ROW_HEIGHT + 6;
        int viewH = listBottom - listTop;
        int maxScroll = Math.max(0, contentH - viewH);
        if (scroll < 0) scroll = 0;
        if (scroll > maxScroll) scroll = maxScroll;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (awaitingIndex >= 0) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                tryResetToDefault(awaitingIndex);
                awaitingIndex = -1;
                awaitingColumn = 0;
                return true;
            }
            // v5.3.0: 조합키로 쓰이는 키(Shift/Ctrl/Alt/Win/Space/Tab/CapsLock/Enter/\/Backspace)는
            // 단독 매핑 불가 — 사용자가 Tab+1 처럼 조합을 완성할 때까지 대기
            if (KeyBindings.isModifierKey(keyCode)) return true;

            // v3.12.0: 눌려있는 조합키 비트를 mods 에 덧붙임
            int effectiveMods = KeyBindings.augmentMods(modifiers);
            int mods = effectiveMods & KeyBindings.MOD_MASK;
            if (hasConflict(awaitingIndex, keyCode, scanCode, mods)) return true;
            InputUtil.Key key = InputUtil.fromKeyCode(keyCode, scanCode);
            applyKeyChange(awaitingIndex, key, mods);
            awaitingIndex = -1;
            awaitingColumn = 0;
            return true;
        }
        KeyBinding menu = KeyBindings.getMenuBinding();
        if (menu != null && menu.matchesKey(keyCode, scanCode)) {
            this.close();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private boolean hasConflict(int ownIndex, int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_UNKNOWN && scanCode == 0) return false;
        if (modifiers == 0 && KeyBindings.menuKeyMatches(keyCode, scanCode)) {
            conflictIndex = CONFLICT_MENU_KEY;
            conflictUntil = System.currentTimeMillis() + CONFLICT_FLASH_MS;
            return true;
        }
        int existing = KeyBindings.findNoteIndexByKey(currentPreset(), keyCode, scanCode, modifiers);
        // v5.8.0: 음끼리는 같은 키를 허용한다 (함께 울림). 음량 동작은 하나만 실행되므로 계속 거부.
        if (existing >= 0 && existing != ownIndex && MusixConfig.PRESET_VOLUME.equals(currentPreset())) {
            conflictIndex = existing;
            conflictUntil = System.currentTimeMillis() + CONFLICT_FLASH_MS;
            return true;
        }
        // v5.7.0: 음량 키는 모든 악기에서 음보다 먼저 처리되므로, 겹치면 그 음이 조용히 안 울린다.
        boolean volumeTab = MusixConfig.PRESET_VOLUME.equals(currentPreset());
        for (String other : MusixConfig.ALL_PRESETS) {
            if (volumeTab == MusixConfig.PRESET_VOLUME.equals(other)) continue;
            int idx = KeyBindings.findNoteIndexByKey(other, keyCode, scanCode, modifiers);
            if (idx < 0) continue;
            conflictOtherName = KeyBindings.getNote(other, idx).mapping().note;
            conflictIndex = CONFLICT_OTHER_TAB;
            conflictUntil = System.currentTimeMillis() + CONFLICT_FLASH_MS;
            return true;
        }
        // v4.2.0: 자기 음의 반대 칸과 충돌 거부 (같은 음 메인=보조 동일 키 방지)
        KeyBindings.NoteEntry self = KeyBindings.getNote(currentPreset(), ownIndex);
        if (self != null) {
            boolean clashSelf = false;
            for (int col = 0; col < 3; col++) {
                if (col != awaitingColumn) clashSelf |= self.matchesColumn(col, keyCode, scanCode, modifiers);
            }
            if (clashSelf) {
                conflictIndex = ownIndex;
                conflictUntil = System.currentTimeMillis() + CONFLICT_FLASH_MS;
                return true;
            }
        }
        return false;
    }

    private void tryResetToDefault(int index) {
        KeyBindings.NoteEntry note = KeyBindings.getNote(currentPreset(), index);
        if (note == null) return;
        // v4.2.0: 보조 키 편집 중 ESC → 보조 키만 해제 (메인 보존)
        if (awaitingColumn > 0) {
            note.setKeyForColumn(awaitingColumn, InputUtil.UNKNOWN_KEY, 0);
            return;
        }
        String defaultTk = MusixConfig.lookupDefaultKey(note.mapping().preset, note.mapping().note);
        if (defaultTk == null) return;
        InputUtil.Key defaultKey;
        try {
            defaultKey = defaultTk.isEmpty() ? InputUtil.UNKNOWN_KEY : InputUtil.fromTranslationKey(defaultTk);
        } catch (IllegalArgumentException e) { return; }
        int kc = defaultKey.getCategory() == InputUtil.Type.KEYSYM ? defaultKey.getCode() : GLFW.GLFW_KEY_UNKNOWN;
        int sc = defaultKey.getCategory() == InputUtil.Type.SCANCODE ? defaultKey.getCode() : 0;
        int defaultMods = MusixConfig.lookupDefaultModifier(note.mapping().preset, note.mapping().note);
        if (hasConflict(index, kc, sc, defaultMods)) return;
        note.setKey(defaultKey, defaultMods); // v4.2.0: 메인 키만 복원 (보조 키 보존)
    }

    private void applyKeyChange(int index, InputUtil.Key key, int modifiers) {
        KeyBindings.NoteEntry note = KeyBindings.getNote(currentPreset(), index);
        if (note == null) return;
        note.setKeyForColumn(awaitingColumn, key, modifiers);
    }

    @Override
    public void close() {
        awaitingIndex = -1;
        awaitingColumn = 0;
        if (this.client != null) this.client.setScreen(this.parent);
    }
}
