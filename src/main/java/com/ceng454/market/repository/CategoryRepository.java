package com.ceng454.market.repository;

import com.ceng454.market.model.Category;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

@Repository
public class CategoryRepository {

    private final JdbcTemplate jdbcTemplate;

    public CategoryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private static final RowMapper<Category> CATEGORY_ROW_MAPPER = (rs, rowNum) -> {
        Category c = new Category();
        c.setCategoryId(rs.getInt("category_id"));
        c.setName(rs.getString("name"));
        c.setDescription(rs.getString("description"));
        Timestamp createdAt = rs.getTimestamp("created_at");
        c.setCreatedAt(createdAt != null ? createdAt.toLocalDateTime() : null);
        c.setProductCount(rs.getInt("product_count"));
        return c;
    };

    public List<Category> findAllWithProductCount() {
        String sql = "SELECT c.category_id, c.name, c.description, c.created_at, COUNT(p.product_id) AS product_count " +
                     "FROM categories c " +
                     "LEFT JOIN products p ON p.category_id = c.category_id " +
                     "GROUP BY c.category_id, c.name, c.description, c.created_at " +
                     "ORDER BY c.name ASC";
        return jdbcTemplate.query(sql, CATEGORY_ROW_MAPPER);
    }

    public Optional<Category> findById(int categoryId) {
        String sql = "SELECT c.category_id, c.name, c.description, c.created_at, COUNT(p.product_id) AS product_count " +
                     "FROM categories c " +
                     "LEFT JOIN products p ON p.category_id = c.category_id " +
                     "WHERE c.category_id = ? " +
                     "GROUP BY c.category_id, c.name, c.description, c.created_at";
        return jdbcTemplate.query(sql, CATEGORY_ROW_MAPPER, categoryId).stream().findFirst();
    }

    public int countAll() {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM categories", Integer.class);
        return count != null ? count : 0;
    }

    public int insert(String name, String description) {
        String sql = "INSERT INTO categories (name, description) VALUES (?, ?) RETURNING category_id";
        Integer id = jdbcTemplate.queryForObject(sql, Integer.class, name, description);
        return id != null ? id : 0;
    }

    public void update(int categoryId, String name, String description) {
        String sql = "UPDATE categories SET name = ?, description = ? WHERE category_id = ?";
        jdbcTemplate.update(sql, name, description, categoryId);
    }

    public int deleteById(int categoryId) {
        String sql = "DELETE FROM categories WHERE category_id = ?";
        return jdbcTemplate.update(sql, categoryId);
    }
}
