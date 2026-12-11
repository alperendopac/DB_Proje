package com.ceng454.market.repository;

import com.ceng454.market.model.Product;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository
public class ProductRepository {

    private final JdbcTemplate jdbcTemplate;

    public ProductRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private static final RowMapper<Product> PRODUCT_ROW_MAPPER = (rs, rowNum) -> {
        Product p = new Product();
        p.setProductId(rs.getInt("product_id"));
        p.setSku(rs.getString("sku"));
        p.setName(rs.getString("name"));
        p.setCategoryId(rs.getInt("category_id"));
        p.setCategoryName(rs.getString("category_name"));
        p.setSupplierId(rs.getInt("supplier_id"));
        p.setSupplierName(rs.getString("supplier_name"));
        p.setUnitPrice(rs.getBigDecimal("unit_price"));
        p.setStockQuantity(rs.getInt("stock_quantity"));
        p.setMinStockLevel(rs.getInt("min_stock_level"));
        p.setActive(rs.getBoolean("is_active"));
        Timestamp createdAt = rs.getTimestamp("created_at");
        p.setCreatedAt(createdAt != null ? createdAt.toLocalDateTime() : null);
        Timestamp updatedAt = rs.getTimestamp("updated_at");
        p.setUpdatedAt(updatedAt != null ? updatedAt.toLocalDateTime() : null);
        return p;
    };

    private static final String BASE_SELECT =
            "SELECT p.product_id, p.sku, p.name, p.category_id, c.name AS category_name, " +
            "p.supplier_id, s.name AS supplier_name, p.unit_price, p.stock_quantity, " +
            "p.min_stock_level, p.is_active, p.created_at, p.updated_at " +
            "FROM products p " +
            "INNER JOIN categories c ON c.category_id = p.category_id " +
            "INNER JOIN suppliers s  ON s.supplier_id = p.supplier_id ";

    public List<Product> search(String keyword, Integer categoryId, boolean lowStockOnly) {
        return searchPaged(keyword, categoryId, lowStockOnly, 0, 100);
    }

    public List<Product> searchPaged(String keyword, Integer categoryId, boolean lowStockOnly, int page, int size) {
        StringBuilder sql = new StringBuilder(BASE_SELECT + "WHERE 1=1 ");
        List<Object> params = new ArrayList<>();
        appendSearchFilters(sql, params, keyword, categoryId, lowStockOnly);
        sql.append("ORDER BY p.product_id ASC LIMIT ? OFFSET ?");
        params.add(size);
        params.add(page * size);
        return jdbcTemplate.query(sql.toString(), PRODUCT_ROW_MAPPER, params.toArray());
    }

    public int countSearch(String keyword, Integer categoryId, boolean lowStockOnly) {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM products p WHERE 1=1 ");
        List<Object> params = new ArrayList<>();
        appendSearchFilters(sql, params, keyword, categoryId, lowStockOnly);
        Integer count = jdbcTemplate.queryForObject(sql.toString(), Integer.class, params.toArray());
        return count != null ? count : 0;
    }

    private void appendSearchFilters(StringBuilder sql, List<Object> params,
                                     String keyword, Integer categoryId, boolean lowStockOnly) {
        if (keyword != null && !keyword.isBlank()) {
            sql.append("AND (LOWER(p.name) LIKE LOWER(?) OR LOWER(p.sku) LIKE LOWER(?)) ");
            String pattern = "%" + keyword.trim() + "%";
            params.add(pattern);
            params.add(pattern);
        }
        if (categoryId != null && categoryId > 0) {
            sql.append("AND p.category_id = ? ");
            params.add(categoryId);
        }
        if (lowStockOnly) {
            sql.append("AND p.stock_quantity <= p.min_stock_level AND p.is_active = TRUE ");
        }
    }

    public List<Product> findAllActive() {
        String sql = BASE_SELECT + "WHERE p.is_active = TRUE ORDER BY p.name ASC LIMIT 100";
        return jdbcTemplate.query(sql, PRODUCT_ROW_MAPPER);
    }

    public List<Product> findActiveForPicker(String keyword, int limit) {
        if (keyword == null || keyword.isBlank()) {
            String sql = BASE_SELECT + "WHERE p.is_active = TRUE ORDER BY p.name ASC LIMIT ?";
            return jdbcTemplate.query(sql, PRODUCT_ROW_MAPPER, limit);
        }
        String pattern = "%" + keyword.trim() + "%";
        String sql = BASE_SELECT +
                     "WHERE p.is_active = TRUE AND (LOWER(p.name) LIKE LOWER(?) OR LOWER(p.sku) LIKE LOWER(?)) " +
                     "ORDER BY p.name ASC LIMIT ?";
        return jdbcTemplate.query(sql, PRODUCT_ROW_MAPPER, pattern, pattern, limit);
    }

    public List<Product> findLowStockProducts() {
        return findLowStockProducts(50);
    }

    public List<Product> findLowStockProducts(int limit) {
        String sql = BASE_SELECT +
                     "WHERE p.stock_quantity <= p.min_stock_level AND p.is_active = TRUE " +
                     "ORDER BY (p.stock_quantity - p.min_stock_level) ASC, p.name ASC LIMIT ?";
        return jdbcTemplate.query(sql, PRODUCT_ROW_MAPPER, limit);
    }

    public Optional<Product> findById(int productId) {
        String sql = BASE_SELECT + "WHERE p.product_id = ?";
        return jdbcTemplate.query(sql, PRODUCT_ROW_MAPPER, productId).stream().findFirst();
    }

    public int countAll() {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM products", Integer.class);
        return count != null ? count : 0;
    }

    public int countLowStock() {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM products WHERE stock_quantity <= min_stock_level AND is_active = TRUE",
                Integer.class
        );
        return count != null ? count : 0;
    }

    public BigDecimal calculateTotalInventoryValue() {
        BigDecimal total = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(unit_price * stock_quantity), 0) FROM products WHERE is_active = TRUE",
                BigDecimal.class
        );
        return total != null ? total : BigDecimal.ZERO;
    }

    public int insert(Product product) {
        String sql = "INSERT INTO products (sku, name, category_id, supplier_id, unit_price, stock_quantity, min_stock_level, is_active) " +
                     "VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING product_id";
        Integer id = jdbcTemplate.queryForObject(
                sql,
                Integer.class,
                product.getSku(),
                product.getName(),
                product.getCategoryId(),
                product.getSupplierId(),
                product.getUnitPrice(),
                product.getStockQuantity(),
                product.getMinStockLevel(),
                product.isActive()
        );
        return id != null ? id : 0;
    }

    public void update(Product product) {
        String sql = "UPDATE products SET sku = ?, name = ?, category_id = ?, supplier_id = ?, " +
                     "unit_price = ?, min_stock_level = ?, is_active = ?, updated_at = CURRENT_TIMESTAMP " +
                     "WHERE product_id = ?";
        jdbcTemplate.update(
                sql,
                product.getSku(),
                product.getName(),
                product.getCategoryId(),
                product.getSupplierId(),
                product.getUnitPrice(),
                product.getMinStockLevel(),
                product.isActive(),
                product.getProductId()
        );
    }

    public void addStock(int productId, int quantity) {
        String sql = "UPDATE products SET stock_quantity = stock_quantity + ?, updated_at = CURRENT_TIMESTAMP " +
                     "WHERE product_id = ?";
        jdbcTemplate.update(sql, quantity, productId);
    }

    /**
     * Atomically decrements stock only when sufficient quantity exists.
     * Prevents sales that exceed available stock at the SQL level as well.
     */
    public boolean deductStockIfSufficient(int productId, int quantity) {
        String sql = "UPDATE products SET stock_quantity = stock_quantity - ?, updated_at = CURRENT_TIMESTAMP " +
                     "WHERE product_id = ? AND stock_quantity >= ?";
        int updatedRows = jdbcTemplate.update(sql, quantity, productId, quantity);
        return updatedRows > 0;
    }

    public void setExactStock(int productId, int newQuantity) {
        String sql = "UPDATE products SET stock_quantity = ?, updated_at = CURRENT_TIMESTAMP WHERE product_id = ?";
        jdbcTemplate.update(sql, newQuantity, productId);
    }

    public int deleteById(int productId) {
        String sql = "DELETE FROM products WHERE product_id = ?";
        return jdbcTemplate.update(sql, productId);
    }
}
