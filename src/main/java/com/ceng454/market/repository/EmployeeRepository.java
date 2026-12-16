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
        e.setEmployeeId(rs.getInt("employee_id"));
        e.setFirstName(rs.getString("first_name"));
        e.setLastName(rs.getString("last_name"));
        e.setJobTitle(rs.getString("job_title"));
        e.setAge(rs.getInt("age"));
        e.setSalary(rs.getBigDecimal("salary"));
        Timestamp createdAt = rs.getTimestamp("created_at");
        e.setCreatedAt(createdAt != null ? createdAt.toLocalDateTime() : null);
        return e;
    };

    public List<Employee> search(String keyword, String jobTitle) {
        StringBuilder sql = new StringBuilder(
                "SELECT employee_id, first_name, last_name, job_title, age, salary, created_at FROM employees WHERE 1=1 "
        );
        List<Object> params = new ArrayList<>();

        if (keyword != null && !keyword.isBlank()) {
            sql.append("AND (LOWER(first_name) LIKE LOWER(?) OR LOWER(last_name) LIKE LOWER(?) OR LOWER(job_title) LIKE LOWER(?)) ");
            String pattern = "%" + keyword.trim() + "%";
            params.add(pattern);
            params.add(pattern);
            params.add(pattern);
        }
        if (jobTitle != null && !jobTitle.isBlank()) {
            sql.append("AND job_title = ? ");
            params.add(jobTitle.trim());
        }
        sql.append("ORDER BY employee_id ASC");
        return jdbcTemplate.query(sql.toString(), EMPLOYEE_ROW_MAPPER, params.toArray());
    }

    public List<String> findDistinctJobTitles() {
        String sql = "SELECT DISTINCT job_title FROM employees ORDER BY job_title ASC";
        return jdbcTemplate.queryForList(sql, String.class);
    }

    public Optional<Employee> findById(int employeeId) {
        String sql = "SELECT employee_id, first_name, last_name, job_title, age, salary, created_at " +
                     "FROM employees WHERE employee_id = ?";
        return jdbcTemplate.query(sql, EMPLOYEE_ROW_MAPPER, employeeId).stream().findFirst();
    }

    public int countAll() {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM employees", Integer.class);
        return count != null ? count : 0;
    }

    public BigDecimal calculateTotalSalary() {
        BigDecimal total = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(salary), 0) FROM employees",
                BigDecimal.class
        );
        return total != null ? total : BigDecimal.ZERO;
    }

    public BigDecimal calculateAverageSalary() {
        BigDecimal avg = jdbcTemplate.queryForObject(
                "SELECT COALESCE(ROUND(AVG(salary), 2), 0) FROM employees",
                BigDecimal.class
        );
        return avg != null ? avg : BigDecimal.ZERO;
    }

    public BigDecimal calculateAverageAge() {
        BigDecimal avg = jdbcTemplate.queryForObject(
                "SELECT COALESCE(ROUND(AVG(age), 1), 0) FROM employees",
                BigDecimal.class
        );
        return avg != null ? avg : BigDecimal.ZERO;
    }

    public int insert(Employee employee) {
        String sql = "INSERT INTO employees (first_name, last_name, job_title, age, salary) " +
                     "VALUES (?, ?, ?, ?, ?) RETURNING employee_id";
        Integer id = jdbcTemplate.queryForObject(
                sql,
                Integer.class,
                employee.getFirstName(),
                employee.getLastName(),
                employee.getJobTitle(),
                employee.getAge(),
                employee.getSalary()
        );
        return id != null ? id : 0;
    }

    public void update(Employee employee) {
        String sql = "UPDATE employees SET first_name = ?, last_name = ?, job_title = ?, age = ?, salary = ? " +
                     "WHERE employee_id = ?";
        jdbcTemplate.update(
                sql,
                employee.getFirstName(),
                employee.getLastName(),
                employee.getJobTitle(),
                employee.getAge(),
                employee.getSalary(),
                employee.getEmployeeId()
        );
    }

    public int deleteById(int employeeId) {
        String sql = "DELETE FROM employees WHERE employee_id = ?";
        return jdbcTemplate.update(sql, employeeId);
    }
}
