package com.musix.config;

import net.fabricmc.loader.api.FabricLoader;
import org.h2.jdbcx.JdbcDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class MusixDatabase {
    private static final Logger LOG = LoggerFactory.getLogger("musix/db");
    private static MusixDatabase INSTANCE;

    /** H2 ErrorCode.DATABASE_ALREADY_OPEN_1 — 다른 프로세스가 DB 파일을 사용 중. */
    private static final int H2_DATABASE_ALREADY_OPEN = 90020;

    private final JdbcDataSource ds;
    private boolean lockedByOther = false;

    private MusixDatabase(String location) {
        ds = new JdbcDataSource();
        String url = "jdbc:h2:" + location + ";DB_CLOSE_DELAY=-1;MODE=PostgreSQL;CASE_INSENSITIVE_IDENTIFIERS=TRUE";
        ds.setURL(url);
        ds.setUser("musix");
        ds.setPassword("");
    }

    public static MusixDatabase get() {
        if (INSTANCE == null) {
            Path configDir = FabricLoader.getInstance().getConfigDir();
            try { Files.createDirectories(configDir); } catch (Exception ignored) {}
            String dbFile = "file:" + configDir.resolve("musix-data").toAbsolutePath().toString().replace('\\', '/');
            INSTANCE = new MusixDatabase(dbFile);
            if (!INSTANCE.init()) {
                if (INSTANCE.lockedByOther) {
                    // v5.7.0: 클라이언트를 2개 켠 경우 — 손상이 아니므로 격리하면 안 된다.
                    // 이번 실행은 기본값으로 메모리에서만 동작한다 (설정 저장 안 됨).
                    LOG.warn("[Musix] 다른 클라이언트가 DB 사용 중 — 이번 실행의 설정은 저장되지 않습니다");
                    INSTANCE = new MusixDatabase("mem:musix");
                } else {
                    quarantineCorruptedDb(configDir);
                    INSTANCE = new MusixDatabase(dbFile);
                }
                if (!INSTANCE.init()) LOG.error("[Musix] DB 재초기화 실패");
            }
        }
        return INSTANCE;
    }

    private static void quarantineCorruptedDb(Path configDir) {
        String ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        for (String name : new String[]{"musix-data.mv.db", "musix-data.trace.db", "musix-data.lock.db"}) {
            Path src = configDir.resolve(name);
            if (!Files.exists(src)) continue;
            try {
                Files.move(src, configDir.resolve(name + ".broken-" + ts), StandardCopyOption.REPLACE_EXISTING);
                LOG.warn("[Musix] 손상 DB 격리: {}", name);
            } catch (IOException e) { LOG.error("[Musix] 격리 실패: {}", e.getMessage()); }
        }
    }

    public Connection conn() throws SQLException { return ds.getConnection(); }

    private boolean init() {
        try (Connection c = conn(); Statement s = c.createStatement()) {
            s.executeUpdate("CREATE TABLE IF NOT EXISTS settings ("
                    + "k VARCHAR(64) PRIMARY KEY, v VARCHAR(512))");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS mappings ("
                    + "preset VARCHAR(32) NOT NULL, "
                    + "slot INT NOT NULL, "
                    + "note VARCHAR(32) NOT NULL, "
                    + "key_name VARCHAR(128) NOT NULL DEFAULT '', "
                    + "modifiers INT NOT NULL DEFAULT 0, "
                    + "key2_name VARCHAR(128) NOT NULL DEFAULT '', "
                    + "modifiers2 INT NOT NULL DEFAULT 0, "
                    + "key3_name VARCHAR(128) NOT NULL DEFAULT '', "
                    + "modifiers3 INT NOT NULL DEFAULT 0, "
                    + "PRIMARY KEY (preset, slot))");
            // v3.7.1: 기존 사용자 호환 — 옛 스키마에 컬럼이 빠져있을 수 있으므로 안전하게 추가.
            // H2 는 ADD COLUMN IF NOT EXISTS 지원. 기존 데이터는 유지됨.
            migrateAddColumnIfMissing(s, "mappings", "key_name", "VARCHAR(128) NOT NULL DEFAULT ''");
            migrateAddColumnIfMissing(s, "mappings", "modifiers", "INT NOT NULL DEFAULT 0");
            // v4.2.0: 보조 키 컬럼
            migrateAddColumnIfMissing(s, "mappings", "key2_name", "VARCHAR(128) NOT NULL DEFAULT ''");
            migrateAddColumnIfMissing(s, "mappings", "modifiers2", "INT NOT NULL DEFAULT 0");
            // v5.10.0: 3번째 키 컬럼
            migrateAddColumnIfMissing(s, "mappings", "key3_name", "VARCHAR(128) NOT NULL DEFAULT ''");
            migrateAddColumnIfMissing(s, "mappings", "modifiers3", "INT NOT NULL DEFAULT 0");
            // v5.10.0: MIDI 로 학습한 음량 조절 신호. action = VolumeController 동작 ID.
            s.executeUpdate("CREATE TABLE IF NOT EXISTS midi_volume ("
                    + "action INT PRIMARY KEY, "
                    + "msg_type VARCHAR(8) NOT NULL, "
                    + "channel INT NOT NULL DEFAULT 0, "
                    + "data1 INT NOT NULL DEFAULT 0, "
                    + "direction INT NOT NULL DEFAULT 0)");
            // v5.8.0: 키 프리셋 (KeyLayouts)
            s.executeUpdate("CREATE TABLE IF NOT EXISTS layouts ("
                    + "name VARCHAR(32) PRIMARY KEY, last_used BIGINT NOT NULL)");
            s.executeUpdate("CREATE TABLE IF NOT EXISTS layout_keys ("
                    + "layout VARCHAR(32) NOT NULL, preset VARCHAR(32) NOT NULL, note VARCHAR(32) NOT NULL, "
                    + "key_name VARCHAR(128) NOT NULL, modifiers INT NOT NULL, "
                    + "key2_name VARCHAR(128) NOT NULL, modifiers2 INT NOT NULL)");
            migrateAddColumnIfMissing(s, "layout_keys", "key3_name", "VARCHAR(128) NOT NULL DEFAULT ''");
            migrateAddColumnIfMissing(s, "layout_keys", "modifiers3", "INT NOT NULL DEFAULT 0");
            return true;
        } catch (SQLException e) {
            lockedByOther = e.getErrorCode() == H2_DATABASE_ALREADY_OPEN;
            LOG.error("[Musix] DB init 실패: {}", e.getMessage());
            return false;
        }
    }

    /** 옛 버전에서 만들어진 스키마에 새 컬럼이 빠져있을 수 있어 안전하게 추가한다. */
    private void migrateAddColumnIfMissing(Statement s, String table, String column, String typeDef) {
        try {
            s.executeUpdate("ALTER TABLE " + table + " ADD COLUMN IF NOT EXISTS " + column + " " + typeDef);
        } catch (SQLException e) {
            // 이미 있거나 H2 버전 차이로 실패해도 무시 — 기본 CREATE TABLE IF NOT EXISTS 가 신규 사용자를 커버.
            LOG.debug("[Musix] 컬럼 추가 스킵 ({}.{}, 이미 존재 가능): {}", table, column, e.getMessage());
        }
    }

    public String getSetting(String key, String defaultValue) {
        try (Connection c = conn();
             PreparedStatement ps = c.prepareStatement("SELECT v FROM settings WHERE k = ?")) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) { if (rs.next()) return rs.getString(1); }
        } catch (SQLException e) {}
        return defaultValue;
    }

    public void setSetting(String key, String value) {
        try (Connection c = conn();
             PreparedStatement ps = c.prepareStatement(
                     "MERGE INTO settings (k, v) KEY (k) VALUES (?, ?)")) {
            ps.setString(1, key);
            ps.setString(2, value);
            ps.executeUpdate();
        } catch (SQLException e) {}
    }

    public List<MappingRow> getAllMappings(String preset) {
        List<MappingRow> list = new ArrayList<>();
        try (Connection c = conn();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT slot, note, key_name, modifiers, key2_name, modifiers2, key3_name, modifiers3"
                             + " FROM mappings WHERE preset = ? ORDER BY slot")) {
            ps.setString(1, preset);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next())
                    list.add(new MappingRow(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getInt(4),
                            rs.getString(5), rs.getInt(6), rs.getString(7), rs.getInt(8)));
            }
        } catch (SQLException e) {}
        return list;
    }

    public void upsertMapping(String preset, int slot, String note, String keyName, int modifiers) {
        try (Connection c = conn();
             PreparedStatement ps = c.prepareStatement(
                     "MERGE INTO mappings (preset, slot, note, key_name, modifiers) KEY (preset, slot) VALUES (?, ?, ?, ?, ?)")) {
            ps.setString(1, preset);
            ps.setInt(2, slot);
            ps.setString(3, note);
            ps.setString(4, keyName == null ? "" : keyName);
            ps.setInt(5, modifiers);
            ps.executeUpdate();
        } catch (SQLException e) {}
    }

    /** v3.9.1: 음 이름만 변경 (슬롯/키/modifiers 유지). 마이그레이션용. */
    public void renameNote(String preset, String oldNote, String newNote) {
        try (Connection c = conn();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE mappings SET note = ? WHERE preset = ? AND note = ?")) {
            ps.setString(1, newNote);
            ps.setString(2, preset);
            ps.setString(3, oldNote);
            int updated = ps.executeUpdate();
            if (updated > 0) LOG.info("[Musix] 음 이름 변경: '{}' → '{}' ({}개)", oldNote, newNote, updated);
        } catch (SQLException e) {}
    }

    public void updateMappingKey(String preset, int slot, String keyName, int modifiers) {
        try (Connection c = conn();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE mappings SET key_name = ?, modifiers = ? WHERE preset = ? AND slot = ?")) {
            ps.setString(1, keyName == null ? "" : keyName);
            ps.setInt(2, modifiers);
            ps.setString(3, preset);
            ps.setInt(4, slot);
            ps.executeUpdate();
        } catch (SQLException e) {}
    }

    /** v4.2.0: 보조 키만 갱신 (메인 키 컬럼 보존). */
    public void updateMappingSecondaryKey(String preset, int slot, String keyName, int modifiers) {
        try (Connection c = conn();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE mappings SET key2_name = ?, modifiers2 = ? WHERE preset = ? AND slot = ?")) {
            ps.setString(1, keyName == null ? "" : keyName);
            ps.setInt(2, modifiers);
            ps.setString(3, preset);
            ps.setInt(4, slot);
            ps.executeUpdate();
        } catch (SQLException e) {}
    }

    /** v5.10.0: 3번째 키만 갱신 (메인/보조 키 컬럼 보존). */
    public void updateMappingTertiaryKey(String preset, int slot, String keyName, int modifiers) {
        try (Connection c = conn();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE mappings SET key3_name = ?, modifiers3 = ? WHERE preset = ? AND slot = ?")) {
            ps.setString(1, keyName == null ? "" : keyName);
            ps.setInt(2, modifiers);
            ps.setString(3, preset);
            ps.setInt(4, slot);
            ps.executeUpdate();
        } catch (SQLException e) {}
    }

    /** @return 저장 성공 여부. 실패하면 기존 매핑이 그대로 남는다. */
    public boolean replaceMappings(String preset, List<MappingRow> rows) {
        return replaceMappings(Map.of(preset, rows));
    }

    /** v5.7.1: 여러 preset 을 한 트랜잭션으로 교체 — 하나라도 실패하면 전부 취소된다. */
    public boolean replaceMappings(Map<String, List<MappingRow>> byPreset) {
        try (Connection c = conn()) {
            c.setAutoCommit(false);
            try (PreparedStatement del = c.prepareStatement("DELETE FROM mappings WHERE preset = ?")) {
                for (String preset : byPreset.keySet()) {
                    del.setString(1, preset);
                    del.executeUpdate();
                }
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO mappings (preset, slot, note, key_name, modifiers, key2_name, modifiers2,"
                            + " key3_name, modifiers3) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                for (Map.Entry<String, List<MappingRow>> e : byPreset.entrySet()) {
                    for (MappingRow r : e.getValue()) {
                        ps.setString(1, e.getKey());
                        ps.setInt(2, r.slot());
                        ps.setString(3, r.note());
                        ps.setString(4, r.keyName() == null ? "" : r.keyName());
                        ps.setInt(5, r.modifiers());
                        ps.setString(6, r.key2Name() == null ? "" : r.key2Name());
                        ps.setInt(7, r.modifiers2());
                        ps.setString(8, r.key3Name() == null ? "" : r.key3Name());
                        ps.setInt(9, r.modifiers3());
                        ps.executeUpdate();
                    }
                }
            }
            c.commit();
            return true;
        } catch (SQLException e) {
            LOG.error("[Musix] replaceMappings 실패: {}", e.getMessage());
            return false;
        }
    }

    // === v5.8.0: 키 프리셋 (이름 "" = 기본, layouts 테이블에는 넣지 않는다) ===

    /** 저장된 프리셋 이름 (최근 사용 순). */
    public List<String> layoutNames() {
        List<String> list = new ArrayList<>();
        try (Connection c = conn(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT name FROM layouts ORDER BY last_used DESC, name")) {
            while (rs.next()) list.add(rs.getString(1));
        } catch (SQLException e) { LOG.error("[Musix] 프리셋 목록 조회 실패: {}", e.getMessage()); }
        return list;
    }

    /** 현재 키를 from 에 보관하고 to 의 키를 적용한다. to 에 저장된 키가 없으면 현재 키가 남는다. */
    public boolean switchLayout(String from, String to) {
        return layoutTransaction(c -> {
            exec(c, "DELETE FROM layout_keys WHERE layout = ?", from);
            exec(c, "INSERT INTO layout_keys (layout, preset, note, key_name, modifiers, key2_name, modifiers2, "
                    + "key3_name, modifiers3) SELECT CAST(? AS VARCHAR(32)), preset, note, "
                    + "key_name, modifiers, key2_name, modifiers2, key3_name, modifiers3 FROM mappings", from);
            applyLayout(c, to);
            if (!to.isEmpty()) {
                try (PreparedStatement ps = c.prepareStatement(
                        "MERGE INTO layouts (name, last_used) KEY (name) VALUES (?, ?)")) {
                    ps.setString(1, to);
                    ps.setLong(2, System.currentTimeMillis());
                    ps.executeUpdate();
                }
            }
        });
    }

    /** 현재 키를 보관하지 않고 저장된 프리셋의 키만 적용한다. */
    public boolean restoreLayout(String name) {
        return layoutTransaction(c -> applyLayout(c, name));
    }

    public boolean renameLayout(String oldName, String newName) {
        return layoutTransaction(c -> {
            exec(c, "UPDATE layouts SET name = ? WHERE name = ?", newName, oldName);
            exec(c, "UPDATE layout_keys SET layout = ? WHERE layout = ?", newName, oldName);
        });
    }

    public boolean deleteLayout(String name) {
        return layoutTransaction(c -> {
            exec(c, "DELETE FROM layouts WHERE name = ?", name);
            exec(c, "DELETE FROM layout_keys WHERE layout = ?", name);
        });
    }

    private static void applyLayout(Connection c, String name) throws SQLException {
        String match = " FROM layout_keys l WHERE l.layout = ? AND l.preset = m.preset AND l.note = m.note";
        exec(c, "UPDATE mappings m SET (key_name, modifiers, key2_name, modifiers2, key3_name, modifiers3) = "
                + "(SELECT l.key_name, l.modifiers, l.key2_name, l.modifiers2, l.key3_name, l.modifiers3" + match + " LIMIT 1) "
                + "WHERE EXISTS (SELECT 1" + match + ")", name, name);
    }

    private static void exec(Connection c, String sql, String... params) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setString(i + 1, params[i]);
            ps.executeUpdate();
        }
    }

    private interface LayoutWork { void run(Connection c) throws SQLException; }

    private boolean layoutTransaction(LayoutWork work) {
        try (Connection c = conn()) {
            c.setAutoCommit(false);
            work.run(c);
            c.commit();
            return true;
        } catch (SQLException e) {
            LOG.error("[Musix] 키 프리셋 저장 실패: {}", e.getMessage());
            return false;
        }
    }

    public int mappingCount() {
        try (Connection c = conn(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM mappings")) {
            if (rs.next()) return rs.getInt(1);
        } catch (SQLException e) {}
        return 0;
    }

    public int mappingCountFor(String preset) {
        try (Connection c = conn();
             PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM mappings WHERE preset = ?")) {
            ps.setString(1, preset);
            try (ResultSet rs = ps.executeQuery()) { if (rs.next()) return rs.getInt(1); }
        } catch (SQLException e) {}
        return 0;
    }

    public record MappingRow(int slot, String note, String keyName, int modifiers,
                             String key2Name, int modifiers2,
                             String key3Name, int modifiers3) {}

    // === v5.10.0: MIDI 러닝 음량 바인딩 ===

    public List<MidiVolumeRow> getMidiVolumeBindings() {
        List<MidiVolumeRow> list = new ArrayList<>();
        try (Connection c = conn(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery(
                     "SELECT action, msg_type, channel, data1, direction FROM midi_volume ORDER BY action")) {
            while (rs.next())
                list.add(new MidiVolumeRow(rs.getInt(1), rs.getString(2), rs.getInt(3),
                        rs.getInt(4), rs.getInt(5)));
        } catch (SQLException e) {}
        return list;
    }

    public void upsertMidiVolume(MidiVolumeRow row) {
        try (Connection c = conn();
             PreparedStatement ps = c.prepareStatement(
                     "MERGE INTO midi_volume (action, msg_type, channel, data1, direction)"
                             + " KEY (action) VALUES (?, ?, ?, ?, ?)")) {
            ps.setInt(1, row.action());
            ps.setString(2, row.msgType());
            ps.setInt(3, row.channel());
            ps.setInt(4, row.data1());
            ps.setInt(5, row.direction());
            ps.executeUpdate();
        } catch (SQLException e) { LOG.error("[Musix] MIDI 음량 바인딩 저장 실패: {}", e.getMessage()); }
    }

    public void deleteMidiVolume(int action) {
        try (Connection c = conn();
             PreparedStatement ps = c.prepareStatement("DELETE FROM midi_volume WHERE action = ?")) {
            ps.setInt(1, action);
            ps.executeUpdate();
        } catch (SQLException e) {}
    }

    public record MidiVolumeRow(int action, String msgType, int channel, int data1, int direction) {}
}
