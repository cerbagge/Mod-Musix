package com.musix.key;

import com.musix.MusixClient;
import com.musix.config.LastSeenContainer;
import com.musix.config.MusixConfig;
import com.musix.config.MusixStatus;
import com.musix.gui.InstrumentScreen;
import com.musix.gui.LayoutPicker;
import com.musix.gui.MusixMenuScreen;
import com.musix.mixin.HandledScreenAccessor;
import com.musix.util.DebugChat;
import com.musix.volume.VolumeController;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class KeyHandler {
    private KeyHandler() {}

    private static Screen lastDumpedScreen = null;
    private static int dumpDelayTicks = 0;

    /**
     * v5.5.1: 이 비율 미만으로 매칭되면 "유저가 이름만 바꿔 만든 상자" 로 판정해 즉시 닫는다.
     * 정상 악기 상자는 100% 매칭되므로 여유를 크게 둔다 — 서버가 상자 구성을 조금 바꿔
     * 90% 만 맞는 상황에서 상자를 잘못 닫아 연주를 막는 일을 피하기 위함.
     */
    private static final double FAKE_CONTAINER_RATIO = 0.5;

    public static void registerEvents() {
        ClientTickEvents.END_CLIENT_TICK.register(KeyHandler::onTick);
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof GenericContainerScreen gcs) {
                ScreenKeyboardEvents.allowKeyPress(screen).register((scr, key, scancode, modifiers) ->
                        !handleScreenKey(client, gcs, key, scancode, modifiers));
                // v4.0.3: 키 떼면 자동반복 추적 reset
                ScreenKeyboardEvents.allowKeyRelease(screen).register((scr, key, scancode, modifiers) -> {
                    KeyBindings.releaseKey(key);
                    return true;
                });
                // v5.3.0: GUI 밖 좌/우클릭 = 음량 업/다운
                ScreenMouseEvents.allowMouseClick(screen).register((scr, mouseX, mouseY, button) ->
                        !handleScreenMouse(client, gcs, mouseX, mouseY, button));
                // v5.8.0: 악기 상자에서 바로 키 프리셋 선택
                Text title = gcs.getTitle();
                if (title != null && MusixClient.config().titleMatchesPrefix(title.getString())) {
                    LayoutPicker.attach(gcs);
                }
                if (screen != lastDumpedScreen) {
                    dumpDelayTicks = 10;
                    lastDumpedScreen = screen;
                    KeyBindings.clearPressedKeys(); // 화면 전환 시 stale 키 상태 reset
                }
            }
        });
    }

    private static void onTick(MinecraftClient client) {
        VolumeController.tick(client);
        InstrumentScreen.swapIfInstrument(client);
        KeyBinding menu = KeyBindings.getMenuBinding();
        if (menu != null) {
            while (menu.wasPressed()) {
                if (client.currentScreen == null) {
                    client.setScreen(new MusixMenuScreen(null));
                }
            }
        }
        // 상자를 열자마자 설정으로 가면 돌아온 뒤에 마저 센다
        if (dumpDelayTicks > 0 && client.currentScreen instanceof GenericContainerScreen gcs) {
            dumpDelayTicks--;
            if (dumpDelayTicks == 0
                    && MusixClient.config() != null) {
                dumpContainerSlots(gcs, MusixClient.config());
            }
        }
    }

    private static boolean handleScreenKey(MinecraftClient client, GenericContainerScreen screen,
                                           int key, int scancode, int modifiers) {
        if (client.player == null || client.interactionManager == null) return false;
        MusixConfig cfg = MusixClient.config();
        Text title = screen.getTitle();
        if (title == null || !cfg.titleMatchesPrefix(title.getString())) return false;

        String preset = cfg.activePresetForTitle(title.getString());

        // v3.12.0: 눌려있는 조합키 비트를 mods 에 덧붙임 (v5.3.0: 10종으로 확장)
        int effectiveMods = KeyBindings.augmentMods(modifiers);

        if (cfg.debugMode) DebugChat.info("[KeyHandler] OS=" + MusixClient.osName()
                + " preset=" + preset + " key=" + key + " mods=" + effectiveMods
                + (effectiveMods != modifiers ? "(+조합키)" : ""));

        // v5.3.0: 음량 조절 키는 연주 preset 과 무관하게 항상 먼저 검사
        int volAction = matchVolumeAction(key, scancode, effectiveMods);
        if (volAction >= 0) {
            // v5.3.1: 방향키(상대 조절)는 꾹 누르면 OS 자동반복을 그대로 통과시켜
            // VolumeController 의 0.1초 쿨다운 간격으로 연속 조절된다.
            // Tab + 숫자(절대 지정)는 반복해도 같은 값이라 처음 누름만 처리.
            boolean isStep = volAction == MusixConfig.VOL_ACTION_UP
                    || volAction == MusixConfig.VOL_ACTION_DOWN;
            if (!isStep && !KeyBindings.acquireKeyPress(key)) return true;
            VolumeController.runAction(volAction);
            return true;
        }

        if (playMatchingNotes(client, screen, cfg, preset, key, scancode, effectiveMods)) return true;
        // v3.11.1: 매핑 없는 modifier 조합 (Shift+E 등) 차단 — 인벤토리 닫힘 방지.
        // v3.12.0: Space 조합도 포함.
        int relevant = effectiveMods & KeyBindings.MOD_MASK;
        if (relevant != 0 && key != org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
            if (cfg.debugMode) DebugChat.warn("[KeyHandler] 매핑 없는 modifier 조합 차단 key=" + key + " mods=" + effectiveMods);
            return true;
        }
        if (cfg.debugMode) DebugChat.warn("[KeyHandler] 매칭 없음 (preset=" + preset + ")");
        return false;
    }

    /**
     * v5.8.0: 이 키에 매핑된 음을 전부 연주한다 (같은 키를 여러 음에 지정하면 화음).
     * @return 매핑된 음이 하나라도 있으면 true (자동반복이나 클릭 거부여도 키는 소비한다)
     */
    public static boolean playMatchingNotes(MinecraftClient client, GenericContainerScreen screen,
                                            MusixConfig cfg, String preset,
                                            int key, int scancode, int mods) {
        List<KeyBindings.NoteEntry> matched = new ArrayList<>();
        for (KeyBindings.NoteEntry note : KeyBindings.getNotes(preset)) {
            if (note.matches(key, scancode, mods)) matched.add(note);
        }
        if (matched.isEmpty()) return false;
        // v4.0.3: 키 자동반복 방지
        if (!KeyBindings.acquireKeyPress(key)) return true;

        for (KeyBindings.NoteEntry note : matched) clickNote(client, screen, cfg, note);
        return true;
    }

    /** 음 하나의 슬롯을 클릭한다. 상자 밖/차단 슬롯이면 무시. */
    public static void clickNote(MinecraftClient client, GenericContainerScreen screen,
                                 MusixConfig cfg, KeyBindings.NoteEntry note) {
        GenericContainerScreenHandler handler = screen.getScreenHandler();
        // v5.4.1: 클릭 대상을 상자 영역으로만 제한한다.
        // handler.slots.size() 는 플레이어 인벤토리 36칸까지 포함하므로, 매핑이 오염되면
        // 내 인벤토리 슬롯이 클릭되어 아이템이 이동/유실될 수 있다.
        int containerSize = handler.getRows() * 9;
        int slot = note.mapping().slot;
        if (slot < 0 || slot >= containerSize || MusixConfig.BLOCKED_SLOTS.contains(slot)) {
            if (cfg.debugMode) DebugChat.warn("[KeyHandler] 상자 밖/차단 슬롯 " + slot
                    + " (상자 크기 " + containerSize + ") — 클릭 거부");
            return;
        }
        ItemStack stack = handler.slots.get(slot).getStack();
        VolumeController.beforeNoteClick(screen);
        client.interactionManager.clickSlot(handler.syncId, slot, cfg.clickButton,
                parseAction(cfg.clickAction), client.player);
        MusixStatus.recordNote(note.mapping().note, slot);
        if (cfg.debugMode) {
            String si = stack.isEmpty() ? "빈슬롯" : (stack.getName().getString() + "x" + stack.getCount());
            DebugChat.ok("[KeyHandler] " + note.mapping().note + " slot=" + slot + " (" + si + ")");
        }
    }

    /** v5.3.0: volume preset 에서 매칭되는 동작 ID(slot) 를 반환. 없으면 -1. */
    private static int matchVolumeAction(int key, int scancode, int mods) {
        for (KeyBindings.NoteEntry e : KeyBindings.getNotes(MusixConfig.PRESET_VOLUME)) {
            if (e.matches(key, scancode, mods)) return e.mapping().slot;
        }
        return -1;
    }

    /**
     * v5.4.0: GUI 바깥 클릭은 마크 기본 동작(슬롯 -999 패킷)이 곧 서버의 음량 조절이므로
     * 차단하지 않고 그대로 통과시킨다. 모드는 메뉴 표시용 추적값만 갱신한다.
     * 항상 false 를 반환 = 마크 기본 처리 유지.
     */
    private static boolean handleScreenMouse(MinecraftClient client, GenericContainerScreen screen,
                                             double mouseX, double mouseY, int button) {
        if (client.player == null) return false;
        if (button != 0 && button != 1) return false; // 좌/우 클릭만
        MusixConfig cfg = MusixClient.config();
        if (cfg == null) return false;
        Text title = screen.getTitle();
        if (title == null || !cfg.titleMatchesPrefix(title.getString())) return false;

        HandledScreenAccessor acc = (HandledScreenAccessor) screen;
        int gx = acc.musix$getX();
        int gy = acc.musix$getY();
        int gw = acc.musix$getBackgroundWidth();
        int gh = acc.musix$getBackgroundHeight();
        boolean insideGui = mouseX >= gx && mouseX < gx + gw
                && mouseY >= gy && mouseY < gy + gh;
        if (screen instanceof InstrumentScreen) return false; // v5.9.0: 자체 화면이 직접 처리
        if (insideGui) return false; // GUI 안쪽은 평소대로 슬롯 클릭
        if (screen.hoveredElement(mouseX, mouseY).isPresent()) return false; // v5.8.0: 프리셋 버튼 클릭은 음량과 무관

        VolumeController.notePassiveOutsideClick(button);
        if (cfg.debugMode) {
            DebugChat.info("[음량] 사용자가 GUI 밖 " + (button == 0 ? "좌클릭" : "우클릭")
                    + " → 추정 " + VolumeController.current());
        }
        return false; // 마크가 슬롯 -999 패킷을 보내도록 통과
    }

    /**
     * v5.5.1: 제목은 "악기"/"음악" 인데 음 이름이 맞지 않는 상자 경고 + 즉시 닫기.
     * 다른 플레이어가 모루로 이름만 바꿔 만든 상자를 열었을 때의 방어다.
     * 이 시점에 매핑은 이미 (전부-또는-전무 검증으로) 변경되지 않은 상태다.
     */
    private static void warnFakeContainer(GenericContainerScreen gcs, String detail) {
        DebugChat.alert("⚠ 이 상자는 유저가 만든 상자입니다! 안전을 위해 즉시 닫았습니다");
        DebugChat.alert("키 매핑은 변경되지 않았습니다. `/co i` 로 pro 랭크 이상이면 설치 로그를 확인할 수 있습니다");
        DebugChat.warn("[자동매핑] " + detail);
        try {
            gcs.close(); // ESC 와 동일 경로 (서버에 close 패킷 전송 + 화면 닫기)
        } catch (Exception e) {
            MusixClient.LOG.warn("[Musix] 의심 상자 자동 닫기 실패: {}", e.getMessage());
            DebugChat.alert("자동 닫기에 실패했습니다 — ESC 키로 직접 닫아주세요");
        }
    }

    private static void dumpContainerSlots(GenericContainerScreen gcs, MusixConfig cfg) {
        Text title = gcs.getTitle();
        if (title == null || !cfg.titleMatchesPrefix(title.getString())) return;

        GenericContainerScreenHandler handler = gcs.getScreenHandler();
        int containerRows = handler.getRows();
        int containerSize = containerRows * 9;

        List<Integer> nonEmpty = new ArrayList<>();
        Map<Integer, String> itemNames = new LinkedHashMap<>();
        for (int i = 0; i < containerSize && i < handler.slots.size(); i++) {
            if (MusixConfig.BLOCKED_SLOTS.contains(i)) continue; // v3.9.0: 네비/장식 슬롯 무시
            ItemStack stack = handler.slots.get(i).getStack();
            if (!stack.isEmpty()) {
                nonEmpty.add(i);
                itemNames.put(i, stack.getName().getString());
            }
        }
        LastSeenContainer.update(title.getString(), containerRows, nonEmpty, itemNames);

        // v5.3.0: 서버 음량을 알 수 없으므로 악기 상자를 열 때마다 기본값으로 맞춘다
        // v5.6.0: 고급 설정에서 끌 수 있다 (직접 음량을 관리하고 싶은 경우)
        // v5.8.0: 건반 세기 조절은 현재 음량을 알아야 하므로 켜져 있으면 항상 맞춘다
        if (cfg.autoVolumeOnOpen || (cfg.midiEnabled && cfg.midiVelocity)) {
            VolumeController.syncOnContainerOpen();
        }

        // v3.8.0: 상자 열릴 때 아이템 이름 기반 자동 매핑 (옵션, 기본 ON)
        if (cfg.autoMapOnOpen && !itemNames.isEmpty()) {
            KeyBindings.AutoMapResult r = KeyBindings.autoMapFromItemNames();
            // v5.5.0: debugMode 와 무관하게 항상 알린다.
            // 매핑이 조용히 바뀌면 오염을 눈치챌 방법이 없었다.
            if (r.success() && KeyBindings.UNCHANGED_MESSAGE.equals(r.message())) {
                if (cfg.debugMode) DebugChat.info("[자동매핑] " + r.message());
            } else if (r.success()) {
                DebugChat.ok("[자동매핑] " + r.message()
                        + " (되돌리기: 고급 설정 → 매핑 슬롯 → '"
                        + com.musix.config.MappingSlots.AUTO_BACKUP_NAME + "')");
            } else if (r.ratio() < FAKE_CONTAINER_RATIO) {
                // v5.5.1: "악기" 제목인데 음이 거의 안 맞음 = 유저가 이름만 바꿔 만든 상자.
                // 경고하고 즉시 닫는다. 매핑은 이미 변경되지 않은 상태다.
                warnFakeContainer(gcs, r.message());
            } else {
                // 대부분 맞는데 일부만 어긋남 = 서버가 상자 구성을 바꿨을 가능성.
                // 정상 상자를 잘못 닫으면 연주가 막히므로 경고만 한다.
                DebugChat.warn("[자동매핑] " + r.message() + " — 매핑을 유지했습니다");
            }
        }

        if (!cfg.debugMode) return;
        String preset = cfg.activePresetForTitle(title.getString());
        DebugChat.info("[상자열림] '" + title.getString() + "' preset=" + preset
                + " rows=" + containerRows + " 비어있지않은=" + nonEmpty.size());
        for (int row = 0; row < containerRows; row++) {
            StringBuilder rowSb = new StringBuilder();
            for (int col = 0; col < 9; col++) {
                int idx = row * 9 + col;
                if (idx >= handler.slots.size()) break;
                if (!handler.slots.get(idx).getStack().isEmpty()) {
                    if (rowSb.length() > 0) rowSb.append(",");
                    rowSb.append(idx);
                }
            }
            if (rowSb.length() > 0) DebugChat.ok("  행" + row + ": " + rowSb);
        }
        // v3.10.3: 슬롯별 아이템 이름까지 출력 (자동매핑 디버그용)
        for (Map.Entry<Integer, String> e : itemNames.entrySet()) {
            DebugChat.info("  [" + e.getKey() + "] '" + e.getValue() + "'");
        }
    }

    private static SlotActionType parseAction(String name) {
        if (name == null) return SlotActionType.PICKUP;
        return switch (name) {
            case "QUICK_MOVE" -> SlotActionType.QUICK_MOVE;
            case "SWAP"       -> SlotActionType.SWAP;
            case "CLONE"      -> SlotActionType.CLONE;
            case "THROW"      -> SlotActionType.THROW;
            case "PICKUP_ALL" -> SlotActionType.PICKUP_ALL;
            default           -> SlotActionType.PICKUP;
        };
    }
}
