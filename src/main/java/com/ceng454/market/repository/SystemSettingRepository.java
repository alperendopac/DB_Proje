package com.ceng454.market.repository;

import com.ceng454.market.model.SystemSetting;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

@Repository
public class SystemSettingRepository {

    private final JdbcTemplate jdbcTemplate;

    public SystemSettingRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private static final RowMapper<SystemSetting> SETTING_ROW_MAPPER = (rs, rowNum) -> {
        SystemSetting s = new SystemSetting();
        s.setSettingKey(rs.getString("setting_key"));
        s.setSettingValue(rs.getString("setting_value"));
        s.setDescription(rs.getString("description"));
        int updatedBy = rs.getInt("updated_by");
        s.setUpdatedBy(rs.wasNull() ? null : updatedBy);
        s.setUpdatedByUsername(rs.getString("updated_by_username"));
        Timestamp updatedAt = rs.getTimestamp("updated_at");
        s.setUpdatedAt(updatedAt != null ? updatedAt.toLocalDateTime() : null);
        return s;
    };

    public List<SystemSetting> findAll() {
        String sql = "SELECT ss.setting_key, ss.setting_value, ss.description, ss.updated_by, " +
                     "u.username AS updated_by_username, ss.updated_at " +
                     "FROM system_settings ss " +
                     "LEFT JOIN users u ON u.user_id = ss.updated_by " +
                     "ORDER BY ss.setting_key ASC";
        return jdbcTemplate.query(sql, SETTING_ROW_MAPPER);
    }

    public Optional<String> findValueByKey(String key) {
        String sql = "SELECT setting_value FROM system_settings WHERE setting_key = ?";
        List<String> rows = jdbcTemplate.query(sql, (rs, rowNum) -> rs.getString("setting_value"), key);
        return rows.stream().findFirst();
    }

    public void upsert(String key, String value, String description, Integer updatedBy) {
        String sql = "INSERT INTO system_settings (setting_key, setting_value, description, updated_by, updated_at) " +
                     "VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP) " +
                     "ON CONFLICT (setting_key) DO UPDATE SET " +
                     "setting_value = EXCLUDED.setting_value, " +
                     "description = COALESCE(EXCLUDED.description, system_settings.description), " +
                     "updated_by = EXCLUDED.updated_by, " +
                     "updated_at = CURRENT_TIMESTAMP";
        jdbcTemplate.update(sql, key, value, description, updatedBy);
    }

    public void updateValue(String key, String value, Integer updatedBy) {
        String sql = "UPDATE system_settings SET setting_value = ?, updated_by = ?, updated_at = CURRENT_TIMESTAMP " +
                     "WHERE setting_key = ?";
        jdbcTemplate.update(sql, value, updatedBy, key);
    }
}
