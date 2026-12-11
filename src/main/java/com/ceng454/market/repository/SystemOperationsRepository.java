package com.ceng454.market.repository;

import com.ceng454.market.model.TableStat;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

@Repository
public class SystemOperationsRepository {

    private static final Pattern SAFE_IDENTIFIER = Pattern.compile("^[a-z_][a-z0-9_]{0,62}$");

    private final JdbcTemplate jdbcTemplate;

    public SystemOperationsRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Dynamically queries PostgreSQL's information_schema.tables for all real
     * BASE TABLEs in the public schema and counts live rows in each table.
     */
    public List<TableStat> getTableRowCounts() {
        List<String> tableNames = jdbcTemplate.queryForList(
                "SELECT table_name FROM information_schema.tables " +
                "WHERE table_schema = 'public' AND table_type = 'BASE TABLE' " +
                "ORDER BY table_name ASC",
                String.class
        );
        List<TableStat> stats = new ArrayList<>();
        for (String tableName : tableNames) {
            if (tableName != null && SAFE_IDENTIFIER.matcher(tableName).matches()) {
                Long count = jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM \"" + tableName + "\"",
                        Long.class
                );
                stats.add(new TableStat(tableName, count != null ? count : 0L));
            }
        }
        return stats;
    }

    public String getPostgreSqlVersion() {
        return jdbcTemplate.queryForObject("SELECT version()", String.class);
    }

    public String getDatabaseSizePretty() {
        return jdbcTemplate.queryForObject("SELECT pg_size_pretty(pg_database_size(current_database()))", String.class);
    }

    public int applyGlobalLowStockThresholdToAllProducts(int threshold) {
        String sql = "UPDATE products SET min_stock_level = ?, updated_at = CURRENT_TIMESTAMP";
        return jdbcTemplate.update(sql, threshold);
    }
}
