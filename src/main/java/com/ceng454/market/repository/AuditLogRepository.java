package com.ceng454.market.repository;

import com.ceng454.market.model.AuditLog;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

@Repository
public class AuditLogRepository {

    private final JdbcTemplate jdbcTemplate;

    public AuditLogRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private static final RowMapper<AuditLog> AUDIT_ROW_MAPPER = (rs, rowNum) -> {
        AuditLog log = new AuditLog();
        log.setLogId(rs.getInt("log_id"));
        int uid = rs.getInt("user_id");
        log.setUserId(rs.wasNull() ? null : uid);
        log.setUsername(rs.getString("username"));
        log.setActionType(rs.getString("action_type"));
        log.setTargetEntity(rs.getString("target_entity"));
        log.setTargetId(rs.getString("target_id"));
        log.setDetails(rs.getString("details"));
        Timestamp createdAt = rs.getTimestamp("created_at");
        log.setCreatedAt(createdAt != null ? createdAt.toLocalDateTime() : null);
        return log;
    };

    public void insert(Integer userId, String username, String actionType, String targetEntity, String targetId, String details) {
        String sql = "INSERT INTO audit_logs (user_id, username, action_type, target_entity, target_id, details) " +
                     "VALUES (?, ?, ?, ?, ?, ?)";
        jdbcTemplate.update(sql, userId, username, actionType, targetEntity, targetId, details);
    }

    public List<AuditLog> search(String actionType, String username, int limit) {
        StringBuilder sql = new StringBuilder(
                "SELECT log_id, user_id, username, action_type, target_entity, target_id, details, created_at " +
                "FROM audit_logs WHERE 1=1 "
        );
        List<Object> params = new ArrayList<>();

        if (actionType != null && !actionType.isBlank()) {
            sql.append("AND action_type = ? ");
            params.add(actionType.trim());
        }
        if (username != null && !username.isBlank()) {
            sql.append("AND LOWER(username) LIKE LOWER(?) ");
            params.add("%" + username.trim() + "%");
        }
        sql.append("ORDER BY created_at DESC, log_id DESC LIMIT ?");
        params.add(limit);

        return jdbcTemplate.query(sql.toString(), AUDIT_ROW_MAPPER, params.toArray());
    }

    public List<String> findDistinctActionTypes() {
        String sql = "SELECT DISTINCT action_type FROM audit_logs ORDER BY action_type ASC";
        return jdbcTemplate.query(sql, (rs, rowNum) -> rs.getString("action_type"));
    }

    public int purgeOlderThanDays(int days) {
        String sql = "DELETE FROM audit_logs WHERE created_at < CURRENT_TIMESTAMP - (? * INTERVAL '1 day')";
        return jdbcTemplate.update(sql, days);
    }
}
