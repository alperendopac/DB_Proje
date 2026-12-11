package com.ceng454.market.repository;

import com.ceng454.market.model.User;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

@Repository
public class UserRepository {

    private final JdbcTemplate jdbcTemplate;

    public UserRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private static final RowMapper<User> USER_ROW_MAPPER = (rs, rowNum) -> {
        User u = new User();
        u.setUserId(rs.getInt("user_id"));
        u.setUsername(rs.getString("username"));
        u.setFullName(rs.getString("full_name"));
        u.setEmail(rs.getString("email"));
        u.setPasswordHash(rs.getString("password_hash"));
        u.setRole(rs.getString("role"));
        u.setActive(rs.getBoolean("is_active"));
        Timestamp createdAt = rs.getTimestamp("created_at");
        u.setCreatedAt(createdAt != null ? createdAt.toLocalDateTime() : null);
        Timestamp lastLogin = rs.getTimestamp("last_login_at");
        u.setLastLoginAt(lastLogin != null ? lastLogin.toLocalDateTime() : null);
        return u;
    };

    public Optional<User> findByUsername(String username) {
        String sql = "SELECT user_id, username, full_name, email, password_hash, role, is_active, created_at, last_login_at " +
                     "FROM users WHERE username = ?";
        List<User> results = jdbcTemplate.query(sql, USER_ROW_MAPPER, username);
        return results.stream().findFirst();
    }

    public Optional<User> findById(int userId) {
        String sql = "SELECT user_id, username, full_name, email, password_hash, role, is_active, created_at, last_login_at " +
                     "FROM users WHERE user_id = ?";
        List<User> results = jdbcTemplate.query(sql, USER_ROW_MAPPER, userId);
        return results.stream().findFirst();
    }

    public List<User> findAll() {
        String sql = "SELECT user_id, username, full_name, email, password_hash, role, is_active, created_at, last_login_at " +
                     "FROM users ORDER BY user_id ASC";
        return jdbcTemplate.query(sql, USER_ROW_MAPPER);
    }

    public int countAll() {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users", Integer.class);
        return count != null ? count : 0;
    }

    public int countActiveAdmins() {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE role = 'ADMIN' AND is_active = TRUE",
                Integer.class
        );
        return count != null ? count : 0;
    }

    public int insert(User user) {
        String sql = "INSERT INTO users (username, full_name, email, password_hash, role, is_active) " +
                     "VALUES (?, ?, ?, ?, ?, ?) RETURNING user_id";
        Integer id = jdbcTemplate.queryForObject(
                sql,
                Integer.class,
                user.getUsername(),
                user.getFullName(),
                user.getEmail(),
                user.getPasswordHash(),
                user.getRole(),
                user.isActive()
        );
        return id != null ? id : 0;
    }

    public void updateUserDetails(int userId, String fullName, String email, String role, boolean active) {
        String sql = "UPDATE users SET full_name = ?, email = ?, role = ?, is_active = ? WHERE user_id = ?";
        jdbcTemplate.update(sql, fullName, email, role, active, userId);
    }

    public void updateRole(int userId, String role) {
        String sql = "UPDATE users SET role = ? WHERE user_id = ?";
        jdbcTemplate.update(sql, role, userId);
    }

    public void updateActiveStatus(int userId, boolean active) {
        String sql = "UPDATE users SET is_active = ? WHERE user_id = ?";
        jdbcTemplate.update(sql, active, userId);
    }

    public void updatePassword(int userId, String passwordHash) {
        String sql = "UPDATE users SET password_hash = ? WHERE user_id = ?";
        jdbcTemplate.update(sql, passwordHash, userId);
    }

    public void updateLastLogin(String username) {
        String sql = "UPDATE users SET last_login_at = CURRENT_TIMESTAMP WHERE username = ?";
        jdbcTemplate.update(sql, username);
    }

    public int deleteById(int userId) {
        String sql = "DELETE FROM users WHERE user_id = ?";
        return jdbcTemplate.update(sql, userId);
    }
}
