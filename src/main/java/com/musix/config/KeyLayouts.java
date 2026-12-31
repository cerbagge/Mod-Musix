package com.musix.config;

import java.util.ArrayList;
import java.util.List;

/**
 * v5.8.0: 이름 붙인 키 프리셋. 음별 키(메인/보조)만 저장하고 상자 슬롯 위치는 건드리지 않는다.
 * - 사용 중인 프리셋의 키는 항상 mappings 테이블에 있고, 다른 프리셋으로 바꿀 때 보관된다.
 *   따라서 키를 바꾸면 사용 중인 프리셋에 그대로 반영된다.
 * - 마지막으로 사용한 프리셋이 다음 실행에도 유지되고, 없어졌으면 기본으로 돌아간다.
 */
public final class KeyLayouts {
    /** 기본 프리셋의 내부 이름. 삭제/이름 변경 불가. */
    public static final String DEFAULT = "";
    private static final String DEFAULT_LABEL = "기본";
    private static final String ACTIVE_KEY = "activeLayout";

    private KeyLayouts() {}

    public static String active() {
        return MusixDatabase.get().getSetting(ACTIVE_KEY, DEFAULT);
    }

    public static String label(String name) {
        return name.isEmpty() ? DEFAULT_LABEL : name;
    }

    /** 최근에 사용한 순서. 기본은 항상 맨 앞. */
    public static List<String> names() {
        List<String> out = new ArrayList<>();
        out.add(DEFAULT);
        out.addAll(MusixDatabase.get().layoutNames());
        return out;
    }

    /** 새 프리셋 이름으로 쓸 수 있는지. */
    public static boolean isNameAvailable(String name) {
        return MappingSlots.isValidName(name) && !DEFAULT_LABEL.equals(name.trim())
                && !names().contains(name.trim());
    }

    /** 현재 키 설정을 복사해 새 프리셋을 만들고 바로 사용한다. */
    public static boolean create(String name) {
        if (!isNameAvailable(name)) return false;
        MusixDatabase db = MusixDatabase.get();
        // 새 프리셋에는 저장된 키가 없으므로 현재 키가 그대로 남는다 = 복사
        if (!db.switchLayout(active(), name.trim())) return false;
        db.setSetting(ACTIVE_KEY, name.trim());
        return true;
    }

    /** 프리셋 전환. 없는 프리셋이면 기본으로 전환한다. 호출 후 MusixClient.reloadConfig() 필요. */
    public static boolean use(String name) {
        MusixDatabase db = MusixDatabase.get();
        String target = names().contains(name) ? name : DEFAULT;
        if (target.equals(active())) return true;
        if (!db.switchLayout(active(), target)) return false;
        db.setSetting(ACTIVE_KEY, target);
        return true;
    }

    public static boolean rename(String oldName, String newName) {
        if (oldName.isEmpty() || !isNameAvailable(newName)) return false;
        boolean wasActive = oldName.equals(active());
        MusixDatabase db = MusixDatabase.get();
        if (!db.renameLayout(oldName, newName.trim())) return false;
        if (wasActive) db.setSetting(ACTIVE_KEY, newName.trim());
        return true;
    }

    /** 사용 중인 프리셋을 지우면 기본으로 전환한다. 호출 후 MusixClient.reloadConfig() 필요. */
    public static boolean delete(String name) {
        if (name.isEmpty()) return false;
        if (name.equals(active()) && !use(DEFAULT)) return false;
        return MusixDatabase.get().deleteLayout(name);
    }

    /** 마지막으로 사용한 프리셋이 사라졌으면 기본 키로 되돌린다 (설정 로드 시 호출). */
    static void ensureActiveExists(MusixDatabase db) {
        String active = active();
        if (active.isEmpty() || db.layoutNames().contains(active)) return;
        if (db.restoreLayout(DEFAULT)) db.setSetting(ACTIVE_KEY, DEFAULT);
    }
}
