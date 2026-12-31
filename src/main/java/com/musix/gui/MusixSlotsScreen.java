package com.musix.gui;

import com.musix.MusixClient;
import com.musix.config.MappingSlots;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * v3.10.0: 매핑 슬롯 관리 화면.
 * - 현재 매핑을 이름으로 저장
 * - 저장된 슬롯 목록 → 불러오기/내보내기/삭제
 * - config 폴더의 외부 export JSON → import
 */
public class MusixSlotsScreen extends MusixScreen {
    private static final int COLOR_TITLE  = MusixTheme.TEXT;
    private static final int COLOR_HEADER = MusixTheme.ACCENT;
    private static final int COLOR_VALUE  = MusixTheme.TEXT;
    private static final int COLOR_DIM    = MusixTheme.MUTED;
    private static final int COLOR_OK     = MusixTheme.OK;
    private static final int COLOR_WARN   = MusixTheme.DANGER;
    private static final int ROW_HEIGHT   = 24;
    private static final int LIST_TOP     = 20;
    /** 행 오른쪽 끝에서 각 작업 버튼까지의 거리. */
    private static final int LOAD_X = 156, EXPORT_X = 100, DELETE_X = 44;

    private TextFieldWidget nameField;
    private ButtonWidget saveBtn;
    private List<String> slotNames;
    private List<Path> importFiles;
    /** v5.7.0: 슬롯 이름 → 저장 시각. 매 프레임 파일을 읽지 않도록 목록 갱신 때만 채운다. */
    private final Map<String, String> savedAtByName = new HashMap<>();

    private int listX, listY, listW, listH;
    private int importY;
    private double scroll = 0;

    private String flashMessage = null;
    private long flashUntil = 0;
    private boolean flashSuccess = true;

    public MusixSlotsScreen(Screen parent) {
        super(Text.literal("Musix 매핑 슬롯"), parent);
    }

    @Override
    protected void initContent() {
        refreshLists();

        // 상단 입력 + 저장 버튼
        int topY = CONTENT_Y, btnW = 50, startX = contentX(), fieldW = contentW() - btnW - 6, gap = 6;

        nameField = nameField(startX, topY, fieldW, "슬롯 이름 (한글 가능)");
        this.addDrawableChild(nameField);

        saveBtn = MusixButton.create(Text.literal("저장"),
                btn -> doSave()
        ).dimensions(startX + fieldW + gap, topY, btnW, 20).build();
        this.addDrawableChild(saveBtn);

        this.addDrawableChild(MusixButton.create(Text.literal("폴더 열기"),
                //? if >=1.20.2 {
                btn -> Util.getOperatingSystem().open(MappingSlots.slotDir().toUri())
                //?} else
                /*btn -> Util.getOperatingSystem().open(MappingSlots.slotDir().toFile())*/
        ).dimensions(contentX() + contentW() - 60, 9, 60, 16).build());
    }

    private void refreshLists() {
        slotNames = MappingSlots.listNames();
        savedAtByName.clear();
        for (String n : slotNames) savedAtByName.put(n, MappingSlots.savedAt(n));
        importFiles = MappingSlots.findImportableFiles();
    }

    private void flash(String msg, boolean ok) {
        this.flashMessage = msg;
        this.flashSuccess = ok;
        this.flashUntil = System.currentTimeMillis() + 4000L;
    }

    private void doSave() {
        String name = nameField.getText();
        if (!MappingSlots.isValidName(name)) {
            flash("✗ 이름이 유효하지 않음 (1~32자, / \\ .. 금지)", false);
            return;
        }
        boolean ok = MappingSlots.save(name, MusixClient.config());
        flash(ok ? "✓ 저장: '" + name + "'" : "✗ 저장 실패", ok);
        if (ok) {
            nameField.setText("");
            refreshLists();
        }
    }

    private void doLoad(String name) {
        boolean ok = MappingSlots.load(name);
        if (ok) MusixClient.reloadConfig();
        flash(ok ? "✓ 불러옴: '" + name + "'" : "✗ 불러오기 실패", ok);
    }

    private void doExport(String name) {
        Path out = MappingSlots.exportToConfigDir(name);
        flash(out != null ? "✓ 내보냄: " + out.getFileName() : "✗ 내보내기 실패", out != null);
    }

    private void doDelete(String name) {
        boolean ok = MappingSlots.delete(name);
        flash(ok ? "✓ 삭제: '" + name + "'" : "✗ 삭제 실패", ok);
        if (ok) refreshLists();
    }

    private void doImport(Path file) {
        String slotName = nameField.getText().trim();
        if (slotName.isEmpty()) {
            // 자동: 파일명에서 musix-export- 접두사 제거 + .json 제거
            String n = file.getFileName().toString().replaceFirst("\\.json$", "");
            if (n.startsWith("musix-export-")) n = n.substring("musix-export-".length());
            slotName = n.length() > 32 ? n.substring(0, 32) : n; // 이름 상한 (isValidName)
        }
        if (!MappingSlots.isValidName(slotName)) {
            flash("✗ 슬롯 이름이 유효하지 않음", false);
            return;
        }
        boolean ok = MappingSlots.importFile(file, slotName);
        flash(ok ? "✓ 가져옴: '" + slotName + "'" : "✗ 가져오기 실패", ok);
        if (ok) refreshLists();
    }

    @Override
    protected void renderContent(DrawContext context, int mouseX, int mouseY) {
        TextRenderer tr = this.textRenderer;
        boolean flashing = flashMessage != null && System.currentTimeMillis() < flashUntil;
        header(context, "매핑 슬롯", "키와 슬롯 위치를 통째로 저장하고 불러옵니다",
                flashing ? flashMessage : null, flashSuccess ? COLOR_OK : COLOR_WARN);

        // 슬롯 목록 박스
        listX = contentX();
        listY = CONTENT_Y + 26;
        listW = contentW();
        listH = contentBottom() - listY;

        MusixTheme.panel(context, listX, listY, listW, listH);

        // 헤더
        context.drawText(tr, "저장된 슬롯 (" + slotNames.size() + ")",
                listX + 8, listY + 6, COLOR_HEADER, false);
        // 슬롯 목록 + import 목록
        int contentY = listY + LIST_TOP;
        int contentH = listH - LIST_TOP - 4;
        int rowY = contentY - (int) scroll;

        MusixTheme.scissor(context, listX + 1, contentY - 1, listX + listW - 1, contentY + contentH);
        // === 저장된 슬롯 ===
        for (int i = 0; i < slotNames.size(); i++) {
            int y = rowY + i * ROW_HEIGHT;
            if (y < contentY - ROW_HEIGHT || y > contentY + contentH) continue;
            renderSlotRow(context, tr, slotNames.get(i), y, mouseX, mouseY);
        }

        // === Import 가능 파일 (저장된 슬롯 다음에 한 줄 간격) ===
        importY = rowY + slotNames.size() * ROW_HEIGHT + 6;
        if (!importFiles.isEmpty()) {
            context.drawText(tr, "가져오기 (설정 폴더의 export 파일)",
                    listX + 8, importY, COLOR_HEADER, false);
            importY += 12;
            for (int i = 0; i < importFiles.size(); i++) {
                int y = importY + i * ROW_HEIGHT;
                if (y < contentY - ROW_HEIGHT || y > contentY + contentH) continue;
                renderImportRow(context, tr, importFiles.get(i), y, mouseX, mouseY);
            }
        } else {
            context.drawText(tr,
                    MusixTheme.fit(tr, "가져올 musix-export-*.json 파일이 설정 폴더에 없습니다", listW - 16),
                    listX + 8, importY, COLOR_DIM, false);
        }

        context.disableScissor();

    }

    private void renderSlotRow(DrawContext ctx, TextRenderer tr, String name, int y,
                               int mouseX, int mouseY) {
        // 호버 배경
        boolean hover = mouseY >= y - 1 && mouseY < y + ROW_HEIGHT - 1
                && mouseX >= listX + 4 && mouseX < listX + listW - 4;
        if (hover) ctx.fill(listX + 4, y - 1, listX + listW - 4, y + ROW_HEIGHT - 1, 0x33FFFFFF);

        String savedAt = savedAtByName.getOrDefault(name, "");
        ctx.drawText(tr, MusixTheme.fit(tr, name, listW - LOAD_X - 14), listX + 8, y + 2, COLOR_VALUE, false);
        if (savedAt.length() >= 16) {
            ctx.drawText(tr, savedAt.substring(5, 16).replace('T', ' '), listX + 8, y + 12, COLOR_DIM, false); // MM-dd HH:mm
        }
        // 액션 텍스트 버튼 (오른쪽)
        int right = listX + listW;
        MusixTheme.chip(ctx, tr, "불러오기",  right - LOAD_X, y + 7, COLOR_OK);
        MusixTheme.chip(ctx, tr, "내보내기",  right - EXPORT_X, y + 7, COLOR_HEADER);
        MusixTheme.chip(ctx, tr, "삭제",      right - DELETE_X, y + 7, COLOR_WARN);
    }

    private void renderImportRow(DrawContext ctx, TextRenderer tr, Path file, int y,
                                 int mouseX, int mouseY) {
        boolean hover = mouseY >= y - 1 && mouseY < y + ROW_HEIGHT - 1
                && mouseX >= listX + 4 && mouseX < listX + listW - 4;
        if (hover) ctx.fill(listX + 4, y - 1, listX + listW - 4, y + ROW_HEIGHT - 1, 0x33FFFFFF);

        String fn = file.getFileName().toString();
        ctx.drawText(tr, MusixTheme.fit(tr, fn, listW - 74), listX + 8, y + 7, COLOR_VALUE, false);
        int rx = listX + listW - 60;
        MusixTheme.chip(ctx, tr, "가져오기", rx, y + 7, COLOR_OK);
    }

    @Override
    protected boolean contentClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return false;

        int contentY = listY + LIST_TOP;
        int rowY = contentY - (int) scroll;
        // v5.7.0: 스크롤로 목록 밖에 나간 (안 보이는) 행의 [삭제] 등이 눌리지 않게 한다
        if (mouseY < contentY - 1 || mouseY >= listY + listH - 4) return false;

        // 저장된 슬롯 행 클릭
        for (int i = 0; i < slotNames.size(); i++) {
            int y = rowY + i * ROW_HEIGHT;
            if (mouseY < y - 1 || mouseY >= y + ROW_HEIGHT - 1) continue;
            double fromRight = listX + listW - mouseX;
            if (fromRight <= LOAD_X && fromRight > EXPORT_X + 4) {
                doLoad(slotNames.get(i));
                return true;
            }
            if (fromRight <= EXPORT_X && fromRight > DELETE_X + 4) {
                doExport(slotNames.get(i));
                return true;
            }
            if (fromRight <= DELETE_X && fromRight > 8) {
                doDelete(slotNames.get(i));
                return true;
            }
        }

        // Import 행 클릭
        int importBaseY = rowY + slotNames.size() * ROW_HEIGHT + 6 + 12;
        for (int i = 0; i < importFiles.size(); i++) {
            int y = importBaseY + i * ROW_HEIGHT;
            if (mouseY < y - 1 || mouseY >= y + ROW_HEIGHT - 1) continue;
            int rx = listX + listW - 60;
            if (mouseX >= rx && mouseX < rx + 52) {
                doImport(importFiles.get(i));
                return true;
            }
        }
        return false;
    }

    @Override
    protected void contentScrolled(double mouseX, double mouseY, double amount) {
        scroll -= amount * 12;
        int totalRows = slotNames.size() + (importFiles.isEmpty() ? 0 : importFiles.size() + 2);
        double maxScroll = Math.max(0, totalRows * ROW_HEIGHT - (listH - LIST_TOP - 4));
        if (scroll < 0) scroll = 0;
        if (scroll > maxScroll) scroll = maxScroll;
    }
}
