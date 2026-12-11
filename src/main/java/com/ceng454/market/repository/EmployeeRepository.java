package com.ceng454.market.repository;

import com.ceng454.market.model.Employee;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository
public class EmployeeRepository {

    private final JdbcTemplate jdbcTemplate;

    public EmployeeRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private static final RowMapper<Employee> EMPLOYEE_ROW_MAPPER = (rs, rowNum) -> {
        Employee e = new Employee();
        e.setCalisanId(rs.getInt("calisan_id"));
        e.setIsim(rs.getString("isim"));
        e.setSoyisim(rs.getString("soyisim"));
        e.setGorev(rs.getString("gorev"));
        e.setYas(rs.getInt("yas"));
        e.setMaas(rs.getBigDecimal("maas"));
        Timestamp createdAt = rs.getTimestamp("created_at");
        e.setCreatedAt(createdAt != null ? createdAt.toLocalDateTime() : null);
        return e;
    };

    public List<Employee> search(String keyword, String gorev) {
        StringBuilder sql = new StringBuilder(
                "SELECT calisan_id, isim, soyisim, gorev, yas, maas, created_at FROM calisanlar WHERE 1=1 "
        );
        List<Object> params = new ArrayList<>();

        if (keyword != null && !keyword.isBlank()) {
            sql.append("AND (LOWER(isim) LIKE LOWER(?) OR LOWER(soyisim) LIKE LOWER(?) OR LOWER(gorev) LIKE LOWER(?)) ");
            String pattern = "%" + keyword.trim() + "%";
            params.add(pattern);
            params.add(pattern);
            params.add(pattern);
        }
        if (gorev != null && !gorev.isBlank()) {
            sql.append("AND gorev = ? ");
            params.add(gorev.trim());
        }
        sql.append("ORDER BY calisan_id ASC");
        return jdbcTemplate.query(sql.toString(), EMPLOYEE_ROW_MAPPER, params.toArray());
    }

    public List<String> findDistinctGorevler() {
        String sql = "SELECT DISTINCT gorev FROM calisanlar ORDER BY gorev ASC";
        return jdbcTemplate.queryForList(sql, String.class);
    }

    public Optional<Employee> findById(int calisanId) {
        String sql = "SELECT calisan_id, isim, soyisim, gorev, yas, maas, created_at " +
                     "FROM calisanlar WHERE calisan_id = ?";
        return jdbcTemplate.query(sql, EMPLOYEE_ROW_MAPPER, calisanId).stream().findFirst();
    }

    public int countAll() {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM calisanlar", Integer.class);
        return count != null ? count : 0;
    }

    public BigDecimal calculateTotalSalary() {
        BigDecimal total = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(maas), 0) FROM calisanlar",
                BigDecimal.class
        );
        return total != null ? total : BigDecimal.ZERO;
    }

    public BigDecimal calculateAverageSalary() {
        BigDecimal avg = jdbcTemplate.queryForObject(
                "SELECT COALESCE(ROUND(AVG(maas), 2), 0) FROM calisanlar",
                BigDecimal.class
        );
        return avg != null ? avg : BigDecimal.ZERO;
    }

    public BigDecimal calculateAverageAge() {
        BigDecimal avg = jdbcTemplate.queryForObject(
                "SELECT COALESCE(ROUND(AVG(yas), 1), 0) FROM calisanlar",
                BigDecimal.class
        );
        return avg != null ? avg : BigDecimal.ZERO;
    }

    public int insert(Employee employee) {
        String sql = "INSERT INTO calisanlar (isim, soyisim, gorev, yas, maas) " +
                     "VALUES (?, ?, ?, ?, ?) RETURNING calisan_id";
        Integer id = jdbcTemplate.queryForObject(
                sql,
                Integer.class,
                employee.getIsim(),
                employee.getSoyisim(),
                employee.getGorev(),
                employee.getYas(),
                employee.getMaas()
        );
        return id != null ? id : 0;
    }

    public void update(Employee employee) {
        String sql = "UPDATE calisanlar SET isim = ?, soyisim = ?, gorev = ?, yas = ?, maas = ? " +
                     "WHERE calisan_id = ?";
        jdbcTemplate.update(
                sql,
                employee.getIsim(),
                employee.getSoyisim(),
                employee.getGorev(),
                employee.getYas(),
                employee.getMaas(),
                employee.getCalisanId()
        );
    }

    public int deleteById(int calisanId) {
        String sql = "DELETE FROM calisanlar WHERE calisan_id = ?";
        return jdbcTemplate.update(sql, calisanId);
    }
}
