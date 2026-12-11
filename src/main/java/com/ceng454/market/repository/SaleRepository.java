package com.ceng454.market.repository;

import com.ceng454.market.model.Sale;
import com.ceng454.market.model.SaleItem;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class SaleRepository {

    private final JdbcTemplate jdbcTemplate;

    public SaleRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private static final RowMapper<Sale> SALE_ROW_MAPPER = (rs, rowNum) -> {
        Sale s = new Sale();
        s.setSaleId(rs.getInt("sale_id"));
        s.setUserId(rs.getInt("user_id"));
        s.setUsername(rs.getString("username"));
        s.setCustomerName(rs.getString("customer_name"));
        s.setTotalAmount(rs.getBigDecimal("total_amount"));
        Timestamp saleDate = rs.getTimestamp("sale_date");
        s.setSaleDate(saleDate != null ? saleDate.toLocalDateTime() : null);
        return s;
    };

    private static final RowMapper<SaleItem> SALE_ITEM_ROW_MAPPER = (rs, rowNum) -> {
        SaleItem item = new SaleItem();
        item.setSaleItemId(rs.getInt("sale_item_id"));
        item.setSaleId(rs.getInt("sale_id"));
        item.setProductId(rs.getInt("product_id"));
        item.setProductName(rs.getString("product_name"));
        item.setProductSku(rs.getString("product_sku"));
        item.setQuantity(rs.getInt("quantity"));
        item.setUnitPrice(rs.getBigDecimal("unit_price"));
        item.setSubtotal(rs.getBigDecimal("subtotal"));
        return item;
    };

    public int insertSale(int userId, String customerName, BigDecimal totalAmount) {
        String sql = "INSERT INTO sales (user_id, customer_name, total_amount) VALUES (?, ?, ?) RETURNING sale_id";
        Integer id = jdbcTemplate.queryForObject(sql, Integer.class, userId, customerName, totalAmount);
        return id != null ? id : 0;
    }

    public void insertSaleItem(int saleId, int productId, int quantity, BigDecimal unitPrice, BigDecimal subtotal) {
        String sql = "INSERT INTO sale_items (sale_id, product_id, quantity, unit_price, subtotal) VALUES (?, ?, ?, ?, ?)";
        jdbcTemplate.update(sql, saleId, productId, quantity, unitPrice, subtotal);
    }

    public void updateCustomerName(int saleId, String customerName) {
        String sql = "UPDATE sales SET customer_name = ? WHERE sale_id = ?";
        jdbcTemplate.update(sql, customerName, saleId);
    }

    public int deleteSaleById(int saleId) {
        String sql = "DELETE FROM sales WHERE sale_id = ?";
        return jdbcTemplate.update(sql, saleId);
    }

    public List<Sale> findRecentSales(int limit) {
        String sql = "SELECT s.sale_id, s.user_id, u.username, s.customer_name, s.total_amount, s.sale_date " +
                     "FROM sales s " +
                     "INNER JOIN users u ON u.user_id = s.user_id " +
                     "ORDER BY s.sale_date DESC, s.sale_id DESC LIMIT ?";
        return jdbcTemplate.query(sql, SALE_ROW_MAPPER, limit);
    }

    public Optional<Sale> findByIdWithItems(int saleId) {
        String saleSql = "SELECT s.sale_id, s.user_id, u.username, s.customer_name, s.total_amount, s.sale_date " +
                         "FROM sales s INNER JOIN users u ON u.user_id = s.user_id WHERE s.sale_id = ?";
        Optional<Sale> saleOpt = jdbcTemplate.query(saleSql, SALE_ROW_MAPPER, saleId).stream().findFirst();
        if (saleOpt.isPresent()) {
            String itemsSql = "SELECT si.sale_item_id, si.sale_id, si.product_id, p.name AS product_name, " +
                              "p.sku AS product_sku, si.quantity, si.unit_price, si.subtotal " +
                              "FROM sale_items si " +
                              "INNER JOIN products p ON p.product_id = si.product_id " +
                              "WHERE si.sale_id = ? ORDER BY si.sale_item_id ASC";
            List<SaleItem> items = jdbcTemplate.query(itemsSql, SALE_ITEM_ROW_MAPPER, saleId);
            saleOpt.get().setItems(items);
        }
        return saleOpt;
    }

    public BigDecimal calculateTotalSalesRevenue() {
        BigDecimal total = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(total_amount), 0) FROM sales",
                BigDecimal.class
        );
        return total != null ? total : BigDecimal.ZERO;
    }

    public BigDecimal calculateTodaySalesRevenue() {
        BigDecimal total = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(total_amount), 0) FROM sales WHERE DATE(sale_date) = CURRENT_DATE",
                BigDecimal.class
        );
        return total != null ? total : BigDecimal.ZERO;
    }

    public int countTotalSales() {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM sales", Integer.class);
        return count != null ? count : 0;
    }

    public List<Map<String, Object>> findTopSellingProducts(int limit) {
        String sql = "SELECT p.product_id, p.sku, p.name, c.name AS category_name, " +
                     "SUM(si.quantity) AS total_units_sold, SUM(si.subtotal) AS total_revenue " +
                     "FROM sale_items si " +
                     "INNER JOIN products p ON p.product_id = si.product_id " +
                     "INNER JOIN categories c ON c.category_id = p.category_id " +
                     "GROUP BY p.product_id, p.sku, p.name, c.name " +
                     "ORDER BY total_units_sold DESC LIMIT ?";
        return jdbcTemplate.queryForList(sql, limit);
    }

    public List<Map<String, Object>> findDailySalesSummary(int limit) {
        String sql = "SELECT DATE(sale_date) AS sale_day, COUNT(*) AS sale_count, COALESCE(SUM(total_amount), 0) AS daily_total " +
                     "FROM sales " +
                     "GROUP BY DATE(sale_date) " +
                     "ORDER BY sale_day DESC LIMIT ?";
        return jdbcTemplate.queryForList(sql, limit);
    }

    public List<Map<String, Object>> findSalesByCategory() {
        String sql = "SELECT c.name AS category_name, COALESCE(SUM(si.quantity), 0) AS units_sold, " +
                     "COALESCE(SUM(si.subtotal), 0) AS revenue " +
                     "FROM categories c " +
                     "LEFT JOIN products p ON p.category_id = c.category_id " +
                     "LEFT JOIN sale_items si ON si.product_id = p.product_id " +
                     "GROUP BY c.category_id, c.name " +
                     "ORDER BY revenue DESC";
        return jdbcTemplate.queryForList(sql);
    }
}
