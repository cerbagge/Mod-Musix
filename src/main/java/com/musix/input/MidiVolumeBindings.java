package com.musix.input;

import com.musix.MusixClient;
import com.musix.config.MusixConfig;
import com.musix.config.MusixDatabase;
import com.musix.util.DebugChat;
import com.musix.volume.VolumeController;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * v5.10.0: MIDI 러닝 음량 조절.
 * 패드(노트) / 노브·휠(CC) / 피치벤드 중 아무 신호나 학습시켜 음량 동작에 건다.
 *
 * <p>동작 ID 는 {@link VolumeController#runAction} 과 같다 (0=올리기, 1=내리기, 2~11=음량 1~10).
 * 여기에 연속 컨트롤러 전용 {@link #ACTION_KNOB} 하나를 더한다 — 노브/슬라이더를 돌리면
 * 값에 비례해 음량 1~10 이 그대로 따라간다.
 *
 * <p>MIDI 콜백 스레드에서 매칭만 하고 실제 실행은 메인 스레드로 넘긴다.
 */
public final class MidiVolumeBindings {
    private static final Logger LOG = LoggerFactory.getLogger("musix/midi-vol");

    public static final String TYPE_NOTE = "NOTE";
    public static final String TYPE_CC   = "CC";
    public static final String TYPE_BEND = "BEND";

    /** 연속 컨트롤러 전용 동작 — 값 전체 범위를 음량 1~10 에 비례 매핑. */
    public static final int ACTION_KNOB = 100;

    /** CC 발동 임계 / 재무장 임계 (히스테리시스). */
    private static final int CC_TRIGGER = 64;
    private static final int CC_REARM   = 48;
    /** 피치벤드 중앙값과 발동/재무장 편차 (14비트, 0~16383). */
    private static final int BEND_CENTER  = 8192;
    private static final int BEND_TRIGGER = 3000;
    private static final int BEND_REARM   = 1200;

    /** action → 학습된 신호. */
    private static final Map<Integer, Signal> BY_ACTION = new ConcurrentHashMap<>();
    /** 신호 키 → 재무장 여부. false = 이미 발동해서 값이 내려오길 기다리는 중. */
    private static final Map<String, Boolean> ARMED = new ConcurrentHashMap<>();

    /** 학습 대기 중인 action. -1 = 학습 중 아님. */
    private static volatile int learningAction = -1;

    private MidiVolumeBindings() {}

    /**
     * @param direction 피치벤드 전용. +1 = 위로 밀 때, -1 = 아래로 내릴 때. 그 외 타입은 0.
     */
    public record Signal(String type, int channel, int data1, int direction) {
        public String key() { return type + ":" + channel + ":" + data1 + ":" + direction; }

        public String display() {
            String ch = "ch" + (channel + 1);
            return switch (type) {
                case TYPE_NOTE -> "패드/건반 노트 " + data1 + " (" + ch + ")";
                case TYPE_CC   -> "CC " + data1 + " (" + ch + ")";
                case TYPE_BEND -> "피치벤드 " + (direction > 0 ? "위" : direction < 0 ? "아래" : "전체")
                        + " (" + ch + ")";
                default -> type;
            };
        }
    }

    public record ActionInfo(int id, String label) {}

    /** 설정 화면에 보여줄 학습 가능한 동작 목록. */
    public static List<ActionInfo> allActions() {
        List<ActionInfo> list = new ArrayList<>();
        list.add(new ActionInfo(MusixConfig.VOL_ACTION_UP, "음량 올리기"));
        list.add(new ActionInfo(MusixConfig.VOL_ACTION_DOWN, "음량 내리기"));
        for (int v = 1; v <= 10; v++) {
            list.add(new ActionInfo(MusixConfig.VOL_ACTION_SET_BASE + v - 1, "음량 " + v + " 로 지정"));
        }
        list.add(new ActionInfo(ACTION_KNOB, "음량 노브 (값 → 1~10)"));
        return list;
    }

    // === 저장/조회 ===

    public static void reload() {
        BY_ACTION.clear();
        ARMED.clear();
        for (MusixDatabase.MidiVolumeRow r : MusixDatabase.get().getMidiVolumeBindings()) {
            BY_ACTION.put(r.action(), new Signal(r.msgType(), r.channel(), r.data1(), r.direction()));
        }
        if (!BY_ACTION.isEmpty()) LOG.info("[Musix] MIDI 음량 바인딩 {}개 로드", BY_ACTION.size());
    }

    public static Signal get(int action) { return BY_ACTION.get(action); }

    public static void clear(int action) {
        BY_ACTION.remove(action);
        MusixDatabase.get().deleteMidiVolume(action);
    }

    private static void bind(int action, Signal sig) {
        // 같은 신호가 다른 동작에 이미 걸려 있으면 그 쪽을 해제한다 (한 신호 = 한 동작).
        for (Map.Entry<Integer, Signal> e : BY_ACTION.entrySet()) {
            if (e.getKey() != action && sameSource(e.getValue(), sig)) clear(e.getKey());
        }
        BY_ACTION.put(action, sig);
        MusixDatabase.get().upsertMidiVolume(new MusixDatabase.MidiVolumeRow(
                action, sig.type(), sig.channel(), sig.data1(), sig.direction()));
    }

    /** 방향만 다른 피치벤드는 서로 다른 신호로 본다 (위/아래를 각각 다른 동작에 걸 수 있게). */
    private static boolean sameSource(Signal a, Signal b) {
        return a.type().equals(b.type()) && a.channel() == b.channel()
                && a.data1() == b.data1() && a.direction() == b.direction();
    }

    // === 학습 ===

    public static void startLearn(int action) { learningAction = action; }
    public static void cancelLearn()          { learningAction = -1; }
    public static int learningAction()        { return learningAction; }
    public static boolean isLearning()        { return learningAction >= 0; }

    /** 학습 중이면 신호를 잡아 바인딩하고 true. MIDI 스레드에서 호출된다. */
    private static boolean captureIfLearning(Signal sig) {
        int action = learningAction;
        if (action < 0) return false;
        learningAction = -1;
        bind(action, sig);
        LOG.info("[Musix] MIDI 음량 학습: action={} ← {}", action, sig.display());
        return true;
    }

    // === 수신 처리 (MIDI 스레드) ===

    /**
     * NoteOn 처리. 음량 바인딩에 잡히면 true (연주로 넘기지 않는다).
     */
    public static boolean handleNote(int channel, int note) {
        if (learningAction == ACTION_KNOB) return true; // 노트에는 연속 값이 없어 노브로 쓸 수 없다
        Signal sig = new Signal(TYPE_NOTE, channel, note, 0);
        if (captureIfLearning(sig)) return true;
        Integer action = findAction(sig);
        if (action == null) return false;
        run(action);
        return true;
    }

    /** CC 처리. 값이 임계 위로 올라가는 순간 1회 발동, 아래로 내려오면 재무장. */
    public static void handleControlChange(int channel, int cc, int value) {
        Signal sig = new Signal(TYPE_CC, channel, cc, 0);
        if (captureIfLearning(sig)) return;
        Integer action = findAction(sig);
        if (action == null) return;
        if (action == ACTION_KNOB) { runKnob(value, 127); return; }
        if (value >= CC_TRIGGER) {
            if (Boolean.FALSE.equals(ARMED.get(sig.key()))) return;
            ARMED.put(sig.key(), false);
            run(action);
        } else if (value < CC_REARM) {
            ARMED.put(sig.key(), true);
        }
    }

    /** 피치벤드 처리. value14 = 0~16383, 중앙 8192. */
    public static void handlePitchBend(int channel, int value14) {
        int offset = value14 - BEND_CENTER;
        // 학습은 중앙에서 충분히 벗어났을 때만 — 손을 떼고 중앙에 있을 때 잡히면 안 된다.
        if (isLearning()) {
            if (Math.abs(offset) < BEND_TRIGGER) return;
            // 노브 동작으로 학습할 땐 방향을 두지 않는다 (휠 전체 범위를 음량에 매핑).
            int dir = learningAction == ACTION_KNOB ? 0 : (offset > 0 ? 1 : -1);
            captureIfLearning(new Signal(TYPE_BEND, channel, 0, dir));
            return;
        }
        // 노브로 쓰는 경우: 방향 무관, 전체 범위를 음량에 매핑
        Signal knob = BY_ACTION.get(ACTION_KNOB);
        if (knob != null && TYPE_BEND.equals(knob.type()) && knob.channel() == channel) {
            runKnob(value14, 16383);
            return;
        }

        for (int dir = -1; dir <= 1; dir += 2) {
            Signal sig = new Signal(TYPE_BEND, channel, 0, dir);
            Integer action = findAction(sig);
            if (action == null) continue;
            boolean past = dir > 0 ? offset >= BEND_TRIGGER : offset <= -BEND_TRIGGER;
            if (past) {
                if (Boolean.FALSE.equals(ARMED.get(sig.key()))) continue;
                ARMED.put(sig.key(), false);
                run(action);
            } else if (Math.abs(offset) < BEND_REARM) {
                ARMED.put(sig.key(), true);
            }
        }
    }

    private static Integer findAction(Signal sig) {
        for (Map.Entry<Integer, Signal> e : BY_ACTION.entrySet()) {
            if (sameSource(e.getValue(), sig)) return e.getKey();
        }
        return null;
    }

    // === 실행 (메인 스레드) ===

    /** 악기가 열려 있고 MIDI 입력이 켜져 있을 때만 실행한다. */
    private static void onInstrument(Consumer<GenericContainerScreen> action) {
        MinecraftClient client = MinecraftClient.getInstance();
        client.execute(() -> {
            MusixConfig cfg = MusixClient.config();
            if (cfg == null || !cfg.midiEnabled || client.player == null || client.interactionManager == null) return;
            if (!(client.currentScreen instanceof GenericContainerScreen gcs)
                    || !cfg.titleMatchesPrefix(gcs.getTitle().getString())) return;
            action.accept(gcs);
            if (cfg.debugMode) DebugChat.ok("[MIDI-음량] 현재 " + VolumeController.current());
        });
    }

    private static void run(int action) {
        onInstrument(gcs -> VolumeController.runAction(action));
    }

    /** 연속 컨트롤러 값을 음량 1~10 으로. 돌리는 동안 여러 번 오므로 명령어 대신 클릭으로 옮긴다. */
    private static void runKnob(int value, int max) {
        int span = MusixConfig.VOLUME_MAX - MusixConfig.VOLUME_MIN;
        int volume = MusixConfig.VOLUME_MIN + (int) Math.round((double) value / max * span);
        onInstrument(gcs -> VolumeController.moveTo(MinecraftClient.getInstance(), gcs, volume));
    }
}
