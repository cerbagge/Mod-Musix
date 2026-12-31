package com.musix.gui;

import com.musix.MusixClient;
import com.musix.config.MusixConfig;
import com.musix.config.MusixStatus;
import com.musix.key.KeyBindings;
import com.musix.key.KeyHandler;
import com.musix.volume.VolumeController;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.Drawable;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * v5.9.0: 악기 상자를 픽셀 스킨 악기로 보여주는 화면. 스킨 구성은 Musix+ 의 악기별 건반 스킨을 따랐다.
 * GenericContainerScreen 을 상속하므로 키보드/MIDI/자동 매핑은 기본 상자 화면과 똑같이 동작한다.
 *
 * <p>스킨 = textures/skin/&lt;악기&gt;.png (512×256) 한 장. 1픽셀 = 캔버스 1칸:
 * (0,0) 상단 그림 420×60 / 흰건반 14×72 가 C~B 순서로 (0,64), 눌림 (0,138) / 검은건반 8×42 (200,64), 눌림 (200,138).
 * 드럼은 북마다 46·40·34 크기 3개가 가로로 이어지고 (122칸 간격) 눌림은 y=113.
 */
public final class InstrumentScreen extends GenericContainerScreen {
    /** 상자 제목 키워드 → 스킨. 더 구체적인 이름이 먼저 와야 한다 (카우벨 → 벨). */
    private static final String[][] SKINS = {
            {"전자피아노", "epiano"}, {"신디사이저", "synth"}, {"금속실로폰", "ironxylo"}, {"실로폰", "xylophone"},
            {"카우벨", "cowbell"}, {"벨", "bell"}, {"차임", "chime"}, {"디저리두", "didgeridoo"},
            {"벤조", "banjo"}, {"베이스", "bass"}, {"플룻", "flute"}, {"플루트", "flute"},
            {"기타", "guitar"}, {"하프", "harp"},
    };
    private static final int WHITE_W = 14, WHITE_H = 72, BLACK_W = 8, BLACK_H = 42;
    private static final int HEADER_W = 420, HEADER_H = 60, PAD = 6;
    private static final int TEX_W = 512, TEX_H = 256;
    private static final int TOP_BAR = 25;
    /** 상단 막대에서 프리셋 버튼이 시작되는 X ("키 프리셋" 글자 다음). */
    static final int PRESET_X = 62;
    private static final long PRESS_MS = 150L;
    /** 이보다 적게 맞으면 악기가 아닌 상자이므로 내용을 가리지 않는다. */
    private static final double MIN_MATCH = 0.5;

    /** 1.21.2+ 는 텍스처 그리기 API 가 달라 기본 상자 화면을 쓴다. */
    private static boolean supported = true;
    private static GenericContainerScreen checked = null;

    private record Pad(KeyBindings.NoteEntry note, int x, int y, int w, int h,
                       int u, int v, int tw, int th, int pressedU, int pressedV, boolean top) {}

    private final Identifier texture;
    private final boolean drum;
    private final List<Pad> pads = new ArrayList<>();
    private int canvasW, canvasH;
    private double scale = 1;
    private double uiScale = 1;
    /** 확대 전 기준의 화면 크기. width/height 는 다른 모드가 문구 위치를 잡는 데 쓰므로 바꾸지 않는다. */
    int viewW, viewH;
    private int left, top;

    private InstrumentScreen(GenericContainerScreenHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
        this.drum = MusixConfig.PRESET_DRUM.equals(MusixClient.config().activePresetForTitle(title.getString()));
        //? if >=1.21 {
        this.texture = Identifier.of(MusixClient.MOD_ID, "textures/skin/" + skinFor(title.getString()) + ".png");
        //?} else
        /*this.texture = new Identifier(MusixClient.MOD_ID, "textures/skin/" + skinFor(title.getString()) + ".png");*/
    }

    private String skinFor(String title) {
        if (drum) return "drum";
        String t = title.replace(" ", "");
        for (String[] s : SKINS) if (t.contains(s[0])) return s[1];
        return "piano";
    }

    /** 매 틱: 기본 상자 화면이 악기 상자이고 내용이 도착했으면 이 화면으로 바꾼다. */
    public static void swapIfInstrument(MinecraftClient client) {
        if (!(client.currentScreen instanceof GenericContainerScreen gcs)) {
            checked = null;
            return;
        }
        // 설정에서 스킨을 끄고 돌아온 경우에도 기본 상자 화면으로 바꾼다
        if (gcs instanceof InstrumentScreen && (!supported || !MusixClient.config().skinScreen)) {
            client.setScreen(new GenericContainerScreen(gcs.getScreenHandler(), client.player.getInventory(), gcs.getTitle()));
            return;
        }
        if (gcs == checked || gcs instanceof InstrumentScreen || !supported || client.player == null) return;
        MusixConfig cfg = MusixClient.config();
        String title = gcs.getTitle().getString();
        if (!cfg.skinScreen || !cfg.titleMatchesPrefix(title)) return;

        GenericContainerScreenHandler handler = gcs.getScreenHandler();
        Map<Integer, String> names = new HashMap<>();
        for (int i = 0; i < handler.getRows() * 9; i++) {
            ItemStack stack = handler.slots.get(i).getStack();
            if (!stack.isEmpty()) names.put(i, stack.getName().getString());
        }
        if (names.isEmpty()) return; // 아직 서버가 내용을 보내지 않음
        checked = gcs;
        if (KeyBindings.matchRatio(cfg.activePresetForTitle(title), names) < MIN_MATCH) return;
        client.setScreen(new InstrumentScreen(handler, client.player.getInventory(), gcs.getTitle()));
    }

    @Override
    protected void init() {
        uiScale = MusixTheme.uiScale();
        viewW = (int) (this.width / uiScale);
        viewH = (int) (this.height / uiScale);
        super.init();
        double fitW = viewW - 8, fitH = viewH - TOP_BAR - 38;
        pads.clear();
        if (drum) {
            layoutDrum();
        } else {
            layoutKeys();
        }
        scale = Math.min(fitW / canvasW, fitH / canvasH);
        // 스킨 1픽셀이 화면 픽셀 정수배가 되면 또렷하다. 크게 작아지지 않을 때만 맞춘다.
        double pixel = this.client.getWindow().getScaleFactor() * uiScale;
        double snapped = Math.floor(scale * pixel) / pixel;
        if (snapped >= scale * 0.85) scale = snapped;
        left = (int) ((viewW - canvasW * scale) / 2);
        top = TOP_BAR + 6 + (int) ((fitH - canvasH * scale) / 2);
    }

    private void layoutKeys() {
        // F2 부터 G6 까지 흰건반 30개. 양 끝 F2/G6 은 F#2/F#6 을 받쳐주는 장식이다.
        Map<String, KeyBindings.NoteEntry> byName = new HashMap<>();
        for (KeyBindings.NoteEntry n : KeyBindings.getNotes(MusixConfig.PRESET_COMMON)) byName.put(n.mapping().note, n);
        String letters = "CDEFGAB";
        int y = PAD + HEADER_H;
        int i = 0;
        for (int step = 2 * 7 + 3; step <= 6 * 7 + 4; step++, i++) {
            char letter = letters.charAt(step % 7);
            int octave = step / 7;
            int u = step % 7 * WHITE_W;
            int x = PAD + i * WHITE_W;
            pads.add(new Pad(byName.get("" + letter + octave), x, y, WHITE_W, WHITE_H,
                    u, 64, WHITE_W, WHITE_H, u, 138, false));
            KeyBindings.NoteEntry sharp = byName.get(letter + "#" + octave);
            if (sharp != null) pads.add(new Pad(sharp, x + WHITE_W - BLACK_W / 2, y, BLACK_W, BLACK_H,
                    200, 64, BLACK_W, BLACK_H, 200, 138, true));
        }
        canvasW = i * WHITE_W + PAD * 2;
        canvasH = y + WHITE_H + PAD;
    }

    private void layoutDrum() {
        String[] kinds = {"베이스", "스네어", "하이햇", "심벌"};
        String[] levels = {"낮은음", "중간음", "높은음"};
        int[] sizes = {46, 40, 34};
        int cellW = HEADER_W / 6, cellH = 54;
        for (KeyBindings.NoteEntry n : KeyBindings.getNotes(MusixConfig.PRESET_DRUM)) {
            for (int c = 0; c < kinds.length; c++) for (int r = 0; r < levels.length; r++) {
                if (!(kinds[c] + " " + levels[r]).equals(n.mapping().note)) continue;
                int size = sizes[r];
                int u = c * 122 + (r > 0 ? 46 : 0) + (r > 1 ? 40 : 0);
                pads.add(new Pad(n, PAD + (c % 2 * 3 + r) * cellW + (cellW - size) / 2,
                        PAD + HEADER_H + 4 + c / 2 * cellH + (cellH - size) / 2, size, size,
                        u, 64, size, size, u, 113, false));
            }
        }
        canvasW = HEADER_W + PAD * 2;
        canvasH = PAD * 2 + HEADER_H + 4 + 2 * cellH;
    }

    // 모서리를 각각 반올림해 이웃 건반 사이에 틈이 생기지 않게 한다
    private int sx(double x) { return left + (int) Math.round(x * scale); }
    private int sy(double y) { return top + (int) Math.round(y * scale); }

    private void part(DrawContext ctx, double x, double y, double w, double h, int u, int v, int tw, int th) {
        int x0 = sx(x), y0 = sy(y);
        ctx.drawTexture(texture, x0, y0, sx(x + w) - x0, sy(y + h) - y0, u, v, tw, th, TEX_W, TEX_H);
    }

    private Pad padAt(double mouseX, double mouseY) {
        Pad found = null;
        for (Pad p : pads) {
            if (p.note == null || mouseX < sx(p.x) || mouseX >= sx(p.x + p.w)
                    || mouseY < sy(p.y) || mouseY >= sy(p.y + p.h)) continue;
            if (p.top) return p; // 검은건반이 흰건반 위에 있다
            if (found == null) found = p;
        }
        return found;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        if (supported) {
            int mx = (int) (mouseX / uiScale), my = (int) (mouseY / uiScale);
            MusixTheme.begin(context, uiScale);
            try {
                renderInstrument(context, mx, my);
                for (Element e : this.children()) {
                    if (e instanceof Drawable d) d.render(context, mx, my, delta);
                }
            } catch (NoSuchMethodError e) {
                supported = false;
            } finally {
                MusixTheme.end(context);
            }
        }
        // 지원하지 않는 버전이면 다음 틱에 기본 상자 화면으로 돌아간다 (swapIfInstrument)
    }

    private void renderInstrument(DrawContext ctx, int mouseX, int mouseY) {
        TextRenderer tr = this.textRenderer;
        ctx.fill(0, TOP_BAR, viewW, viewH, 0xFF100F0D);
        ctx.fill(0, 0, viewW, TOP_BAR - 1, MusixTheme.SIDEBAR);
        ctx.fill(0, TOP_BAR - 1, viewW, TOP_BAR, MusixTheme.LINE);
        ctx.drawText(tr, "키 프리셋", 10, 8, MusixTheme.MUTED, false);
        MusixTheme.panel(ctx, left, top, sx(canvasW) - left, sy(canvasH) - top);

        part(ctx, PAD, PAD, HEADER_W, HEADER_H, 0, 0, HEADER_W, HEADER_H);
        // 그림에 비워 둔 이름판 (66~196) 과 음량판 (356~408) 가운데에 글자를 쓴다
        int plateY = sy(PAD + 30) - 4;
        String name = MusixTheme.fit(tr, this.title.getString(), sx(126) - sx(0));
        MusixTheme.centered(ctx, tr, name, sx(PAD + 131), plateY, MusixTheme.TEXT);
        String volume = MusixTheme.fit(tr, "음량 " + VolumeController.current(), sx(50) - sx(0));
        MusixTheme.centered(ctx, tr, volume, sx(PAD + 382), plateY, MusixTheme.ACCENT);

        Pad hovered = padAt(mouseX, mouseY);
        for (int layer = 0; layer < 2; layer++) {
            for (Pad p : pads) {
                if (p.top != (layer == 1)) continue;
                boolean pressed = p.note != null && MusixStatus.playedWithin(p.note.mapping().note, PRESS_MS);
                part(ctx, p.x, p.y, p.w, p.h, pressed ? p.pressedU : p.u, pressed ? p.pressedV : p.v, p.tw, p.th);
            }
        }
        if (hovered != null) {
            String hint = hovered.note.mapping().note + "  ·  " + hovered.note.displayKey();
            MusixTheme.centered(ctx, tr, hint, left + (sx(canvasW) - left) / 2, sy(canvasH) + 8, MusixTheme.ACCENT);
        } else {
            int cx = left + (sx(canvasW) - left) / 2;
            MusixTheme.centered(ctx, tr, "클릭 · 키보드 · MIDI 로 연주", cx, sy(canvasH) + 8, MusixTheme.TEXT);
            MusixTheme.centered(ctx, tr, "악기 밖 좌클릭 음량 +  ·  우클릭 음량 -", cx, sy(canvasH) + 20, MusixTheme.MUTED);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        mouseX /= uiScale;
        mouseY /= uiScale;
        if (this.hoveredElement(mouseX, mouseY).isPresent()) return super.mouseClicked(mouseX, mouseY, button);
        Pad pad = padAt(mouseX, mouseY);
        if (pad != null) {
            KeyHandler.clickNote(this.client, this, MusixClient.config(), pad.note);
        } else if ((button == 0 || button == 1) && mouseY >= TOP_BAR && (mouseX < left || mouseX >= sx(canvasW)
                || mouseY < top || mouseY >= sy(canvasH))) {
            VolumeController.stepByOutsideClick(button);
        }
        return true; // 보이지 않는 상자 슬롯이 눌리지 않게 여기서 끝낸다
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        return true;
    }
}
