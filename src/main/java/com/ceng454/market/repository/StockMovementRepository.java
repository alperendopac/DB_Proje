package com.ceng454.market.repository;

import com.ceng454.market.model.StockMovement;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

@Repository
public class StockMovementRepository {

    private final JdbcTemplate jdbcTemplate;

    public StockMovementRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private static final RowMapper<StockMovement> MOVEMENT_ROW_MAPPER = (rs, rowNum) -> {
        StockMovement m = new StockMovement();
        m.setMovementId(rs.getInt("movement_id"));
        m.setProductId(rs.getInt("product_id"));
        m.setProductName(rs.getString("product_name"));
        m.setProductSku(rs.getString("product_sku"));
        m.setUserId(rs.getInt("user_id"));
        m.setUsername(rs.getString("username"));
        m.setMovementType(rs.getString("movement_type"));
        m.setQuantity(rs.getInt("quantity"));
        m.setNote(rs.getString("note"));
        Timestamp createdAt = rs.getTimestamp("created_at");
        m.setCreatedAt(createdAt != null ? createdAt.toLocalDateTime() : null);
        return m;
    };

    public List<StockMovement> findRecent(int limit) {
        String sql = "SELECT sm.movement_id, sm.product_id, p.name AS product_name, p.sku AS product_sku, " +
                     "sm.user_id, u.username, sm.movement_type, sm.quantity, sm.note, sm.created_at " +
                     "FROM stock_movements sm " +
                     "INNER JOIN products p ON p.product_id = sm.product_id " +
                     "INNER JOIN users u    ON u.user_id = sm.user_id " +
                     "ORDER BY sm.created_at DESC, sm.movement_id DESC LIMIT ?";
        return jdbcTemplate.query(sql, MOVEMENT_ROW_MAPPER, limit);
    }

    public Optional<StockMovement> findById(int movementId) {
        String sql = "SELECT sm.movement_id, sm.product_id, p.name AS product_name, p.sku AS product_sku, " +
                     "sm.user_id, u.username, sm.movement_type, sm.quantity, sm.note, sm.created_at " +
                     "FROM stock_movements sm " +
                     "INNER JOIN products p ON p.product_id = sm.product_id " +
                     "INNER JOIN users u    ON u.user_id = sm.user_id " +
                     "WHERE sm.movement_id = ?";
        return jdbcTemplate.query(sql, MOVEMENT_ROW_MAPPER, movementId).stream().findFirst();
    }

    public int insert(int productId, int userId, String movementType, int quantity, String note) {
        String sql = "INSERT INTO stock_movements (product_id, user_id, movement_type, quantity, note) " +
                     "VALUES (?, ?, ?, ?, ?) RETURNING movement_id";
        Integer id = jdbcTemplate.queryForObject(sql, Integer.class, productId, userId, movementType, quantity, note);
        return id != null ? id : 0;
    }

    public void update(int movementId, int quantity, String note) {
        String sql = "UPDATE stock_movements SET quantity = ?, note = ? WHERE movement_id = ?";
        jdbcTemplate.update(sql, quantity, note, movementId);
    }

    public int deleteById(int movementId) {
        String sql = "DELETE FROM stock_movements WHERE movement_id = ?";
        return jdbcTemplate.update(sql, movementId);
    }
}
