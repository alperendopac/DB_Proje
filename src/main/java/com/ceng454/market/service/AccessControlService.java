package com.ceng454.market.service;

import com.ceng454.market.model.DatabaseTableInfo;
import com.ceng454.market.model.PrivilegeMatrixView;
import com.ceng454.market.model.RoleInfo;
import com.ceng454.market.model.RoleTableGrant;
import com.ceng454.market.repository.AccessControlRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Manages database roles, object privileges (GRANT / REVOKE on live PostgreSQL tables),
 * system privileges, and live synchronization with PostgreSQL DCL & Data Dictionary.
 */
@Service
public class AccessControlService {

    private static final Pattern ROLE_CODE_PATTERN = Pattern.compile("^[A-Z][A-Z0-9_]{1,29}$");

    public static final Map<String, String> SYSTEM_PRIVILEGE_DESCRIPTIONS = createSystemPrivilegeDescriptions();

    private final AccessControlRepository accessControlRepository;
    private final AuditService auditService;

    public AccessControlService(AccessControlRepository accessControlRepository, AuditService auditService) {
        this.accessControlRepository = accessControlRepository;
        this.auditService = auditService;
    }

    private static Map<String, String> createSystemPrivilegeDescriptions() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("CREATE_SESSION", "Sign in and maintain an authenticated session");
        map.put("VIEW_DASHBOARD", "View dashboard overview and summary KPIs");
        map.put("VIEW_REPORTS", "Access analytics, low-stock, and sales reports");
        map.put("MANAGE_USERS", "CREATE USER / ALTER USER / DROP USER administration");
        map.put("MANAGE_ROLES", "CREATE ROLE / GRANT / REVOKE access control administration");
        map.put("SYSTEM_OPERATIONS", "Configure system settings, database stats, and audit logs");
        return Collections.unmodifiableMap(map);
    }

    public List<RoleInfo> getAllRoles() {
        return accessControlRepository.findAllRoles();
    }

    public Optional<RoleInfo> getRoleByCode(String roleCode) {
        return accessControlRepository.findRoleByCode(roleCode);
    }

    /**
     * All real tables currently existing in PostgreSQL public schema (including internal RBAC tables).
     */
    public List<DatabaseTableInfo> getAllLiveDatabaseTables() {
        return accessControlRepository.findLiveDatabaseTables(true);
    }

    /**
     * Live PostgreSQL tables available for role-level GRANT / REVOKE privilege assignment.
     */
    public List<DatabaseTableInfo> getManageableDatabaseTables() {
        return accessControlRepository.findLiveDatabaseTables(false);
    }

    public Map<String, Map<String, Set<String>>> getAllRoleTablePrivileges() {
        List<String> liveTables = accessControlRepository.findLiveManageableTableNames();
        Map<String, Map<String, Set<String>>> existing = accessControlRepository.findAllRoleTablePrivileges();
        Map<String, Map<String, Set<String>>> normalized = new LinkedHashMap<>();
        for (RoleInfo role : accessControlRepository.findAllRoles()) {
            Map<String, Set<String>> perTable = new LinkedHashMap<>();
            Map<String, Set<String>> stored = existing.getOrDefault(role.getRoleCode(), Map.of());
            for (String table : liveTables) {
                if ("ADMIN".equals(role.getRoleCode())) {
                    perTable.put(table, new LinkedHashSet<>(AccessControlRepository.OBJECT_PRIVILEGES));
                } else {
                    perTable.put(table, new LinkedHashSet<>(stored.getOrDefault(table, Set.of())));
                }
            }
            normalized.put(role.getRoleCode(), perTable);
        }
        return normalized;
    }

    public Map<String, Set<String>> getAllRoleSystemPrivileges() {
        Map<String, Set<String>> existing = accessControlRepository.findAllRoleSystemPrivileges();
        Map<String, Set<String>> normalized = new LinkedHashMap<>();
        for (RoleInfo role : accessControlRepository.findAllRoles()) {
            if ("ADMIN".equals(role.getRoleCode())) {
                normalized.put(role.getRoleCode(), new LinkedHashSet<>(AccessControlRepository.SYSTEM_PRIVILEGES));
            } else {
                normalized.put(role.getRoleCode(), new LinkedHashSet<>(existing.getOrDefault(role.getRoleCode(), Set.of())));
            }
        }
        return normalized;
    }

    public PrivilegeMatrixView getPrivilegeMatrixView() {
        return new PrivilegeMatrixView(getAllRoleTablePrivileges(), getAllRoleSystemPrivileges());
    }

    public List<RoleTableGrant> getPgDataDictionaryGrants() {
        return accessControlRepository.findPgDataDictionaryGrants();
    }

    public List<String> getPgRoleNames() {
        return accessControlRepository.findPgRoleNames();
    }

    /**
     * Seeds default role privileges if empty and synchronizes real PostgreSQL roles and GRANTs.
     */
    @Transactional
    public void seedDefaultPrivilegesAndSyncPg() {
        accessControlRepository.ensureUsersRoleForeignKey();

        if (accessControlRepository.countTablePrivileges() == 0) {
            applyDefaultTablePrivileges("system");
        }
        if (accessControlRepository.countSystemPrivileges() == 0) {
            applyDefaultSystemPrivileges("system");
        }

        syncAllRolesToPostgreSql();
    }

    @Transactional
    public List<String> resetBuiltInDefaults(String actorUsername) {
        List<String> builtIns = List.of("ADMIN", "MANAGER", "SECTION_LEAD", "EMPLOYEE");
        for (String roleCode : builtIns) {
            accessControlRepository.deleteAllTablePrivilegesForRole(roleCode);
            for (String sysPriv : AccessControlRepository.SYSTEM_PRIVILEGES) {
                accessControlRepository.deleteSystemPrivilege(roleCode, sysPriv);
            }
        }
        applyDefaultTablePrivileges(actorUsername);
        applyDefaultSystemPrivileges(actorUsername);

        List<String> executedSql = syncAllRolesToPostgreSql();
        auditService.log("PRIVILEGES_RESET", "ROLE", "BUILT_IN",
                "Reset default object & system privileges for built-in roles and resynced PostgreSQL GRANT/REVOKE");
        return executedSql;
    }

    @Transactional
    public List<String> updateRolePrivileges(String roleCode,
                                             List<String> selectedTablePrivTokens,
                                             List<String> selectedSystemPrivs,
                                             String actorUsername) {
        if ("ADMIN".equals(roleCode)) {
            throw new IllegalStateException("ADMIN role always retains all object and system privileges.");
        }
        RoleInfo role = accessControlRepository.findRoleByCode(roleCode)
                .orElseThrow(() -> new IllegalArgumentException("Role not found: " + roleCode));

        accessControlRepository.ensurePgRoleExists(role.getPgRoleName());

        List<String> liveTables = accessControlRepository.findLiveManageableTableNames();

        // Parse desired table privileges from tokens formatted as "tableName:PRIV"
        Map<String, Set<String>> desiredTable = new LinkedHashMap<>();
        for (String table : liveTables) {
            desiredTable.put(table, new LinkedHashSet<>());
        }
        if (selectedTablePrivTokens != null) {
            for (String token : selectedTablePrivTokens) {
                if (token == null || !token.contains(":")) {
                    continue;
                }
                String[] parts = token.split(":", 2);
                String table = parts[0].trim();
                String priv = parts[1].trim().toUpperCase(Locale.ROOT);
                if (desiredTable.containsKey(table)
                        && AccessControlRepository.OBJECT_PRIVILEGES.contains(priv)) {
                    desiredTable.get(table).add(priv);
                }
            }
        }

        Map<String, Set<String>> currentTable = accessControlRepository.findTablePrivilegesByRole(roleCode);
        List<String> executedSql = new ArrayList<>();

        for (String table : liveTables) {
            Set<String> oldPrivs = currentTable.getOrDefault(table, Set.of());
            Set<String> newPrivs = desiredTable.getOrDefault(table, Set.of());

            for (String priv : AccessControlRepository.OBJECT_PRIVILEGES) {
                boolean had = oldPrivs.contains(priv);
                boolean want = newPrivs.contains(priv);
                if (!had && want) {
                    accessControlRepository.insertTablePrivilege(roleCode, table, priv, actorUsername);
                    executedSql.add(accessControlRepository.grantPgTablePrivilege(role.getPgRoleName(), table, priv));
                } else if (had && !want) {
                    accessControlRepository.deleteTablePrivilege(roleCode, table, priv);
                    executedSql.add(accessControlRepository.revokePgTablePrivilege(role.getPgRoleName(), table, priv));
                }
            }
        }

        // Update configurable system privileges (CREATE_SESSION & VIEW_DASHBOARD remain enabled for login)
        Set<String> desiredSys = new LinkedHashSet<>();
        desiredSys.add("CREATE_SESSION");
        desiredSys.add("VIEW_DASHBOARD");
        if (selectedSystemPrivs != null && selectedSystemPrivs.contains("VIEW_REPORTS")) {
            desiredSys.add("VIEW_REPORTS");
        }

        Set<String> currentSys = accessControlRepository.findSystemPrivilegesByRole(roleCode);
        for (String sysPriv : List.of("CREATE_SESSION", "VIEW_DASHBOARD", "VIEW_REPORTS")) {
            boolean had = currentSys.contains(sysPriv);
            boolean want = desiredSys.contains(sysPriv);
            if (!had && want) {
                accessControlRepository.insertSystemPrivilege(
                        roleCode, sysPriv, SYSTEM_PRIVILEGE_DESCRIPTIONS.get(sysPriv), actorUsername);
            } else if (had && !want) {
                accessControlRepository.deleteSystemPrivilege(roleCode, sysPriv);
            }
        }

        String summary = executedSql.isEmpty()
                ? "Updated system privileges for role " + roleCode
                : String.join(" ", executedSql);
        auditService.log("ROLE_PRIVILEGES_UPDATED", "ROLE", roleCode, summary);
        return executedSql;
    }

    @Transactional
    public String executeDcl(String action,
                             String privilege,
                             String tableName,
                             String roleCode,
                             String actorUsername) {
        String cleanAction = action != null ? action.trim().toUpperCase(Locale.ROOT) : "";
        String cleanPriv = privilege != null ? privilege.trim().toUpperCase(Locale.ROOT) : "";
        String cleanTable = tableName != null ? tableName.trim().toLowerCase(Locale.ROOT) : "";
        String cleanRole = roleCode != null ? roleCode.trim().toUpperCase(Locale.ROOT) : "";

        if (!"GRANT".equals(cleanAction) && !"REVOKE".equals(cleanAction)) {
            throw new IllegalArgumentException("Action must be GRANT or REVOKE.");
        }
        if ("ADMIN".equals(cleanRole)) {
            throw new IllegalStateException("ADMIN role privileges cannot be modified via GRANT/REVOKE.");
        }
        if (AccessControlRepository.INTERNAL_RBAC_TABLES.contains(cleanTable)
                || !accessControlRepository.tableExistsInPublicSchema(cleanTable)) {
            throw new IllegalArgumentException("Table does not exist in PostgreSQL or is protected: " + cleanTable);
        }
        if (!AccessControlRepository.OBJECT_PRIVILEGES.contains(cleanPriv) && !"ALL".equals(cleanPriv)) {
            throw new IllegalArgumentException("Invalid privilege: " + cleanPriv);
        }

        RoleInfo role = accessControlRepository.findRoleByCode(cleanRole)
                .orElseThrow(() -> new IllegalArgumentException("Role not found: " + cleanRole));

        accessControlRepository.ensurePgRoleExists(role.getPgRoleName());

        List<String> targetPrivs = "ALL".equals(cleanPriv)
                ? AccessControlRepository.OBJECT_PRIVILEGES
                : List.of(cleanPriv);

        String executedSql;
        if ("GRANT".equals(cleanAction)) {
            for (String p : targetPrivs) {
                accessControlRepository.insertTablePrivilege(cleanRole, cleanTable, p, actorUsername);
            }
            executedSql = accessControlRepository.grantPgTablePrivilege(role.getPgRoleName(), cleanTable, cleanPriv);
            auditService.log("PRIVILEGE_GRANTED", "ROLE", cleanRole, executedSql);
        } else {
            for (String p : targetPrivs) {
                accessControlRepository.deleteTablePrivilege(cleanRole, cleanTable, p);
            }
            executedSql = accessControlRepository.revokePgTablePrivilege(role.getPgRoleName(), cleanTable, cleanPriv);
            auditService.log("PRIVILEGE_REVOKED", "ROLE", cleanRole, executedSql);
        }
        return executedSql;
    }

    @Transactional
    public String createRole(String roleCode, String displayName, String description, String actorUsername) {
        String cleanCode = roleCode != null ? roleCode.trim().toUpperCase(Locale.ROOT).replace(' ', '_') : "";
        if (!ROLE_CODE_PATTERN.matcher(cleanCode).matches()) {
            throw new IllegalArgumentException(
                    "Role code must start with a letter and contain only uppercase letters, digits, and underscores (2-30 chars).");
        }
        if (accessControlRepository.roleExists(cleanCode)) {
            throw new IllegalStateException("Role '" + cleanCode + "' already exists.");
        }
        if (displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException("Display name is required.");
        }

        String pgRoleName = "role_" + cleanCode.toLowerCase(Locale.ROOT);
        RoleInfo role = new RoleInfo();
        role.setRoleCode(cleanCode);
        role.setDisplayName(displayName.trim());
        role.setPgRoleName(pgRoleName);
        role.setDescription(description != null ? description.trim() : "");
        role.setSystem(false);

        accessControlRepository.insertRole(role);
        accessControlRepository.insertSystemPrivilege(
                cleanCode, "CREATE_SESSION", SYSTEM_PRIVILEGE_DESCRIPTIONS.get("CREATE_SESSION"), actorUsername);
        accessControlRepository.insertSystemPrivilege(
                cleanCode, "VIEW_DASHBOARD", SYSTEM_PRIVILEGE_DESCRIPTIONS.get("VIEW_DASHBOARD"), actorUsername);

        accessControlRepository.ensurePgRoleExists(pgRoleName);
        String summary = "CREATE ROLE " + pgRoleName + " NOLOGIN;";
        if (accessControlRepository.tableExistsInPublicSchema("products")) {
            accessControlRepository.insertTablePrivilege(cleanCode, "products", "SELECT", actorUsername);
            String grantSql = accessControlRepository.grantPgTablePrivilege(pgRoleName, "products", "SELECT");
            summary = summary + " " + grantSql;
        }
        auditService.log("ROLE_CREATED", "ROLE", cleanCode, summary);
        return summary;
    }

    @Transactional
    public String deleteRole(String roleCode, String actorUsername) {
        RoleInfo role = accessControlRepository.findRoleByCode(roleCode)
                .orElseThrow(() -> new IllegalArgumentException("Role not found: " + roleCode));
        if (role.isSystem()) {
            throw new IllegalStateException("Built-in system role '" + roleCode + "' cannot be deleted.");
        }
        if (role.getUserCount() > 0) {
            throw new IllegalStateException("Cannot delete role '" + roleCode + "' while " + role.getUserCount() + " user(s) are assigned to it.");
        }
        accessControlRepository.deleteRole(roleCode);
        String dropSql = accessControlRepository.dropPgRoleIfExists(role.getPgRoleName());
        String summary = dropSql != null ? dropSql : "Deleted role " + roleCode;
        auditService.log("ROLE_DELETED", "ROLE", roleCode, summary);
        return summary;
    }

    private void applyDefaultTablePrivileges(String grantedBy) {
        List<String> liveTables = accessControlRepository.findLiveManageableTableNames();

        // ADMIN: ALL privileges on every existing table in PostgreSQL
        for (String table : liveTables) {
            for (String priv : AccessControlRepository.OBJECT_PRIVILEGES) {
                accessControlRepository.insertTablePrivilege("ADMIN", table, priv, grantedBy);
            }
        }

        // MANAGER: Full inventory/stock/sales access + SELECT, INSERT, UPDATE on employees
        for (String table : List.of("products", "stock_movements", "categories", "suppliers", "sales", "sale_items")) {
            if (liveTables.contains(table)) {
                for (String priv : AccessControlRepository.OBJECT_PRIVILEGES) {
                    accessControlRepository.insertTablePrivilege("MANAGER", table, priv, grantedBy);
                }
            }
        }
        if (liveTables.contains("employees")) {
            accessControlRepository.insertTablePrivilege("MANAGER", "employees", "SELECT", grantedBy);
            accessControlRepository.insertTablePrivilege("MANAGER", "employees", "INSERT", grantedBy);
            accessControlRepository.insertTablePrivilege("MANAGER", "employees", "UPDATE", grantedBy);
        }

        // SECTION_LEAD: Add/update/delete/read products, read & manage stock, read categories/suppliers
        // NO access to employees by default (Admin can grant it dynamically!)
        if (liveTables.contains("products")) {
            for (String priv : AccessControlRepository.OBJECT_PRIVILEGES) {
                accessControlRepository.insertTablePrivilege("SECTION_LEAD", "products", priv, grantedBy);
            }
        }
        if (liveTables.contains("stock_movements")) {
            accessControlRepository.insertTablePrivilege("SECTION_LEAD", "stock_movements", "SELECT", grantedBy);
            accessControlRepository.insertTablePrivilege("SECTION_LEAD", "stock_movements", "INSERT", grantedBy);
            accessControlRepository.insertTablePrivilege("SECTION_LEAD", "stock_movements", "UPDATE", grantedBy);
        }
        if (liveTables.contains("categories")) {
            accessControlRepository.insertTablePrivilege("SECTION_LEAD", "categories", "SELECT", grantedBy);
        }
        if (liveTables.contains("suppliers")) {
            accessControlRepository.insertTablePrivilege("SECTION_LEAD", "suppliers", "SELECT", grantedBy);
        }

        // EMPLOYEE: Read-only stock checking ONLY (products & stock_movements SELECT)
        if (liveTables.contains("products")) {
            accessControlRepository.insertTablePrivilege("EMPLOYEE", "products", "SELECT", grantedBy);
        }
        if (liveTables.contains("stock_movements")) {
            accessControlRepository.insertTablePrivilege("EMPLOYEE", "stock_movements", "SELECT", grantedBy);
        }
    }

    private void applyDefaultSystemPrivileges(String grantedBy) {
        // ADMIN: all system privileges
        for (String sp : AccessControlRepository.SYSTEM_PRIVILEGES) {
            accessControlRepository.insertSystemPrivilege("ADMIN", sp, SYSTEM_PRIVILEGE_DESCRIPTIONS.get(sp), grantedBy);
        }
        // MANAGER & SECTION_LEAD: CREATE_SESSION, VIEW_DASHBOARD, VIEW_REPORTS
        for (String roleCode : List.of("MANAGER", "SECTION_LEAD")) {
            for (String sp : List.of("CREATE_SESSION", "VIEW_DASHBOARD", "VIEW_REPORTS")) {
                accessControlRepository.insertSystemPrivilege(roleCode, sp, SYSTEM_PRIVILEGE_DESCRIPTIONS.get(sp), grantedBy);
            }
        }
        // EMPLOYEE: CREATE_SESSION, VIEW_DASHBOARD
        for (String sp : List.of("CREATE_SESSION", "VIEW_DASHBOARD")) {
            accessControlRepository.insertSystemPrivilege("EMPLOYEE", sp, SYSTEM_PRIVILEGE_DESCRIPTIONS.get(sp), grantedBy);
        }
    }

    private List<String> syncAllRolesToPostgreSql() {
        List<String> executedSql = new ArrayList<>();
        List<String> liveTables = accessControlRepository.findLiveManageableTableNames();
        Map<String, Map<String, Set<String>>> allPrivs = accessControlRepository.findAllRoleTablePrivileges();
        for (RoleInfo role : accessControlRepository.findAllRoles()) {
            String pgRole = role.getPgRoleName();
            String createSql = accessControlRepository.ensurePgRoleExists(pgRole);
            if (createSql != null) {
                executedSql.add(createSql + ";");
            }
            accessControlRepository.revokeAllManagedPgTablePrivileges(pgRole);
            Map<String, Set<String>> tableMap = allPrivs.getOrDefault(role.getRoleCode(), Map.of());
            for (String table : liveTables) {
                Set<String> privs = "ADMIN".equals(role.getRoleCode())
                        ? new LinkedHashSet<>(AccessControlRepository.OBJECT_PRIVILEGES)
                        : tableMap.getOrDefault(table, Set.of());
                for (String priv : privs) {
                    executedSql.add(accessControlRepository.grantPgTablePrivilege(pgRole, table, priv));
                }
            }
        }
        return executedSql;
    }
}
