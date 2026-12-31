package com.musix.gui;

import com.musix.MusixClient;
import com.musix.config.KeyLayouts;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import java.util.List;

/** v5.8.0: 키 프리셋 만들기 / 사용 / 이름 변경 / 삭제. */
public class MusixLayoutsScreen extends MusixScreen {
    private static final int COLOR_TITLE = MusixTheme.TEXT;
    private static final int COLOR_DIM   = MusixTheme.MUTED;
    private static final int COLOR_OK    = MusixTheme.OK;
    private static final int COLOR_WARN  = MusixTheme.DANGER;
    private static final int COLOR_LINK  = MusixTheme.ACCENT;
    private static final int ROW_HEIGHT  = 16;
    private static final int LIST_Y = CONTENT_Y + 31;
    /** 행 오른쪽 끝에서 각 작업 글자까지의 거리. */
    private static final int USE_X = 138, RENAME_X = 100, DELETE_X = 36;

    private TextFieldWidget nameField;
    private List<String> names = List.of();
    private String active = KeyLayouts.DEFAULT;
    private String pendingDelete = null;
    private int scroll = 0;
    private String message = "";
    private boolean messageOk = true;

    public MusixLayoutsScreen(Screen parent) {
        super(Text.literal("Musix 키 프리셋"), parent);
    }

    @Override
    protected void initContent() {
        refresh();
        String typed = nameField == null ? "" : nameField.getText();
        nameField = nameField(contentX(), CONTENT_Y, contentW() - 76, "프리셋 이름 (한글 가능)");
        nameField.setText(typed);
        this.addDrawableChild(nameField);
        this.addDrawableChild(MusixButton.create(Text.literal("새로 만들기"), btn -> {
            String name = nameField.getText().trim();
            finish(KeyLayouts.create(name), "만들었습니다: " + name);
        }).dimensions(contentX() + contentW() - 70, CONTENT_Y, 70, 20).build());
    }

    private void refresh() {
        names = KeyLayouts.names();
        active = KeyLayouts.active();
        pendingDelete = null;
        clampScroll();
    }

    /** 이름을 쓰는 작업(만들기/이름 변경)의 마무리. */
    private void finish(boolean ok, String success) {
        message = ok ? success : "이름이 비었거나, 이미 있거나, 쓸 수 없는 이름입니다";
        messageOk = ok;
        if (!ok) return;
        nameField.setText("");
        MusixClient.reloadConfig();
        refresh();
    }

    private int listBottom() { return contentBottom() - 3; }

    private void clampScroll() {
        int visible = Math.max(1, (listBottom() - LIST_Y) / ROW_HEIGHT);
        scroll = Math.max(0, Math.min(scroll, names.size() - visible));
    }

    @Override
    protected void renderContent(DrawContext context, int mouseX, int mouseY) {
        TextRenderer tr = this.textRenderer;
        header(context, "키 프리셋", "현재 키를 복사해 만들고, 바꾼 키는 사용 중인 프리셋에 저장됩니다",
                message.isEmpty() ? null : message, messageOk ? COLOR_OK : COLOR_WARN);
        int listX = contentX(), right = listX + contentW();
        MusixTheme.panel(context, listX, LIST_Y - 5, right - listX, listBottom() - LIST_Y + 7);
        for (int i = scroll; i < names.size(); i++) {
            int y = LIST_Y + (i - scroll) * ROW_HEIGHT;
            if (y + ROW_HEIGHT > listBottom()) break;
            String name = names.get(i);
            boolean isActive = name.equals(active);
            String shown = tr.trimToWidth((isActive ? "● " : "") + KeyLayouts.label(name), right - USE_X - listX - 12);
            context.drawText(tr, shown, listX + 8, y, isActive ? COLOR_OK : COLOR_TITLE, false);
            if (!isActive) MusixTheme.chip(context, tr, "사용", right - USE_X, y, COLOR_OK);
            if (name.isEmpty()) continue; // 기본은 이름 변경/삭제 불가
            MusixTheme.chip(context, tr, "이름 변경", right - RENAME_X, y, COLOR_LINK);
            MusixTheme.chip(context, tr, name.equals(pendingDelete) ? "확인?" : "삭제",
                    right - DELETE_X, y, COLOR_WARN);
        }
    }

    @Override
    protected boolean contentClicked(double mouseX, double mouseY, int button) {
        if (button != 0 || mouseY < LIST_Y || mouseY >= listBottom()) return false;
        int index = scroll + (int) (mouseY - LIST_Y) / ROW_HEIGHT;
        if (index >= names.size() || LIST_Y + (index - scroll + 1) * ROW_HEIGHT > listBottom()) return false;
        String name = names.get(index);
        double fromRight = contentX() + contentW() - mouseX;
        if (fromRight <= 0 || fromRight > USE_X) return false;

        if (fromRight > RENAME_X) {
            messageOk = KeyLayouts.use(name);
            message = messageOk ? "사용 중: " + KeyLayouts.label(name) : "전환하지 못했습니다";
            MusixClient.reloadConfig();
            refresh();
        } else if (name.isEmpty()) {
            return false;
        } else if (fromRight > DELETE_X) {
            String newName = nameField.getText().trim();
            finish(KeyLayouts.rename(name, newName), "이름을 바꿨습니다: " + newName);
        } else if (!name.equals(pendingDelete)) {
            pendingDelete = name;
            messageOk = false;
            message = "'" + name + "' 을(를) 삭제하려면 확인? 을 누르세요";
        } else {
            messageOk = KeyLayouts.delete(name);
            message = messageOk ? "삭제했습니다: " + name : "삭제하지 못했습니다";
            MusixClient.reloadConfig();
            refresh();
        }
        return true;
    }

    @Override
    protected void contentScrolled(double mouseX, double mouseY, double amount) {
        scroll -= (int) Math.signum(amount);
        clampScroll();
    }
}
