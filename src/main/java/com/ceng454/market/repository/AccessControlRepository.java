package com.ceng454.market.repository;

import com.ceng454.market.model.DatabaseTableInfo;
import com.ceng454.market.model.RoleInfo;
import com.ceng454.market.model.RoleTableGrant;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Manual SQL DCL & Data Dictionary repository implementing CENG454
 * "Controlling User Access" concepts:
 *   - Live discovery of real PostgreSQL tables via information_schema.tables & information_schema.columns
 *   - CREATE ROLE / DROP ROLE
 *   - GRANT / REVOKE object privileges on real tables (SELECT, INSERT, UPDATE, DELETE)
 *   - System privileges vs Object privileges
 *   - PostgreSQL Data Dictionary inspection (information_schema.role_table_grants & pg_roles)
 */
@Repository
public class AccessControlRepository {

    public static final List<String> OBJECT_PRIVILEGES = List.of(
            "SELECT",
            "INSERT",
            "UPDATE",
            "DELETE"
    );

    public static final List<String> SYSTEM_PRIVILEGES = List.of(
            "CREATE_SESSION",
            "VIEW_DASHBOARD",
            "VIEW_REPORTS",
            "MANAGE_USERS",
            "MANAGE_ROLES",
            "SYSTEM_OPERATIONS"
    );

    /**
     * Internal RBAC metadata tables that hold role/privilege definitions themselves;
     * displayed in the live PostgreSQL table list, but protected from non-admin GRANT/REVOKE edits.
     */
    public static final Set<String> INTERNAL_RBAC_TABLES = Set.of(
            "roles",
            "role_table_privileges",
            "role_system_privileges"
    );

    private static final Map<String, String> TABLE_APP_ROUTES = Map.of(
            "employees", "/employees",
            "products", "/products",
            "stock_movements", "/stock",
            "categories", "/categories",
            "suppliers", "/suppliers",
            "sales", "/sales",
            "users", "/admin/users",
            "audit_logs", "/admin/audit-logs",
            "system_settings", "/admin/operations"
    );

    private static final Pattern SAFE_PG_ROLE = Pattern.compile("^role_[a-z][a-z0-9_]{0,49}$");
    private static final Pattern SAFE_SQL_IDENTIFIER = Pattern.compile("^[a-z_][a-z0-9_]{0,62}$");

    private final JdbcTemplate jdbcTemplate;

    public AccessControlRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private static final RowMapper<RoleInfo> ROLE_ROW_MAPPER = (rs, rowNum) -> {
        RoleInfo r = new RoleInfo();
        r.setRoleCode(rs.getString("role_code"));
        r.setDisplayName(rs.getString("display_name"));
        r.setPgRoleName(rs.getString("pg_role_name"));
        r.setDescription(rs.getString("description"));
        r.setSystem(rs.getBoolean("is_system"));
        r.setUserCount(rs.getInt("user_count"));
        Timestamp createdAt = rs.getTimestamp("created_at");
        r.setCreatedAt(createdAt != null ? createdAt.toLocalDateTime() : null);
        return r;
    };

    // ==================== LIVE POSTGRESQL TABLE DISCOVERY ====================

    /**
     * Queries PostgreSQL's information_schema.tables & information_schema.columns live
     * to return ONLY tables that actually exist in the current public schema.
     */
    public List<DatabaseTableInfo> findLiveDatabaseTables(boolean includeInternalRbacTables) {
        String sql =
                "SELECT t.table_name, " +
                "       STRING_AGG(c.column_name, ', ' ORDER BY c.ordinal_position) AS columns_summary " +
                "FROM information_schema.tables t " +
                "JOIN information_schema.columns c " +
                "  ON c.table_schema = t.table_schema " +
                " AND c.table_name = t.table_name " +
                "WHERE t.table_schema = 'public' " +
                "  AND t.table_type = 'BASE TABLE' " +
                "GROUP BY t.table_name " +
                "ORDER BY t.table_name ASC";

        List<Map<String, String>> rows = jdbcTemplate.query(sql, (rs, rowNum) -> Map.of(
                "table_name", rs.getString("table_name"),
                "columns_summary", rs.getString("columns_summary")
        ));

        List<DatabaseTableInfo> result = new ArrayList<>();
        for (Map<String, String> row : rows) {
            String tableName = row.get("table_name");
            boolean internal = INTERNAL_RBAC_TABLES.contains(tableName);
            if (!includeInternalRbacTables && internal) {
                continue;
            }
            long count = countRowsInExistingTable(tableName);
            result.add(new DatabaseTableInfo(
                    tableName,
                    row.get("columns_summary"),
                    count,
                    TABLE_APP_ROUTES.get(tableName),
                    internal
            ));
        }
        return result;
    }

    /**
     * Returns names of all live PostgreSQL base tables in public schema
     * available for object-level GRANT / REVOKE management.
     */
    public List<String> findLiveManageableTableNames() {
        String sql =
                "SELECT table_name " +
                "FROM information_schema.tables " +
                "WHERE table_schema = 'public' " +
                "  AND table_type = 'BASE TABLE' " +
                "ORDER BY table_name ASC";
        List<String> allTables = jdbcTemplate.queryForList(sql, String.class);
        List<String> manageable = new ArrayList<>();
        for (String table : allTables) {
            if (!INTERNAL_RBAC_TABLES.contains(table)) {
                manageable.add(table);
            }
        }
        return manageable;
    }

    public boolean tableExistsInPublicSchema(String tableName) {
        if (tableName == null || !SAFE_SQL_IDENTIFIER.matcher(tableName).matches()) {
            return false;
        }
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables " +
                "WHERE table_schema = 'public' AND table_type = 'BASE TABLE' AND table_name = ?",
                Integer.class,
                tableName
        );
        return count != null && count > 0;
    }

    private long countRowsInExistingTable(String tableName) {
        if (tableName == null || !SAFE_SQL_IDENTIFIER.matcher(tableName).matches()) {
            return 0L;
        }
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM \"" + tableName + "\"", Long.class);
        return count != null ? count : 0L;
    }

    // ==================== ROLES ====================

    public List<RoleInfo> findAllRoles() {
        String sql =
                "SELECT r.role_code, r.display_name, r.pg_role_name, r.description, r.is_system, r.created_at, " +
                "       COUNT(u.user_id) AS user_count " +
                "FROM roles r " +
                "LEFT JOIN users u ON u.role = r.role_code " +
                "GROUP BY r.role_code, r.display_name, r.pg_role_name, r.description, r.is_system, r.created_at " +
                "ORDER BY CASE r.role_code " +
                "           WHEN 'ADMIN' THEN 1 " +
                "           WHEN 'MANAGER' THEN 2 " +
                "           WHEN 'SECTION_LEAD' THEN 3 " +
                "           WHEN 'EMPLOYEE' THEN 4 " +
                "           ELSE 5 " +
                "         END, r.role_code ASC";
        return jdbcTemplate.query(sql, ROLE_ROW_MAPPER);
    }

    public Optional<RoleInfo> findRoleByCode(String roleCode) {
        String sql =
                "SELECT r.role_code, r.display_name, r.pg_role_name, r.description, r.is_system, r.created_at, " +
                "       COUNT(u.user_id) AS user_count " +
                "FROM roles r " +
                "LEFT JOIN users u ON u.role = r.role_code " +
                "WHERE r.role_code = ? " +
                "GROUP BY r.role_code, r.display_name, r.pg_role_name, r.description, r.is_system, r.created_at";
        return jdbcTemplate.query(sql, ROLE_ROW_MAPPER, roleCode).stream().findFirst();
    }

    public boolean roleExists(String roleCode) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM roles WHERE role_code = ?",
                Integer.class,
                roleCode
        );
        return count != null && count > 0;
    }

    public void insertRole(RoleInfo role) {
        String sql = "INSERT INTO roles (role_code, display_name, pg_role_name, description, is_system) " +
                     "VALUES (?, ?, ?, ?, ?)";
        jdbcTemplate.update(
                sql,
                role.getRoleCode(),
                role.getDisplayName(),
                role.getPgRoleName(),
                role.getDescription(),
                role.isSystem()
        );
    }

    public void deleteRole(String roleCode) {
        jdbcTemplate.update("DELETE FROM roles WHERE role_code = ?", roleCode);
    }

    // ==================== OBJECT PRIVILEGES (TABLE LEVEL) ====================

    public boolean hasTablePrivilege(String roleCode, String tableName, String privilegeType) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM role_table_privileges " +
                "WHERE role_code = ? AND table_name = ? AND privilege_type = ?",
                Integer.class,
                roleCode,
                tableName,
                privilegeType
        );
        return count != null && count > 0;
    }

    public int countTablePrivileges() {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM role_table_privileges",
                Integer.class
        );
        return count != null ? count : 0;
    }

    public Map<String, Set<String>> findTablePrivilegesByRole(String roleCode) {
        String sql = "SELECT table_name, privilege_type FROM role_table_privileges WHERE role_code = ?";
        Map<String, Set<String>> map = new LinkedHashMap<>();
        for (String table : findLiveManageableTableNames()) {
            map.put(table, new LinkedHashSet<>());
        }
        jdbcTemplate.query(sql, rs -> {
            String table = rs.getString("table_name");
            String priv = rs.getString("privilege_type");
            if (map.containsKey(table)) {
                map.get(table).add(priv);
            }
        }, roleCode);
        return map;
    }

    public Map<String, Map<String, Set<String>>> findAllRoleTablePrivileges() {
        String sql = "SELECT role_code, table_name, privilege_type FROM role_table_privileges";
        Map<String, Map<String, Set<String>>> result = new LinkedHashMap<>();
        jdbcTemplate.query(sql, rs -> {
            String role = rs.getString("role_code");
            String table = rs.getString("table_name");
            String priv = rs.getString("privilege_type");
            result.computeIfAbsent(role, k -> new LinkedHashMap<>())
                    .computeIfAbsent(table, k -> new LinkedHashSet<>())
                    .add(priv);
        });
        return result;
    }

    public void insertTablePrivilege(String roleCode, String tableName, String privilegeType, String grantedBy) {
        String sql = "INSERT INTO role_table_privileges (role_code, table_name, privilege_type, granted_by) " +
                     "VALUES (?, ?, ?, ?) ON CONFLICT (role_code, table_name, privilege_type) DO NOTHING";
        jdbcTemplate.update(sql, roleCode, tableName, privilegeType, grantedBy);
    }

    public void deleteTablePrivilege(String roleCode, String tableName, String privilegeType) {
        String sql = "DELETE FROM role_table_privileges " +
                     "WHERE role_code = ? AND table_name = ? AND privilege_type = ?";
        jdbcTemplate.update(sql, roleCode, tableName, privilegeType);
    }

    public void deleteAllTablePrivilegesForRole(String roleCode) {
        jdbcTemplate.update("DELETE FROM role_table_privileges WHERE role_code = ?", roleCode);
    }

    // ==================== SYSTEM PRIVILEGES ====================

    public boolean hasSystemPrivilege(String roleCode, String privilegeName) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM role_system_privileges WHERE role_code = ? AND privilege_name = ?",
                Integer.class,
                roleCode,
                privilegeName
        );
        return count != null && count > 0;
    }

    public int countSystemPrivileges() {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM role_system_privileges",
                Integer.class
        );
        return count != null ? count : 0;
    }

    public Set<String> findSystemPrivilegesByRole(String roleCode) {
        String sql = "SELECT privilege_name FROM role_system_privileges WHERE role_code = ?";
        return new LinkedHashSet<>(jdbcTemplate.queryForList(sql, String.class, roleCode));
    }

    public Map<String, Set<String>> findAllRoleSystemPrivileges() {
        String sql = "SELECT role_code, privilege_name FROM role_system_privileges";
        Map<String, Set<String>> result = new LinkedHashMap<>();
        jdbcTemplate.query(sql, rs -> {
            String role = rs.getString("role_code");
            String priv = rs.getString("privilege_name");
            result.computeIfAbsent(role, k -> new LinkedHashSet<>()).add(priv);
        });
        return result;
    }

    public void insertSystemPrivilege(String roleCode, String privilegeName, String description, String grantedBy) {
        String sql = "INSERT INTO role_system_privileges (role_code, privilege_name, description, granted_by) " +
                     "VALUES (?, ?, ?, ?) ON CONFLICT (role_code, privilege_name) DO NOTHING";
        jdbcTemplate.update(sql, roleCode, privilegeName, description, grantedBy);
    }

    public void deleteSystemPrivilege(String roleCode, String privilegeName) {
        String sql = "DELETE FROM role_system_privileges WHERE role_code = ? AND privilege_name = ?";
        jdbcTemplate.update(sql, roleCode, privilegeName);
    }

    // ==================== REAL POSTGRESQL DCL & DATA DICTIONARY ====================

    public void ensureUsersRoleForeignKey() {
        Integer fkCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.table_constraints " +
                "WHERE table_schema = 'public' AND table_name = 'users' " +
                "AND constraint_type = 'FOREIGN KEY' AND constraint_name = 'fk_users_role'",
                Integer.class
        );
        if (fkCount == null || fkCount == 0) {
            jdbcTemplate.execute(
                    "ALTER TABLE users ADD CONSTRAINT fk_users_role " +
                    "FOREIGN KEY (role) REFERENCES roles(role_code) ON UPDATE CASCADE ON DELETE RESTRICT"
            );
        }
    }

    public String ensurePgRoleExists(String pgRoleName) {
        validatePgRoleName(pgRoleName);
        Integer exists = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pg_roles WHERE rolname = ?",
                Integer.class,
                pgRoleName
        );
        String createdSql = null;
        if (exists == null || exists == 0) {
            createdSql = "CREATE ROLE " + pgRoleName + " NOLOGIN";
            jdbcTemplate.execute(createdSql);
        }
        jdbcTemplate.execute("GRANT USAGE ON SCHEMA public TO " + pgRoleName);
        return createdSql;
    }

    public String grantPgTablePrivilege(String pgRoleName, String tableName, String privilegeType) {
        validatePgRoleName(pgRoleName);
        validateExistingManageableTable(tableName);
        validateObjectPrivilegeOrAll(privilegeType);

        String dcl = "GRANT " + privilegeType + " ON TABLE " + tableName + " TO " + pgRoleName;
        jdbcTemplate.execute(dcl);
        return dcl + ";";
    }

    public String revokePgTablePrivilege(String pgRoleName, String tableName, String privilegeType) {
        validatePgRoleName(pgRoleName);
        validateExistingManageableTable(tableName);
        validateObjectPrivilegeOrAll(privilegeType);

        String dcl = "REVOKE " + privilegeType + " ON TABLE " + tableName + " FROM " + pgRoleName;
        jdbcTemplate.execute(dcl);
        return dcl + ";";
    }

    public void revokeAllManagedPgTablePrivileges(String pgRoleName) {
        validatePgRoleName(pgRoleName);
        for (String table : findLiveManageableTableNames()) {
            jdbcTemplate.execute("REVOKE ALL PRIVILEGES ON TABLE " + table + " FROM " + pgRoleName);
        }
    }

    public String dropPgRoleIfExists(String pgRoleName) {
        validatePgRoleName(pgRoleName);
        Integer exists = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pg_roles WHERE rolname = ?",
                Integer.class,
                pgRoleName
        );
        if (exists != null && exists > 0) {
            revokeAllManagedPgTablePrivileges(pgRoleName);
            jdbcTemplate.execute("REVOKE USAGE ON SCHEMA public FROM " + pgRoleName);
            String dcl = "DROP ROLE " + pgRoleName;
            jdbcTemplate.execute(dcl);
            return dcl + ";";
        }
        return null;
    }

    /**
     * Live PostgreSQL Data Dictionary query (analogous to Oracle's ROLE_TAB_PRIVS).
     */
    public List<RoleTableGrant> findPgDataDictionaryGrants() {
        String sql =
                "SELECT grantee, table_schema, table_name, privilege_type, is_grantable " +
                "FROM information_schema.role_table_grants " +
                "WHERE table_schema = 'public' " +
                "  AND grantee LIKE 'role_%' " +
                "ORDER BY grantee ASC, table_name ASC, privilege_type ASC";
        return jdbcTemplate.query(sql, (rs, rowNum) -> new RoleTableGrant(
                rs.getString("grantee"),
                rs.getString("table_schema"),
                rs.getString("table_name"),
                rs.getString("privilege_type"),
                rs.getString("is_grantable")
        ));
    }

    public List<String> findPgRoleNames() {
        String sql = "SELECT rolname FROM pg_roles WHERE rolname LIKE 'role_%' ORDER BY rolname ASC";
        return jdbcTemplate.queryForList(sql, String.class);
    }

    private void validatePgRoleName(String pgRoleName) {
        if (pgRoleName == null || !SAFE_PG_ROLE.matcher(pgRoleName).matches()) {
            throw new IllegalArgumentException("Invalid PostgreSQL role identifier: " + pgRoleName);
        }
    }

    private void validateExistingManageableTable(String tableName) {
        if (tableName == null || INTERNAL_RBAC_TABLES.contains(tableName) || !tableExistsInPublicSchema(tableName)) {
            throw new IllegalArgumentException("Table does not exist in PostgreSQL public schema or is protected: " + tableName);
        }
    }

    private void validateObjectPrivilegeOrAll(String privilegeType) {
        if (privilegeType == null || (!OBJECT_PRIVILEGES.contains(privilegeType) && !"ALL".equals(privilegeType))) {
            throw new IllegalArgumentException("Unsupported object privilege: " + privilegeType);
        }
    }
}
