package com.musix.gui;

import com.musix.MusixClient;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.option.KeybindsScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

/**
 * v5.9.0: Musix 화면 공통 틀 — 왼쪽 메뉴 + 오른쪽 내용.
 * 안내문과 결과 메시지는 모두 제목 아래 한 줄(header)에 표시해 내용과 겹치지 않는다.
 */
abstract class MusixScreen extends Screen {
    static final int SIDEBAR_W = 104;
    /** 내용이 시작되는 Y (제목/설명/구분선 아래). */
    static final int CONTENT_Y = 46;

    /** 닫을 때 돌아갈 화면. 왼쪽 메뉴로 이동해도 유지된다. */
    protected final Screen parent;
    private double uiScale = 1;
    private int groupLabelCount;
    private final int[] groupLabelY = new int[4];
    private final String[] groupLabels = new String[4];

    protected MusixScreen(Text title, Screen parent) {
        super(title);
        this.parent = parent;
    }

    protected int contentX() { return SIDEBAR_W + 14; }
    protected int contentW() { return this.width - SIDEBAR_W - 28; }
    protected int contentBottom() { return this.height - 10; }

    @Override
    protected final void init() {
        // 이후 모든 좌표는 확대 전 기준이다
        uiScale = MusixTheme.uiScale();
        this.width = (int) (this.width / uiScale);
        this.height = (int) (this.height / uiScale);
        initSidebar();
        initContent();
    }

    protected abstract void initContent();

    protected abstract void renderContent(DrawContext context, int mouseX, int mouseY);

    protected boolean contentClicked(double mouseX, double mouseY, int button) { return false; }

    protected void contentScrolled(double mouseX, double mouseY, double amount) {}

    @Override
    public final void render(DrawContext context, int mouseX, int mouseY, float delta) {
        int mx = (int) (mouseX / uiScale), my = (int) (mouseY / uiScale);
        MusixTheme.begin(context, uiScale);
        // 1.20.2+ 는 super.render 가 배경+위젯 / 1.20.1 은 renderBackground 후 super.render
        //? if <1.20.2
        /*this.renderBackground(context);*/
        super.render(context, mx, my, delta);
        renderContent(context, mx, my);
        MusixTheme.end(context);
    }

    @Override
    public final boolean mouseClicked(double mouseX, double mouseY, int button) {
        double mx = mouseX / uiScale, my = mouseY / uiScale;
        return super.mouseClicked(mx, my, button) || contentClicked(mx, my, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return super.mouseReleased(mouseX / uiScale, mouseY / uiScale, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        return super.mouseDragged(mouseX / uiScale, mouseY / uiScale, button, deltaX / uiScale, deltaY / uiScale);
    }

    @Override
    //? if >=1.20.2 {
    public final boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double amount) {
    //?} else
    /*public final boolean mouseScrolled(double mouseX, double mouseY, double amount) {*/
        contentScrolled(mouseX / uiScale, mouseY / uiScale, amount);
        return true;
    }

    private void initSidebar() {
        groupLabelCount = 0;
        int y = group("연주", 28);
        y = nav(y, "키 설정", "keys", this instanceof MusixMenuScreen, () -> new MusixMenuScreen(parent));
        y = nav(y, "키 프리셋", "bookmark", this instanceof MusixLayoutsScreen, () -> new MusixLayoutsScreen(parent));
        y = nav(y, "매핑 슬롯", "folder", this instanceof MusixSlotsScreen, () -> new MusixSlotsScreen(parent));
        y = group("설정", y + 4);
        y = nav(y, "고급 설정", "sliders", this instanceof MusixAdvancedScreen, () -> new MusixAdvancedScreen(parent));
        y = nav(y, "MIDI", "midi", this instanceof MusixMidiScreen, () -> new MusixMidiScreen(parent));
        y = nav(y, "MIDI 음량", "knob", this instanceof MusixMidiVolumeScreen, () -> new MusixMidiVolumeScreen(parent));
        y = nav(y, "게임 키", "gamepad", false, () -> new KeybindsScreen(this, this.client.options));
        y = group("기타", y + 4);
        y = nav(y, "통계", "chart", this instanceof MusixStatsScreen, () -> new MusixStatsScreen(parent));
        this.addDrawableChild(new MusixButton(6, y, SIDEBAR_W - 12, 15, Text.literal("설정 폴더"), btn ->
                //? if >=1.20.2 {
                Util.getOperatingSystem().open(FabricLoader.getInstance().getConfigDir().toUri())
                //?} else
                /*Util.getOperatingSystem().open(FabricLoader.getInstance().getConfigDir().toFile())*/
        ).asNav("open", false));
        this.addDrawableChild(new MusixButton(6, this.height - 21, SIDEBAR_W - 12, 15, Text.literal("닫기"),
                btn -> this.close()).asNav("close", false));
    }

    private int group(String label, int y) {
        groupLabels[groupLabelCount] = label;
        groupLabelY[groupLabelCount++] = y;
        return y + 11;
    }

    private int nav(int y, String label, String icon, boolean current, java.util.function.Supplier<Screen> target) {
        this.addDrawableChild(new MusixButton(6, y, SIDEBAR_W - 12, 15, Text.literal(label), btn -> {
            if (!current && this.client != null) this.client.setScreen(target.get());
        }).asNav(icon, current));
        return y + 16;
    }

    /** 제목 줄 오른쪽 끝의 작업 버튼. */
    protected void headerButton(String label, int width, Runnable action) {
        this.addDrawableChild(MusixButton.create(Text.literal(label), btn -> action.run())
                .dimensions(contentX() + contentW() - width, 9, width, 16).build());
    }

    /** 제목 + 한 줄 안내 + 구분선. message 가 있으면 안내 대신 표시한다. */
    protected void header(DrawContext ctx, String title, String description, String message, int messageColor) {
        ctx.getMatrices().push();
        ctx.getMatrices().translate(contentX(), 9, 0);
        ctx.getMatrices().scale(1.5f, 1.5f, 1f);
        ctx.drawText(this.textRenderer, title, 0, 0, MusixTheme.TEXT, false);
        ctx.getMatrices().pop();
        ctx.drawText(this.textRenderer, MusixTheme.fit(this.textRenderer, message != null ? message : description, contentW()),
                contentX(), 27, message != null ? messageColor : MusixTheme.MUTED, false);
        ctx.fill(contentX(), 40, contentX() + contentW(), 41, MusixTheme.LINE);
    }

    @Override
    //? if >=1.20.2 {
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
    //?} else
    /*public void renderBackground(DrawContext context) {*/
        context.fill(0, 0, this.width, this.height, MusixTheme.BACKDROP);
        MusixTheme.sidebar(context, this.textRenderer, SIDEBAR_W, this.height, "v" + MusixClient.version());
        for (int i = 0; i < groupLabelCount; i++) {
            context.drawText(this.textRenderer, groupLabels[i], 10, groupLabelY[i], MusixTheme.MUTED, false);
        }
        for (Element e : this.children()) {
            if (e instanceof TextFieldWidget f) {
                MusixTheme.roundRect(context, f.getX() - 7, f.getY() - 6, f.getWidth() + 14, 20, 5,
                        f.isFocused() ? MusixTheme.ACCENT : MusixTheme.LINE);
                MusixTheme.roundRect(context, f.getX() - 6, f.getY() - 5, f.getWidth() + 12, 18, 4, MusixTheme.SURFACE);
            }
        }
    }

    /** 테두리는 renderBackground 가 그리므로 글자만 있는 입력칸을 만든다. */
    protected TextFieldWidget nameField(int x, int y, int width, String placeholder) {
        TextFieldWidget f = new TextFieldWidget(this.textRenderer, x + 7, y + 6, width - 14, 12, Text.literal(placeholder));
        f.setDrawsBackground(false);
        f.setMaxLength(32);
        f.setPlaceholder(Text.literal(placeholder).styled(s -> s.withColor(MusixTheme.MUTED & 0xFFFFFF)));
        return f;
    }

    @Override
    public void close() {
        if (this.client != null) this.client.setScreen(this.parent);
    }

    @Override
    public boolean shouldPause() { return false; }
}
