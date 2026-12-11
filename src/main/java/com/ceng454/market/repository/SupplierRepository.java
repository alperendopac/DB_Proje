package com.ceng454.market.repository;

import com.ceng454.market.model.Supplier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

@Repository
public class SupplierRepository {

    private final JdbcTemplate jdbcTemplate;

    public SupplierRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private static final RowMapper<Supplier> SUPPLIER_ROW_MAPPER = (rs, rowNum) -> {
        Supplier s = new Supplier();
        s.setSupplierId(rs.getInt("supplier_id"));
        s.setName(rs.getString("name"));
        s.setContactPerson(rs.getString("contact_person"));
        s.setPhone(rs.getString("phone"));
        s.setEmail(rs.getString("email"));
        s.setAddress(rs.getString("address"));
        Timestamp createdAt = rs.getTimestamp("created_at");
        s.setCreatedAt(createdAt != null ? createdAt.toLocalDateTime() : null);
        s.setProductCount(rs.getInt("product_count"));
        return s;
    };

    public List<Supplier> findAllWithProductCount() {
        String sql = "SELECT s.supplier_id, s.name, s.contact_person, s.phone, s.email, s.address, s.created_at, " +
                     "COUNT(p.product_id) AS product_count " +
                     "FROM suppliers s " +
                     "LEFT JOIN products p ON p.supplier_id = s.supplier_id " +
                     "GROUP BY s.supplier_id, s.name, s.contact_person, s.phone, s.email, s.address, s.created_at " +
                     "ORDER BY s.name ASC";
        return jdbcTemplate.query(sql, SUPPLIER_ROW_MAPPER);
    }

    public List<Supplier> searchPagedWithProductCount(String keyword, int page, int size) {
        if (keyword == null || keyword.isBlank()) {
            String sql = "SELECT s.supplier_id, s.name, s.contact_person, s.phone, s.email, s.address, s.created_at, " +
                         "COUNT(p.product_id) AS product_count " +
                         "FROM suppliers s " +
                         "LEFT JOIN products p ON p.supplier_id = s.supplier_id " +
                         "GROUP BY s.supplier_id, s.name, s.contact_person, s.phone, s.email, s.address, s.created_at " +
                         "ORDER BY s.name ASC LIMIT ? OFFSET ?";
            return jdbcTemplate.query(sql, SUPPLIER_ROW_MAPPER, size, page * size);
        }
        String pattern = "%" + keyword.trim() + "%";
        String sql = "SELECT s.supplier_id, s.name, s.contact_person, s.phone, s.email, s.address, s.created_at, " +
                     "COUNT(p.product_id) AS product_count " +
                     "FROM suppliers s " +
                     "LEFT JOIN products p ON p.supplier_id = s.supplier_id " +
                     "WHERE LOWER(s.name) LIKE LOWER(?) OR LOWER(COALESCE(s.contact_person, '')) LIKE LOWER(?) " +
                     "GROUP BY s.supplier_id, s.name, s.contact_person, s.phone, s.email, s.address, s.created_at " +
                     "ORDER BY s.name ASC LIMIT ? OFFSET ?";
        return jdbcTemplate.query(sql, SUPPLIER_ROW_MAPPER, pattern, pattern, size, page * size);
    }

    public int countSearch(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return countAll();
        }
        String pattern = "%" + keyword.trim() + "%";
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM suppliers WHERE LOWER(name) LIKE LOWER(?) OR LOWER(COALESCE(contact_person, '')) LIKE LOWER(?)",
                Integer.class,
                pattern,
                pattern
        );
        return count != null ? count : 0;
    }

    public Optional<Supplier> findById(int supplierId) {
        String sql = "SELECT s.supplier_id, s.name, s.contact_person, s.phone, s.email, s.address, s.created_at, " +
                     "COUNT(p.product_id) AS product_count " +
                     "FROM suppliers s " +
                     "LEFT JOIN products p ON p.supplier_id = s.supplier_id " +
                     "WHERE s.supplier_id = ? " +
                     "GROUP BY s.supplier_id, s.name, s.contact_person, s.phone, s.email, s.address, s.created_at";
        return jdbcTemplate.query(sql, SUPPLIER_ROW_MAPPER, supplierId).stream().findFirst();
    }

    public int countAll() {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM suppliers", Integer.class);
        return count != null ? count : 0;
    }

    public int insert(Supplier supplier) {
        String sql = "INSERT INTO suppliers (name, contact_person, phone, email, address) " +
                     "VALUES (?, ?, ?, ?, ?) RETURNING supplier_id";
        Integer id = jdbcTemplate.queryForObject(
                sql,
                Integer.class,
                supplier.getName(),
                supplier.getContactPerson(),
                supplier.getPhone(),
                supplier.getEmail(),
                supplier.getAddress()
        );
        return id != null ? id : 0;
    }

    public void update(Supplier supplier) {
        String sql = "UPDATE suppliers SET name = ?, contact_person = ?, phone = ?, email = ?, address = ? " +
                     "WHERE supplier_id = ?";
        jdbcTemplate.update(
                sql,
                supplier.getName(),
                supplier.getContactPerson(),
                supplier.getPhone(),
                supplier.getEmail(),
                supplier.getAddress(),
                supplier.getSupplierId()
        );
    }

    public int deleteById(int supplierId) {
        String sql = "DELETE FROM suppliers WHERE supplier_id = ?";
        return jdbcTemplate.update(sql, supplierId);
    }
}
